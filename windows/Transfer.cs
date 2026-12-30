using System;
using System.IO;
using System.Linq;
using System.Text;
using System.Diagnostics;
using System.Threading;
using System.Net;
using System.Net.Sockets;
using System.Net.Security;
using System.Security.Authentication;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using System.Web.Script.Serialization;
using System.Collections.Generic;

sealed class Transfer {
 public static readonly string[] Apps={"OnTV","Cinema","Catalog"};
 public static readonly string[] Ids={"local.pitv","local.ondemand","local.ontvcatalog"};
 public static readonly string Root=AppDomain.CurrentDomain.BaseDirectory;
 public static readonly string Vault=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"OnnSetup","profile.dpapi");
 public static byte[] Protect(string data){return ProtectedData.Protect(Encoding.UTF8.GetBytes(data),null,DataProtectionScope.CurrentUser);}
 public static string Unprotect(byte[] data){return Encoding.UTF8.GetString(ProtectedData.Unprotect(data,null,DataProtectionScope.CurrentUser));}
 public static string Hash(byte[] data){using(var sha=SHA256.Create())return BitConverter.ToString(sha.ComputeHash(data)).Replace("-","");}
 public static string Verify(int i){
  string apk=Path.Combine(Root,"apps",Apps[i]+".apk");
  if(!File.Exists(apk)||Hash(File.ReadAllBytes(apk))!=Release.Hashes[i])throw new InvalidOperationException("Missing or mismatched "+Apps[i]+" package. Restore this bundle before continuing.");
  return apk;
 }
 static string FindAdb(){
  var paths=new[]{Path.Combine(Root,"platform-tools"),Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Android","Sdk","platform-tools")}.Concat((Environment.GetEnvironmentVariable("PATH")??"").Split(';'));
  foreach(var folder in paths)if(Path.IsPathRooted(folder)){var f=Path.Combine(folder,"adb.exe");if(File.Exists(f))return f;}
  throw new InvalidOperationException("Install Android SDK Platform-Tools or place its platform-tools folder next to OnnSetup.exe.");
 }
 string adb,serial;
 public Action<string> status;
 public Func<string,bool> confirm;
 public static string Target(string host){
  IPAddress addr;
  if(!Regex.IsMatch(host,@"^\d{1,3}(\.\d{1,3}){3}$")||!IPAddress.TryParse(host,out addr)||addr.ToString()!=host)throw new InvalidOperationException("Enter the box's Wi-Fi IPv4 address.");
  var b=addr.GetAddressBytes();
  if(!(b[0]==10||(b[0]==192&&b[1]==168)||(b[0]==172&&b[1]>=16&&b[1]<=31)))throw new InvalidOperationException("Use the local IP address of the Onn box.");
  return host+":5555";
 }
 public Transfer(string ip){serial=Target(ip);adb=FindAdb();}
 string Run(string args,bool global=false,int timeout=30000){
  var info=new ProcessStartInfo(adb,(global?"":"-s "+serial+" ")+args){UseShellExecute=false,CreateNoWindow=true,RedirectStandardOutput=true,RedirectStandardError=true};
  using(var p=Process.Start(info)){
   var o=p.StandardOutput.ReadToEndAsync();var e=p.StandardError.ReadToEndAsync();
   if(!p.WaitForExit(timeout)){p.Kill();throw new InvalidOperationException("The TV did not respond in time. Check Wi-Fi and retry.");}
   if(p.ExitCode!=0)throw new InvalidOperationException("ADB failed at "+args.Split(' ')[0]+". Check the device address, debugging approval and app version.");
   return o.Result.Trim();
  }
 }
 public string Connect(){
  Run("connect "+serial,true);
  string model=Run("shell getprop ro.product.model");
  if(Run("shell getprop ro.product.device")!="jarvis2")throw new InvalidOperationException("This installer is for the Onn 4K Pro (jarvis2). Device check failed.");
  return model;
 }
 public void Install(int i,Dictionary<string,object> fields){
  if(i==0){Verify(0);Install(2,new Dictionary<string,object>());}
  string name=Apps[i],pkg=Ids[i];
  status("Installing "+name+"…");
  if(!Run("install --no-streaming -r \""+Verify(i)+"\"",false,360000).Contains("Success"))throw new InvalidOperationException("Installation failed for "+name+".");
  status(name+" installed.");
  if(fields.Count==0)return;
  fields["package"]=pkg;
  string port=Run("forward tcp:0 tcp:39935");
  if(!Regex.IsMatch(port,@"^\d{1,5}$"))throw new InvalidOperationException("ADB could not forward the setup connection.");
  try{
   status("Opening "+name+" setup on the TV…");
   int request=new Random().Next(1,Int32.MaxValue);
   Run("shell am start -W -n "+pkg+"/.SetupActivity --ei request "+request);
   bool ready=false;
   for(int j=0;j<20&&!ready;j++){
    Thread.Sleep(400);
    ready=Run("shell logcat -d -t 500 -s OnnSetup:I").Contains("Ready "+request);
   }
   if(!ready)throw new InvalidOperationException("TV setup did not open. Check the box and retry.");
   Send(port,name,fields);
   status(name+" settings accepted.");
  }finally{try{Run("forward --remove tcp:"+port);}catch{}}
 }
 internal void Send(string port,string name,Dictionary<string,object> fields){
   using(var tcp=new TcpClient()){
    tcp.Connect(IPAddress.Loopback,int.Parse(port));
    tcp.SendTimeout=15000;tcp.ReceiveTimeout=195000;
    using(var ssl=new SslStream(tcp.GetStream(),false,(sender,cert,chain,errors)=>{
     if(cert==null)return false;
     string code=Hash(cert.GetRawCertData()).Substring(0,16);
     string grouped=String.Join(" ",Enumerable.Range(0,4).Select(x=>code.Substring(x*4,4)));
     return confirm("Check the "+name+" setup screen on your TV.\n\n"+grouped+"\n\nDo all four groups match? Choose No if the code is missing or different.");
    })){
     ssl.AuthenticateAsClient("localhost",null,SslProtocols.Tls12,false);
     byte[] bytes=Encoding.UTF8.GetBytes(new JavaScriptSerializer().Serialize(fields));
     if(bytes.Length>32768)throw new InvalidOperationException("Settings are too long.");
     byte[] len=BitConverter.GetBytes(IPAddress.HostToNetworkOrder(bytes.Length));
     ssl.Write(len,0,4);ssl.Write(bytes,0,bytes.Length);ssl.Flush();Array.Clear(bytes,0,bytes.Length);
     status("Choose Apply settings on the TV for "+name+".");
     if(ssl.ReadByte()!=1)throw new InvalidOperationException(name+" settings were not confirmed. Check the TV and retry.");
    }
   }
 }
 public void SetHome(){
  Run("shell cmd package set-home-activity local.pitv/.MainActivity");
  if(!Run("shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME").Contains("local.pitv/"))
   throw new InvalidOperationException("Android did not accept the Home change. The stock launcher is still available.");
  status("OnTV is the default Home app.");
 }
}

