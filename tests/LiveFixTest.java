package local.pitv;
import static local.pitv.LiveFixWindow.Result.*;
public class LiveFixTest {
 static byte[] pes(int sid,long pts){
  byte[] p=new byte[188];p[0]=71;p[1]=64;p[3]=16;p[6]=1;p[7]=(byte)sid;
  p[11]=(byte)128;p[12]=5;p[13]=33;TsAudioRepair.writePts(p,13,pts);return p;
 }
 public static void main(String[] args){
  LiveFixWindow f=new LiveFixWindow();
  for(int i=0;i<5;i++)assert f.sample(5000,true,true,120,0,190,0)==WAIT;
  assert f.sample(5000,true,true,120,0,0,100)==WAIT;
  for(int i=0;i<5;i++)assert f.sample(5000,true,true,120,0,190,0)==WAIT;
  assert f.sample(5000,true,true,120,0,190,0)==SAVE;
  for(int i=0;i<2;i++)assert f.sample(5000,true,true,120,0,0,100)==WAIT;
  assert f.sample(5000,true,true,120,0,0,100)==FORGET;
  for(int i=0;i<20;i++){
   assert f.sample(5000,true,true,120,80,190,0)!=SAVE;
   assert f.sample(5000,true,false,120,0,190,0)!=SAVE;
   assert f.sample(5000,false,true,120,0,190,0)==WAIT;
  }
  assert !LiveFixWindow.valid(100,100+LiveFixWindow.EXPIRY);
  assert LiveFixWindow.valid(100,101);
  PlaybackHealthPolicy policy=new PlaybackHealthPolicy();
  policy.trial="audio";
  for(int i=0;i<12;i++)assert policy.evaluate(false,true,true,false,120,0,0,0,0,.4,false)!=PlaybackHealthPolicy.Action.SAVE_AUDIO;
  TsAudioRepair.Retimer r=new TsAudioRepair.Retimer();
  assert !r.rewrite(pes(224,90000));
  byte[] a=pes(192,380000);assert r.rewrite(a);assert TsAudioRepair.readPts(a,13)==90000;
  assert !new TsAudioRepair.Retimer().rewrite(pes(192,19000));
  for(int i=1;i<2000;i++){
   long v=90000L+i*3750;
   if(i%3==0)r.rewrite(pes(224,v));
   byte[] out=pes(192,380000L+i*3750);
   assert r.rewrite(out);
   assert TsAudioRepair.readPts(out,13)==v;
  }
  TsAudioRepair.Retimer normal=new TsAudioRepair.Retimer();
  normal.rewrite(pes(224,80000));
  assert !normal.rewrite(pes(192,83000));
  TsAudioRepair.Retimer wrap=new TsAudioRepair.Retimer();
  wrap.rewrite(pes(224,TsAudioRepair.WRAP-5000));
  byte[] across=pes(192,95000);
  assert wrap.rewrite(across);
  assert TsAudioRepair.readPts(across,13)==TsAudioRepair.WRAP-5000;
  TsAudioRepair.Retimer late=new TsAudioRepair.Retimer(500);
  late.rewrite(pes(224,90000));
  byte[] shifted=pes(192,380000);
  assert late.rewrite(shifted)&&TsAudioRepair.readPts(shifted,13)==135000;
  shifted=pes(192,382090);
  assert late.rewrite(shifted)&&TsAudioRepair.readPts(shifted,13)==137090;
  assert TsAudioRepair.distance(4,TsAudioRepair.WRAP-4)==8;
  System.out.println("PASS live fix window, silence, missed audio track, frame loss, interruption, expiry and MPEG-TS repair");
 }
}
