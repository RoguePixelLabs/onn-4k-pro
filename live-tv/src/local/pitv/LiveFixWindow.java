package local.pitv;

/** A tune is successful only after consecutive intervals of audio AND video progress. */
final class LiveFixWindow {
 static final long EXPIRY=7L*24*60*60*1000;
 static boolean valid(long saved,long now){return saved>0&&now>=saved&&now-saved<EXPIRY;}
 enum Result{WAIT,SAVE,FORGET}
 private long goodMs,badMs;
 void reset(){goodMs=badMs=0;}
 Result sample(long ms,boolean eligible,boolean stable,int frames,int lost,int audio,int audioLost){
  if(!eligible||ms<3000||ms>8500){reset();return Result.WAIT;}
  boolean ok=stable&&frames>=30&&audio>=5&&9L*lost<frames&&9L*audioLost<audio;
  goodMs=ok?goodMs+ms:0;badMs=ok?0:badMs+ms;
  if(goodMs>=30000){reset();return Result.SAVE;}
  if(badMs>=15000){reset();return Result.FORGET;}
  return Result.WAIT;
 }
}
