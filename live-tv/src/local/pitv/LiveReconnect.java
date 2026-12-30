package local.pitv;
/** A fresh player gets fresh counters, but the retry budget belongs to the channel. */
final class LiveReconnect {
 private int bytes,frames,audio;
 private long lastInput,lastOutput;
 private boolean sampling,flowing;
 void reset(){sampling=flowing=false;}
 boolean stalled(long now,int input,int pictures,int played,boolean buffering){
  if(!sampling){
   lastInput=lastOutput=now;
   sampling=true;
  }else{
   if(input!=bytes)lastInput=now;
   if(pictures!=frames||played!=audio){lastOutput=now;flowing=true;}
  }
  bytes=input;frames=pictures;audio=played;
  // Bursty streams can go quiet between chunks. Never cut off good buffered frames.
  return flowing && now-lastInput>=3000 && now-lastOutput>=(buffering?1500:3000);
 }
 static long delay(int attempt){
  return attempt<1||attempt>5?-1:new long[]{500,2000,5000,10000,15000}[attempt-1];
 }
}
