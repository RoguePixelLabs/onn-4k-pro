package local.ondemand;

import java.util.Deque;

/** Only an explicit Play request may arm autoplay. Revisiting the source page never does. */
final class PlaybackRoute implements Runnable {
 private final Runnable arm,show;
 private boolean fresh=true;
 PlaybackRoute(Runnable arm,Runnable show){this.arm=arm;this.show=show;}
 @Override public void run(){
  if(fresh){fresh=false;arm.run();}
  show.run();
 }
 static void skipAutomaticPicker(Deque<Runnable> back,Deque<String> focus){
  if(back.peek() instanceof PlaybackRoute){
   back.pop();
   if(!focus.isEmpty())focus.pop();
  }
 }
}
