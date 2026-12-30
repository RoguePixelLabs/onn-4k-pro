package local.ondemand;
import org.json.JSONObject;

/** Explicit Next button. Show the new episode’s sources, never start a stream. */
final class AutoNext {
 static void advanceNow(MainActivity a,VodPlayer owner,JSONObject series,JSONObject next){
  if(a.player!=owner||!a.foreground)return;
  a.release();
  while(a.back.size()>Math.max(0,a.episodeReturnDepth)){
   a.back.pop();
   if(!a.focusBack.isEmpty())a.focusBack.pop();
  }
  a.restoreFocus="";
  
  a.seriesSeasons.put(series.optString("id"),next.optInt("season"));
  a.current=()->TitlePages.episode(a,series,next,next.optInt("season"));
  a.current.run();
 }
}

