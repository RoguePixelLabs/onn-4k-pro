package local.ondemand;

import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Explicit source selection. Selecting a row is the only playback action here. */
final class SourceScreen {
 final MainActivity a;
 final SourcePicker picker;
 final CinemaUI ui;
 final LinearLayout choices;
 final ScrollView scroll;
 final ArrayList<Button> entries=new ArrayList<>();
 SourceScreen(SourcePicker p){this(p,-1,false);}
 SourceScreen(SourcePicker p,int number,boolean unavailable){
  picker=p;a=p.a;
  SourceExperience.read(a,p.all);p.readOptions();
  ui=new CinemaUI(a,"Sources",false);p.bind();
  FrameLayout page=ui.canvas;
  JSONObject m=a.selected==null?new JSONObject():a.selected,episode=null;
  JSONArray videos=m.optJSONArray("videos");
  if(videos!=null)for(int i=0;i<videos.length();i++){
   JSONObject v=videos.optJSONObject(i);
   if(v!=null&&p.id.equals(v.optString("id"))){episode=v;break;}
  }
  String art=episode==null?ui.art(m):EpisodeInfo.image(episode,m);
  ui.image(page,art,0,0,960,540,0,ui.art(m));
  ui.gradient(page,0,0,960,540,GradientDrawable.Orientation.LEFT_RIGHT,0x60020a10,0x44020a10,0xed050a10,0xff03070d);
  ui.gradient(page,0,0,960,540,GradientDrawable.Orientation.BOTTOM_TOP,0xff020407,0xd9040910,0x1803060b,0x9b030609);
  TextView exit=ui.button(page,"‹   Cinema","back",32,24,113,36,16,ui.glass,a::onBackPressed);
  String context=episode==null?"MOVIE":("SEASON "+episode.optInt("season")+"    •    EPISODE "+episode.optInt("episode"));
  ui.text(page,context,11,40,210,418,20,true).setLetterSpacing(.17f);
  TextView name=ui.text(page,m.optString("name",p.name),32,39,234,412,80,true);
  name.setMaxLines(2);name.setGravity(Gravity.BOTTOM);name.setAutoSizeTextTypeUniformWithConfiguration(a.dp(17),a.dp(32),2,0);
  String sub=episode==null?m.optString("releaseInfo")+"    "+m.optString("runtime"):episode.optString("title",episode.optString("name",p.name));
  ui.text(page,sub,17,41,322,411,28,true);
  String plot=episode==null?m.optString("description"):episode.optString("overview",episode.optString("description",m.optString("description")));
  TextView desc=ui.text(page,plot,14,41,355,410,79,false);desc.setMaxLines(4);desc.setLineSpacing(2,1.04f);
  TextView info=exit;
  if(p.type.equals("series")){
   info=ui.button(page,"Episode info","info",40,458,141,36,14,ui.glass,()->a.go(()->{
    a.screen(p.name,"Episode details");
    a.rows.addView(SelectionInfo.create(a,p.id,p.type),new LinearLayout.LayoutParams(-1,a.dp(426)));
    a.focus();
   }));
  }
  long pos=ui.position(p.id);
  TextView reset=pos>0?ui.button(page,"Reset  "+PlaybackUi.time(pos),"reset",info==exit?40:193,458,165,36,14,ui.glass,()->new CinemaMenu(a).setTitle("Start from the beginning?").setMessage("This clears the saved position for this title.").setPositiveButton("Reset",(dlg,k)->{ui.history.edit().putLong("position."+p.id,0).apply();p.show();}).setNegativeButton("Cancel",null).show()):null;
  FrameLayout panel=ui.put(page,new FrameLayout(a),480,21,453,498);
  panel.setBackground(ui.shape(0xe6111820,24,0));
  panel.setClipToOutline(true);panel.setClipChildren(true);
  ui.text(panel,number<0?"Choose a source":unavailable?"Unavailable sources":"All sources",23,24,16,400,36,true);
  a.status=ui.text(panel,p.id.equals(a.failedSourceId)&&!a.failedSourceMessage.isEmpty()?"Playback failed · choose another source":p.languageTitle(),12,25,54,406,37,false);
  a.status.setMaxLines(2);a.status.setTextColor(0xffbac6d3);
  TextView filters=ui.button(panel,"Filters","filters",24,96,93,32,14,ui.glass,a::filters);
  TextView sort=ui.button(panel,p.options.order.equals("match")?"Best match  ⌄":"Lower demand  ⌄","order",125,96,156,32,14,ui.glass,()->{
   a.getSharedPreferences("source-picker",0).edit().putString("order",p.options.order.equals("match")?"demand":"match").apply();p.show();
  });
  TextView check=ui.button(panel,"Check sources","check",289,96,140,32,14,ui.glass,()->{if(!p.all.isEmpty())p.checkCandidates(false);else retry();});
  FrameLayout window=ui.put(panel,new FrameLayout(a),11,140,431,342);
  window.setBackground(ui.shape(0xff111820,17,0));
  window.setClipToOutline(true);window.setClipChildren(true);
  scroll=ui.put(window,new ScrollView(a),0,0,431,342);
  scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
  scroll.setClipChildren(true);scroll.setClipToPadding(true);
  scroll.setVerticalScrollBarEnabled(false);scroll.setFocusable(false);
  scroll.setVerticalFadingEdgeEnabled(true);scroll.setFadingEdgeLength(a.dp(8));
  choices=new LinearLayout(a);choices.setOrientation(1);choices.setPadding(a.dp(13),a.dp(7),a.dp(13),a.dp(10));choices.setClipToPadding(false);choices.setClipChildren(true);
  scroll.addView(choices);a.rows=choices;
  List<SourcePolicy.Source> best=p.best();int ready=0;
  for(SourcePolicy.Source s:p.all)if(s.playable())ready++;
  if(number>=0){
   List<SourcePolicy.Source> list=new ArrayList<>();
   if(!unavailable)list.addAll(best);
   for(SourcePolicy.Source s:p.all){
    if(unavailable?!s.playable():s.playable()&&!best.contains(s))list.add(s);
   }
   int begin=number*16;
   for(int i=begin;i<Math.min(begin+16,list.size());i++){
    SourcePolicy.Source s=list.get(i);
    String note=!a.accept(s.raw)?"Excluded by filters":s.reason();
    String label=SourcePolicy.summary(s)+" · "+SourcePolicy.size(s)+"\n"+s.language()+"\n"+note+(s.copies>1?" · "+s.copies+" identical listings":"");
    Button row=entry(label,"source:"+s.fingerprint,87,()->{if(s.playable())p.prepare(s,true);else p.goDetails(s);});
    row.setMaxLines(3);row.setOnLongClickListener(v->{p.goDetails(s);return true;});
   }
   if(begin+16<list.size())entry("Next page","nextPage",45,()->p.more(number+1,unavailable));
   if(number>0)entry("Previous page","prevPage",45,()->p.more(number-1,unavailable));
   entry("Back","backToSources",45,a::onBackPressed);
  }else{
  int n=Math.min(3,best.size());
  for(int i=0;i<n;i++){
   SourcePolicy.Source s=best.get(i);
   String label=SourcePolicy.summary(s).replace(" · No HDR flagged","");
   Button b=entry("▶   "+label+"\n"+s.language()+"   ·   "+SourcePolicy.size(s),"source:"+s.fingerprint,68,()->p.prepare(s,false));
   b.setOnLongClickListener(v->{p.goDetails(s);return true;});
   b.setContentDescription(label+", "+s.language()+", "+SourcePolicy.size(s)+". Hold OK for details.");
  }
  if(p.all.isEmpty()){a.status.setText("No sources found");entry("Check again","retry",48,this::retry);}
  else if(n==0)a.status.setText("No recommended match. Review other sources or adjust filters.");
  if(ready>n)entry("All sources   ("+ready+")    ›","moreSources",45,()->a.go(()->p.more(0,false)));
  if(!best.isEmpty())entry("Best match details","bestDetails",45,()->p.goDetails(best.get(0)));
  if(ready<p.all.size())entry("Unavailable   ("+(p.all.size()-ready)+")","unavailable",45,()->a.go(()->p.more(0,true)));
  if(!p.all.isEmpty())entry("Refresh sources","refresh",45,this::retry);
  }
  Button first=entries.get(0);
  exit.setNextFocusRightId(first.getId());
  info.setNextFocusRightId(reset!=null?reset.getId():first.getId());
  if(reset!=null)reset.setNextFocusRightId(first.getId());
  for(View v:new View[]{filters,sort,check})v.setNextFocusDownId(first.getId());
  for(int i=0;i<entries.size();i++){
   Button b=entries.get(i);b.setNextFocusLeftId(reset!=null?reset.getId():info.getId());b.setNextFocusRightId(b.getId());
   b.setNextFocusUpId(i==0?filters.getId():entries.get(i-1).getId());
   b.setNextFocusDownId(entries.get(Math.min(i+1,entries.size()-1)).getId());
  }
  ui.initial(first);
  android.util.Log.d("CinemaLayout","Sources ready · "+p.type+" · choices="+entries.size());
 }
 void retry(){a.sourceLoadedAt=0;a.sourceList();}
 Button entry(String label,String key,int height,Runnable action){
  Button b=picker.button(label,action);
  b.setMaxLines(2);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
  b.setTextSize(0,a.dp(14));b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setPadding(a.dp(15),0,a.dp(12),0);
  b.setBackground(ui.shape(0xff23303c,14,0));b.setLineSpacing(a.dp(3),1);
  ui.action(b,key,action);
  b.setOnFocusChangeListener((v,f)->{
   b.setBackground(ui.shape(f?-1:0xff23303c,14,0));b.setTextColor(f?0xff07111c:0xfff0f5fa);ui.zoom(b,f);
   if(f)b.post(()->{
    if(!b.isFocused()||!ui.alive())return;
    int pad=a.dp(10),top=b.getTop()-pad,bottom=b.getBottom()+pad;
    int offset=scroll.getScrollY();
    if(top<offset)scroll.smoothScrollTo(0,Math.max(0,top));
    else if(bottom>offset+scroll.getHeight())scroll.smoothScrollTo(0,bottom-scroll.getHeight());
    b.postDelayed(()->{
     if(!b.isFocused()||!ui.alive())return;
     android.graphics.Rect r=new android.graphics.Rect();
     b.getGlobalVisibleRect(r);
     int[] xy=new int[2];scroll.getLocationOnScreen(xy);
     android.util.Log.d("CinemaLayout","Source row "+entries.indexOf(b)+" offset="+scroll.getScrollY()+" bounds="+r.top+".."+r.bottom+" viewport="+xy[1]+".."+(xy[1]+scroll.getHeight()));
    },420);
   });
  });
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,a.dp(height));lp.bottomMargin=a.dp(9);choices.addView(b,lp);entries.add(b);return b;
 }
}





