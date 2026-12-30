package local.pitv;
class PlaybackTest extends LiveFixTest {
 public static void main(String[] args){
  PlaybackHealthPolicy p=new PlaybackHealthPolicy();
  assert !p.expand(true,true,false,1500,1,0);
  assert !p.expand(true,true,true,1500,2,0);
  assert p.expand(true,true,false,1500,2,0);
  assert !p.expand(true,true,false,1500,3,2);
  for(int i=0;i<6;i++)assert p.evaluate(false,true,true,true,150,0,215,0,0,.1,false)==(i==5?PlaybackHealthPolicy.Action.SAVE_BUFFER:PlaybackHealthPolicy.Action.NONE);
  p=new PlaybackHealthPolicy();assert p.expand(true,true,false,3000,0,2);
  for(int i=0;i<3;i++)assert p.evaluate(false,true,true,true,0,0,0,0,0,.1,false)==(i==2?PlaybackHealthPolicy.Action.ROLLBACK:PlaybackHealthPolicy.Action.NONE);
  for(int sign:new int[]{1,-1})for(int jump:new int[]{0,19200,24500,26250}){
   TsAudioRepair.Retimer t=new TsAudioRepair.Retimer(500);
   for(int i=0;i<40;i++){
    long v=(TsAudioRepair.WRAP-21000+i*3600+(i>=28?27000:0))&TsAudioRepair.MASK;
    t.rewrite(pes(224,v));byte[] a=pes(192,(v+(i>=10&&i<20?jump*sign:0))&TsAudioRepair.MASK);
    t.rewrite(a);assert TsAudioRepair.readPts(a,13)==((v+45000)&TsAudioRepair.MASK):i;
   }
  }
  System.out.println("PASS adaptive buffer, rollback, bidirectional PTS jumps, shared resets, wrap and manual delay");
 }
}
