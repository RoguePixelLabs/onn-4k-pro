package local.ondemand;
import android.app.Activity;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import android.os.Bundle;
import android.security.keystore.*;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

public final class SetupActivity extends Activity {
 private volatile boolean stopped;
 private volatile ServerSocket server;
 private volatile Socket client;
 private volatile boolean approved;
 private final CountDownLatch answer=new CountDownLatch(1);
 private LinearLayout body;
 private TextView caption;
 private String app;
 private TextView label(String message,int size){
  TextView t=new TextView(this);t.setText(message);t.setTextColor(0xffeef4ff);
  t.setTextSize(size);t.setGravity(Gravity.CENTER);t.setPadding(16,12,16,12);body.addView(t);return t;
 }
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  body=new LinearLayout(this);body.setBackgroundColor(0xff091322);body.setOrientation(LinearLayout.VERTICAL);
  body.setGravity(Gravity.CENTER);setContentView(body);
  app=getApplicationInfo().loadLabel(getPackageManager()).toString();
  label("Onn Setup   /   "+app,24);
  caption=label("Preparing a private connection…",18);
  new Thread(this::receive,"Setup transfer").start();
 }
 void require(boolean ok)throws IOException{if(!ok)throw new IOException();}
 void save(SharedPreferences.Editor e)throws IOException{require(e.commit());}
 void apply(JSONObject o)throws Exception{
  require(getPackageName().equals(o.getString("package")));
  
  if(o.has("provider")){
   String base=o.getString("provider").trim().replaceFirst("/manifest\\.json$","").replaceFirst("/$","");
   MainActivity.validateBase(base);
   new SecureStore(this).put("addon",base);
  }
  if(o.has("audio")){
   require(Arrays.asList("audio","any","fallback").contains(o.getString("audio")));
   save(getSharedPreferences("source-picker",0).edit().putString("language",o.getString("audio")).putString("order",o.getBoolean("light")?"demand":"match").putBoolean("avoid-stalls",o.getBoolean("avoid")));
   save(getSharedPreferences("playback",0).edit().putBoolean("auto-subtitles",o.getBoolean("subs")));
  }

 }
 void receive(){
  String alias="setup-"+UUID.randomUUID();
  KeyStore ks=null;
  try{
   ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
   KeyPairGenerator gen=KeyPairGenerator.getInstance("EC","AndroidKeyStore");
   gen.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
    .setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1"))
    .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512).build());
   gen.generateKeyPair();
   java.security.cert.X509Certificate cert=(java.security.cert.X509Certificate)ks.getCertificate(alias);
   PrivateKey key=(PrivateKey)ks.getKey(alias,null);
   X509KeyManager mgr=new X509KeyManager(){
    public String chooseClientAlias(String[] t,Principal[] i,Socket s){return null;}
    public String[] getClientAliases(String t,Principal[] i){return null;}
    public String chooseServerAlias(String t,Principal[] i,Socket s){return "EC".equals(t)?alias:null;}
    public String[] getServerAliases(String t,Principal[] i){return "EC".equals(t)?new String[]{alias}:null;}
    public PrivateKey getPrivateKey(String a){return alias.equals(a)?key:null;}
    public java.security.cert.X509Certificate[] getCertificateChain(String a){return new java.security.cert.X509Certificate[]{cert};}
   };
   SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(new KeyManager[]{mgr},null,null);
   StringBuilder code=new StringBuilder();
   for(byte n:MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()))code.append(String.format(Locale.US,"%02X",n&255));
   String shown=code.substring(0,16).replaceAll("(.{4})(?!$)","$1 ");
   SSLServerSocket listener=(SSLServerSocket)ctx.getServerSocketFactory().createServerSocket();
   server=listener;if(stopped)return;
   listener.setEnabledProtocols(new String[]{"TLSv1.2"});listener.setReuseAddress(true);
   listener.bind(new InetSocketAddress("127.0.0.1",39935),1);listener.setSoTimeout(120000);
   android.util.Log.i("OnnSetup","Ready "+getIntent().getIntExtra("request",0));
   runOnUiThread(()->{caption.setText("Compare this code with the one on your PC");label(shown,36);});
   try(SSLSocket socket=(SSLSocket)listener.accept()){
    client=socket;listener.close();if(stopped)return;
    socket.setSoTimeout(180000);socket.startHandshake();
    DataInputStream in=new DataInputStream(socket.getInputStream());
    int size=in.readInt();require(size>0&&size<=32768);
    byte[] raw=new byte[size];in.readFully(raw);
    JSONObject o=new JSONObject(new String(raw,"UTF-8"));Arrays.fill(raw,(byte)0);
    require(getPackageName().equals(o.getString("package")));
    runOnUiThread(()->{
     if(stopped)return;
     caption.setText("Apply "+app+" preferences"+(o.has("address")||o.has("provider")?" and replace the saved provider":"")+"?");
     Button cancel=new Button(this);cancel.setText("Cancel");cancel.setOnClickListener(v->answer.countDown());body.addView(cancel);
     Button ok=new Button(this);ok.setText("Apply settings");ok.setOnClickListener(v->{approved=true;answer.countDown();});body.addView(ok);cancel.requestFocus();
    });
    boolean accept=answer.await(180,TimeUnit.SECONDS)&&approved&&!stopped;
    if(accept)apply(o);
    socket.getOutputStream().write(accept?1:0);socket.getOutputStream().flush();
   }
   runOnUiThread(this::finish);
  }catch(Exception ex){if(!stopped)runOnUiThread(()->{caption.setText("Setup stopped. Check the PC and try again.");body.postDelayed(this::finish,4000);});}
  finally{closeSockets();try{if(ks!=null)ks.deleteEntry(alias);}catch(Exception ignored){}}
 }
 void closeSockets(){try{if(server!=null)server.close();}catch(Exception ignored){}try{if(client!=null)client.close();}catch(Exception ignored){}}
 @Override protected void onStop(){stopped=true;answer.countDown();closeSockets();super.onStop();finish();}
}

