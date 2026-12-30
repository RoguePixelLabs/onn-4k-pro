package local.ondemand;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import android.speech.RecognizerIntent;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.List;

final class CinemaUI {
 final MainActivity a;
 final int generation;
 final FrameLayout root,canvas;
 final SharedPreferences history;
 final String tab;
 final int glass=0x4b59616a;
 final List<View> tabs=new ArrayList<>();
 final Map<String,View> tags=new HashMap<>();
 ScrollView scroll;
 int bottom;
 String target;
 Runnable leave;
 // Back entries keep data and the activity, never a previous screen's view tree.
 static Runnable tabRoute(MainActivity host,String section){
  return ()->new CinemaUI(host,section,true).home();
 }
 static Runnable detailRoute(MainActivity host,JSONObject title,String type){
  return ()->new CinemaUI(host,type.equals("series")?"Series":"Movies",false).details(title,type);
 }
 static Runnable sourceRoute(MainActivity host,JSONObject title,JSONObject ep,String label){
  if(ep!=null)return ()->TitlePages.episode(host,title,ep,ep.optInt("season"));
  return ()->TitlePages.movie(host,title,title.optString("id"),label,false);
 }
 boolean alive(){return a.ui==this&&!a.isDestroyed()&&generation==a.generation;}
 int d(int x){return a.dp(x);}
 CinemaUI(MainActivity host,String section,boolean scrolling){
  a=host;tab=section;history=a.getSharedPreferences("history",0);
  target=a.restoreFocus;a.restoreFocus="";
  a.screen("","");a.ui=this;generation=a.generation;
  root=new FrameLayout(a);
  if(android.util.Log.isLoggable("CinemaLayout",android.util.Log.DEBUG)){
   Runnable reportFocus=this::report;
   root.getViewTreeObserver().addOnGlobalFocusChangeListener((old,now)->{root.removeCallbacks(reportFocus);root.postDelayed(reportFocus,220);});
  }
  root.setBackgroundColor(0xff020507);
  a.setContentView(root);
  if(scrolling){
   scroll=put(root,new ScrollView(a),0,0,960,540);
   scroll.setVerticalScrollBarEnabled(false);scroll.setSmoothScrollingEnabled(true);
   scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);scroll.setFocusable(false);
   canvas=new FrameLayout(a);scroll.addView(canvas,new ScrollView.LayoutParams(-1,-2));
  }else canvas=root;
  canvas.setClipChildren(false);
  a.getWindow().getDecorView().setSystemUiVisibility(5894);
 }
 <T extends View>T put(FrameLayout box,T v,int x,int y,int w,int h){
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(d(w),d(h));lp.leftMargin=d(x);lp.topMargin=d(y);
  box.addView(v,lp);return v;
 }
 GradientDrawable shape(int color,int r,int border){
  GradientDrawable b=new GradientDrawable();b.setCornerRadius(d(r));b.setColor(color);
  if(border!=0)b.setStroke(d(2),border);return b;
 }
 void gradient(FrameLayout box,int x,int y,int w,int h,GradientDrawable.Orientation orient,int... colors){
  put(box,new View(a),x,y,w,h).setBackground(new GradientDrawable(orient,colors));
 }
 TextView text(FrameLayout box,String s,int size,int x,int y,int w,int h,boolean bold){
  TextView t=put(box,new TextView(a),x,y,w,h);t.setText(s);t.setTextSize(0,d(size));t.setTextColor(-1);
  t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));t.setIncludeFontPadding(false);
  t.setGravity(Gravity.CENTER_VERTICAL);t.setMaxLines(1);t.setEllipsize(TextUtils.TruncateAt.END);
  t.setShadowLayer(d(2),0,1,0x66000000);return t;
 }
 void action(View v,String key,Runnable run){
  v.setFocusable(true);v.setFocusableInTouchMode(true);v.setClickable(true);v.setId(View.generateViewId());
  v.setTag(key);tags.put(key,v);v.setOnClickListener(b->run.run());
  if(key.equals(target))v.post(()->{if(alive()&&key.equals(target)){target="";v.requestFocus();}});
 }
 void zoom(View v,boolean f){
  float s=f?1.035f:1;v.animate().scaleX(s).scaleY(s).translationZ(f?d(5):0).setDuration(155).start();
 }
 TextView button(FrameLayout box,String name,String key,int x,int y,int w,int h,int size,int color,Runnable run){
  TextView b=text(box,name,size,x,y,w,h,true);b.setGravity(Gravity.CENTER);b.setShadowLayer(0,0,0,0);
  b.setBackground(shape(color,h/2,0));action(b,key,run);
  b.setOnFocusChangeListener((v,f)->{b.setTextColor(f?0xff090d11:-1);b.setBackground(shape(f?-1:color,h/2,0));zoom(v,f);});
  return b;
 }
 void report(){
  if(!alive()||!a.foreground)return;
  if(tab.equals("Home")&&canvas.getChildCount()>1){
   View banner=canvas.getChildAt(0),heading=canvas.getChildAt(1);
   android.util.Log.d("CinemaLayout","Home banner bottom="+banner.getBottom()+" row heading top="+heading.getTop()+" content height="+canvas.getHeight());
  }
  View v=a.getCurrentFocus();
  String key=v==null?"none":String.valueOf(v.getTag());
  if(!key.matches("nav.*|brand|settings|voice|play|more|save|season|trailer|key[0-9-]+|filter[0-2]|result[0-9]+|retry|manage"))key="tile";
  int[] counts=new int[3];inspect(root,counts);
  android.util.Log.d("CinemaLayout",tab+" "+(tags.containsKey("season")?"episodes":tags.containsKey("more")?"movie":tab.equals("Search")?"keyboard":"browse")+" focus="+key+" cards="+counts[0]+" images="+counts[1]+"/"+counts[2]);
 }
 void inspect(View v,int[] count){
  if(v instanceof ImageView){count[2]++;if(((ImageView)v).getDrawable()!=null)count[1]++;}
  if(v instanceof FrameLayout&&v.isFocusable()&&v.getContentDescription()!=null)count[0]++;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++)inspect(group.getChildAt(i),count);}
 }
 void initial(View v){if(target.isEmpty()||!tags.containsKey(target))v.requestFocus();}
 void nav(){
  FrameLayout bar=put(root,new FrameLayout(a),0,0,960,64);bar.setTranslationZ(d(10));
  bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xce03090e,0}));
  TextView brand=button(bar,"Cinema","brand",37,9,89,36,15,0,a::settings);
  brand.setPadding(d(16),0,0,0);
  put(bar,new View(a){protected void onDraw(Canvas c){
   Paint p=new Paint(3);p.setColor(brand.isFocused()?Color.BLACK:Color.WHITE);
   c.scale(getWidth()/20f,getHeight()/20f);c.drawRoundRect(1,9,19,19,2,2,p);
   c.rotate(-14,1,8);c.drawRoundRect(1,4,19,8,1,1,p);p.setColor(0xff333639);
   for(int i=4;i<18;i+=5){p.setStrokeWidth(1.6f);c.drawLine(i,8,i+2,4,p);}
  }},43,19,15,15);
  String[] names={"Home","Movies","Series","Discovery","Search"};
  int x=265;
  for(String n:names){
   int w=n.equals("Discovery")?119:n.equals("Search")?103:82;
   TextView v=button(bar,n,"nav"+n,x,12,w,31,15,n.equals(tab)?0x68b7bdc3:0,()->route(n));
   if(n.equals("Search")){v.setPadding(d(18),0,0,0);icon(bar,x+11,19,17,v,false);}
   tabs.add(v);x+=w+5;
  }

  brand.setContentDescription("Cinema settings");
 }
 void icon(FrameLayout p,int x,int y,int size,TextView owner,boolean mic){
  View glyph=put(p,new View(a){protected void onDraw(Canvas c){
   c.scale(getWidth()/24f,getHeight()/24f);Paint pen=new Paint(3);pen.setColor(owner.getCurrentTextColor());
   pen.setStrokeCap(Paint.Cap.ROUND);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(2);
   if(mic){c.drawRoundRect(9,2,15,14,3,3,pen);c.drawArc(5,4,19,18,0,180,false,pen);c.drawLine(12,18,12,22,pen);c.drawLine(9,22,15,22,pen);}
   else{c.drawCircle(10,10,7,pen);c.drawLine(15,15,21,21,pen);}
  }},x,y,size,size);glyph.setTranslationZ(d(8));owner.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->glyph.invalidate());
  View.OnFocusChangeListener base=owner.getOnFocusChangeListener();owner.setOnFocusChangeListener((v,f)->{if(base!=null)base.onFocusChange(v,f);glyph.invalidate();});
 }
 void route(String name){
  if(name.equals("Discovery")){
   if(tab.equals(name)){View first=tags.get("filter0");if(first!=null)first.requestFocus();}
   else {
    String type=tab.equals("Movies")?"movie":tab.equals("Series")?"series":null;
    MainActivity host=a;host.go(()->new DiscoverBrowser(host,type));
   }
   return;
  }
  if(name.equals("Home")){a.restoreFocus="";a.back.clear();a.focusBack.clear();a.current=a::home;a.home();return;}
  if(name.equals("Search")){if(board!=null)board.getChildAt(0).requestFocus();else a.go(a::searchHome);return;}
  if(name.equals(tab)&&scroll!=null){scroll.smoothScrollTo(0,0);return;}a.go(tabRoute(a,name));
 }
 String art(JSONObject m){String b=m.optString("background");return b.startsWith("https://")?b:m.optString("poster");}
 String name(JSONObject m){return m.optString("name",m.optString("title","Untitled"));}
 ImageView image(FrameLayout box,String url,int x,int y,int w,int h,int radius,String fallback){
  ImageView v=put(box,new ImageView(a),x,y,w,h);v.setScaleType(ImageView.ScaleType.CENTER_CROP);
  if(radius>0){v.setBackground(shape(0xff15212b,radius,0));v.setClipToOutline(true);}
  if(url.startsWith("https://")){
   if(w>600)a.artwork(v,url,generation,1920,1080,fallback);
   else{
    Runnable lazy=new Runnable(){boolean requested;
     public void run(){
      if(!requested&&alive()&&v.isAttachedToWindow()&&v.getGlobalVisibleRect(new Rect())){
       requested=true;a.artwork(v,url,generation,640,480,fallback);
      }
     }};
    v.getViewTreeObserver().addOnScrollChangedListener(lazy::run);
    v.post(lazy);
   }
  }
  return v;
 }
 void hero(FrameLayout canvas,JSONObject m,String type,int height,boolean detail){
  boolean home=tab.equals("Home")&&!detail;
  image(canvas,art(m),0,0,960,height,0,m.optString("poster"));
  gradient(canvas,0,0,960,height,GradientDrawable.Orientation.LEFT_RIGHT,0xf0020609,0xb0091016,0x1104090c,0x00000000);
  gradient(canvas,0,height-113,960,114,GradientDrawable.Orientation.TOP_BOTTOM,0,0xff020507);
  if(!detail)text(canvas,type.equals("series")?"FEATURED SERIES":"FEATURED MOVIE",10,43,home?107:76,410,17,true).setLetterSpacing(.30f);
  int y=detail?79:home?132:99;
  TextView title=text(canvas,name(m).toUpperCase(Locale.ROOT),34,41,y,430,home?80:62,true);
  title.setTypeface(Typeface.create("sans-serif-black",Typeface.ITALIC));title.setMaxLines(2);
  title.setAutoSizeTextTypeUniformWithConfiguration(d(16),d(38),2,0);
  if(m.optString("logo").startsWith("https://")){
   ImageView logo=put(canvas,new ImageView(a){public void setImageBitmap(Bitmap b){super.setImageBitmap(b);if(b!=null)title.setVisibility(GONE);}},42,y,home?380:345,home?78:60);
   logo.setScaleType(ImageView.ScaleType.FIT_START);a.artwork(logo,m.optString("logo"),generation,960,440,"");
  }
  List<String> parts=new ArrayList<>();
  String year=m.optString("releaseInfo",m.optString("year"));
  if(!year.isEmpty())parts.add(year);
  JSONArray genres=m.optJSONArray("genres");if(genres!=null&&genres.length()>0)parts.add(genres.optString(0));
  int seasons=EpisodeInfo.seasons(m).size();
  if(seasons>0)parts.add(seasons+(seasons==1?" Season":" Seasons"));
  else if(!m.optString("runtime").isEmpty())parts.add(m.optString("runtime"));
  if(m.optDouble("imdbRating",0)>0)parts.add("★ "+m.optString("imdbRating"));
  text(canvas,TextUtils.join("   •   ",parts),13,43,y+(home?84:63),475,21,false);
  if(detail){TextView desc=text(canvas,m.optString("description"),15,43,167,385,66,false);desc.setMaxLines(3);desc.setLineSpacing(2,1.05f);}
 }
 void save(FrameLayout box,JSONObject m,String type,int x,int y){
  TextView plus=button(box,CinemaLibrary.saved(a,m,type)?"✓":"+","save",x,y,39,39,23,glass,()->{
   CinemaLibrary.toggle(a,m,type);((TextView)tags.get("save")).setText(CinemaLibrary.saved(a,m,type)?"✓":"+");
  });plus.setContentDescription("Toggle My Library");
 }
 void open(JSONObject m,String t){a.go(detailRoute(a,m,t));}
 void play(JSONObject m,JSONObject ep){
  if(ep!=null){
   a.go(sourceRoute(a,m,ep,name(m)));
   return;
  }
  String id=m.optString("id");
  a.go(sourceRoute(a,m,null,name(m)));
 }
 String last(JSONObject m){return m.optString("lastEpisode",m.optString("id"));}
 long position(String id){return history.getLong("position."+id,0);}
 void progress(FrameLayout box,String id,int w,int h){
  long at=position(id),duration=history.getLong("duration."+id,0);if(at<=0)return;
  if(duration<=0){TextView elapsed=text(box,android.text.format.DateUtils.formatElapsedTime(at/1000),11,7,h-23,57,18,true);
   elapsed.setGravity(Gravity.CENTER);elapsed.setBackground(shape(0xb0000000,5,0));return;}
  put(box,new View(a),9,h-10,w-18,4).setBackground(shape(0x88ffffff,2,0));
  put(box,new View(a),9,h-10,Math.max(2,(int)((w-18)*Math.min(1.0,(double)at/duration))),4).setBackground(shape(-1,2,0));
 }
 FrameLayout card(FrameLayout p,String key,String title,String url,String fallback,int x,int y,int w,int h,String id,Runnable run){
  FrameLayout v=put(p,new FrameLayout(a),x,y,w,h);v.setBackground(shape(0xff14212c,10,0));v.setClipToOutline(true);
  TextView t=text(v,title,13,8,0,w-16,h,true);t.setGravity(Gravity.CENTER);t.setMaxLines(2);
  if(!url.isEmpty())image(v,url,0,0,w,h,0,fallback);
  if(id!=null)progress(v,id,w,h);
  action(v,key,run);v.setContentDescription(title);
  v.setOnFocusChangeListener((b,f)->{v.setForeground(f?shape(0,10,-1):null);zoom(v,f);});
  return v;
 }
 void home(){
  nav();tabs.get(Arrays.asList("Home","Movies","Series","My Library").indexOf(tab)).requestFocus();
  if(tab.equals("My Library")){
   bottom=76;
   shelf("My List",CinemaLibrary.list(a,false),false);
   shelf("Liked",CinemaLibrary.list(a,true),false);
   shelf("Recently Watched",WatchLibrary.recent(a),true);
   if(bottom==76)text(canvas,"Add a movie or series with + to see it here.",18,38,120,820,55,true);
   button(canvas,"Manage library","manage",32,bottom,170,36,15,glass,()->a.go(()->CinemaLibrary.hub(a)));return;
  }
  String type=tab.equals("Series")?"series":"movie";
  boolean home=tab.equals("Home");
  // Reserve a separate clipped banner before the local history row is drawn.
  int bannerHeight=home?352:294;
  int actionY=home?256:196;
  FrameLayout feature=home?put(canvas,new FrameLayout(a),0,0,960,bannerHeight):canvas;
  if(home){
   bottom=bannerHeight+4;
   List<JSONObject> unfinished=new ArrayList<>();
   for(JSONObject old:WatchLibrary.recent(a)){
    String id=last(old);
    if(position(id)>0&&!WatchLibrary.watched(a,id))unfinished.add(old);
   }
   if(unfinished.isEmpty()){
    text(canvas,"Continue Watching",19,29,bottom,800,28,true);
    text(canvas,"Movies and episodes you pause will appear here.",15,30,bottom+35,840,27,false).setTextColor(0xffb6c1cb);
   }else shelf("Continue Watching",unfinished,true);
  }
  TextView loading=text(feature,"Loading Cinema…",17,42,home?160:125,400,44,true);
  fetch(type,data->{
   loading.setVisibility(View.GONE);
   if(data.isEmpty()){
    initial(button(canvas,"Retry catalog","retry",42,150,165,40,16,glass,()->a.current.run()));
    button(canvas,"Browse offline history","recent",42,209,228,40,15,glass,()->route("My Library"));return;
   }
   JSONObject m=data.get(0);
   hero(feature,m,type,bannerHeight,false);
   boolean series=type.equals("series");
   TextView start=button(feature,series?"▶  Episodes":position(m.optString("id"))>0?"▶  Resume":"▶  Play","play",41,actionY,series?137:113,39,16,glass,()->{if(series)open(m,type);else play(m,null);});
   start.setNextFocusUpId(tabs.get(series?2:tab.equals("Movies")?1:0).getId());save(feature,m,type,series?190:166,actionY);
   start.setOnLongClickListener(v->{open(m,type);return true;});
   if(!tab.equals("Home")){
    bottom=255;
    shelf(series?"Trending Series":"Trending Movies",data,false);
    recommend(type,data);
   }
   if(tabs.contains(a.getCurrentFocus())&&tabs.get(tab.equals("Home")?0:series?2:1).hasFocus())initial(start);
  });
 }
 // Weigh explicit likes more heavily than recent playback, separately per tab.
 void recommend(String type,List<JSONObject> trending){
  Map<String,Integer> weights=new LinkedHashMap<>();
  Set<String> used=new HashSet<>();
  for(JSONObject m:trending)used.add(m.optString("id"));
  List<JSONObject> likes=CinemaLibrary.list(a,true);
  for(JSONObject m:likes)if(type.equals(m.optString("type"))){
   used.add(m.optString("id"));vote(weights,m,5);
  }
  int count=0;
  for(JSONObject m:WatchLibrary.recent(a)){
   if(!type.equals(m.optString("type")))continue;
   used.add(m.optString("id"));
   if(CinemaLibrary.rating(a,m,type)<0||count>=20)continue;
   vote(weights,m,count++<5?3:1);
  }
  for(String g:type.equals("series")?new String[]{"Drama","Comedy","Crime"}:new String[]{"Action","Comedy","Thriller"})weights.putIfAbsent(g,0);
  List<String> genres=new ArrayList<>(weights.keySet());
  genres.sort((x,y)->Integer.compare(weights.get(y),weights.get(x)));
  // Keep the existing top three personalized genres, pinning each requested genre once.
  LinkedHashSet<String> order=new LinkedHashSet<>(Arrays.asList("Comedy","Sci-Fi"));
  order.addAll(genres.subList(0,Math.min(3,genres.size())));
  List<String> rows=new ArrayList<>(order);
  List<List<JSONObject>> batches=new ArrayList<>(Collections.nCopies(rows.size(),null));
  int[] next={0};
  int screen=generation;
  Api catalog=a.api;
  TextView loading=text(canvas,"Finding recommendations…",15,32,bottom,800,38,false);
  for(int i=0;i<rows.size();i++){
   final int index=i;
   String genre=rows.get(i);
   a.filtersPool.submit(()->{
    if(a.generation!=screen)return;
    List<JSONObject> picks=new ArrayList<>();
    try{
     JSONArray page=catalog.discoverPage(type,genre,0,0);
     for(int j=0;page!=null&&j<page.length();j++){
      JSONObject m=page.optJSONObject(j);
      if(m==null||!type.equals(m.optString("type",type))||m.optString("id").isEmpty()
         ||!DiscoverFilter.accepts(m,genre,0)||EpisodeInfo.upcoming(m)
         ||WatchLibrary.watched(a,m.optString("id"))||CinemaLibrary.rating(a,m,type)<0)continue;
      picks.add(CinemaLibrary.compact(m,type));
     }
     Map<JSONObject,Integer> scores=new IdentityHashMap<>();
     for(JSONObject m:picks){
      int score=0;
      for(String g:genres)if(DiscoverFilter.accepts(m,g,0))score+=weights.get(g);
      scores.put(m,score);
     }
     picks.sort((x,y)->Integer.compare(scores.get(y),scores.get(x)));
    }catch(Exception ignored){}
    a.clock.post(()->{
     if(!alive())return;
     batches.set(index,picks);
     // Keep the rows stable even if the requests finish in a different order.
     while(next[0]<rows.size()&&batches.get(next[0])!=null){
      int row=next[0]++;
      List<JSONObject> group=new ArrayList<>();
      for(JSONObject m:batches.get(row)){
       if(used.add(m.optString("id")))group.add(m);
       if(group.size()==14)break;
      }
      if(!group.isEmpty()){
       loading.setVisibility(View.GONE);
       shelf("Recommended · "+rows.get(row),group,false);
       android.util.Log.d("CinemaLayout",type+" recommendation "+row+" "+rows.get(row)+" cards="+group.size());
      }
     }
     if(next[0]==rows.size())loading.setVisibility(View.GONE);
    });
   });
  }
 }
 static void vote(Map<String,Integer> weights,JSONObject m,int amount){
  for(int i=1;i<DiscoverFilter.GENRES.length;i++){
   String g=DiscoverFilter.GENRES[i];
   if(DiscoverFilter.accepts(m,g,0))weights.put(g,weights.getOrDefault(g,0)+amount);
  }
 }
 void fetch(String t,java.util.function.Consumer<List<JSONObject>> done){
  a.worker.submit(()->{
   if(generation!=a.generation)return;
   List<JSONObject> titles=new ArrayList<>();
   try{
    JSONArray raw=a.api.get(Api.META+"/catalog/"+t+"/top.json",true).optJSONArray("metas");
    JSONArray data=CinemaLibrary.ranked(a,raw,t);
    for(int i=0;i<Math.min(22,data.length());i++)titles.add(CinemaLibrary.compact(data.getJSONObject(i),t));
   }catch(Exception ignored){}
   a.clock.post(()->{if(alive())done.accept(titles);});
  });
 }
 FrameLayout rail(int y,int n,int width,int height){
  HorizontalScrollView strip=put(canvas,new HorizontalScrollView(a),0,y,960,height);
  strip.setHorizontalScrollBarEnabled(false);strip.setFocusable(false);strip.setOverScrollMode(View.OVER_SCROLL_NEVER);
  FrameLayout line=new FrameLayout(a);line.setClipChildren(false);
  strip.addView(line,new FrameLayout.LayoutParams(d(48+n*width),d(height)));return line;
 }
 void shelf(String title,List<JSONObject> titles,boolean recent){
  if(titles.isEmpty())return;
  int y=bottom;bottom+=144;
  text(canvas,title,19,29,y,800,28,true);
  FrameLayout line=rail(y+26,titles.size(),183,117);
  int i=0;
  for(JSONObject m:titles){
   String t=m.optString("type","movie"),id=last(m);
   String label=recent?history.getString("name."+id,name(m)):name(m);
   int x=29+i++*183;
   FrameLayout tile=card(line,title+id,label,art(m),m.optString("poster"),x,6,174,86,recent?id:null,()->{
    if(!recent||position(id)<=0)open(m,t);
    else if(t.equals("movie"))play(m,null);
    else open(m,t);
   });
   tile.setOnLongClickListener(v->{CinemaLibrary.menu(a,m,t,()->a.current.run());return true;});
   text(line,label,13,x+3,94,170,20,false);
  }
 }
 void details(JSONObject m,String t){
  nav();tabs.get(t.equals("series")?2:1).requestFocus();
  TextView wait=text(canvas,"Loading "+name(m)+"…",17,42,143,680,40,true);
  a.worker.submit(()->{
   JSONObject found=m;
   try{found=a.api.meta(t,m.optString("id"));}catch(Exception ignored){}
   JSONObject full=found;
   a.clock.post(()->{
    if(!alive())return;
    wait.setVisibility(View.GONE);a.selected=full;a.type=t;
    hero(canvas,full,t,386,true);
    if(t.equals("series"))series(full);else movie(full);
   });
  });
 }
 void movie(JSONObject m){
  String id=m.optString("id");
  boolean resume=position(id)>0;
  TextView play=button(canvas,resume?"▶  Resume":"▶  Play","play",40,249,120,39,16,glass,()->play(m,null));
  int x=172;
  List<MovieTrailer.Link> links=MovieTrailer.links(m);
  if(!links.isEmpty()){
   button(canvas,"▶  Trailer","trailer",x,249,111,39,15,glass,()->MovieTrailer.open(a,links.get(0).id));x+=123;
  }
  save(canvas,m,"movie",x,249);
  button(canvas,"•••","more",x+50,249,40,39,14,glass,()->CinemaLibrary.menu(a,m,"movie",()->a.current.run())).setContentDescription("More options");
  play.setOnLongClickListener(v->{a.go(sourceRoute(a,m,null,name(m)));return true;});
  play.setNextFocusUpId(tabs.get(1).getId());initial(play);
  List<String> names=new ArrayList<>();List<String> roles=new ArrayList<>();
  for(String key:new String[]{"cast","director"}){
   JSONArray list=m.optJSONArray(key);if(list==null)continue;
   for(int i=0;i<list.length()&&names.size()<(key.equals("cast")&&m.optJSONArray("director")!=null?5:6);i++){
    names.add(list.optString(i));roles.add(key.equals("cast")?"Cast":"Director");
   }
  }
  if(!names.isEmpty())text(canvas,"Cast & Crew",19,38,329,600,31,true);
  for(int i=0;i<names.size();i++){
   int x0=44+i*148;String person=names.get(i);
   FrameLayout face=put(canvas,new FrameLayout(a),x0,368,118,118);face.setBackground(shape(0xff21303d,60,0));face.setClipToOutline(true);
   String[] words=person.trim().split(" +");
   String initials=person.trim().isEmpty()?"":person.substring(0,1)+(words.length>1?words[words.length-1].substring(0,1):"");
   text(face,initials,30,0,0,118,118,true).setGravity(Gravity.CENTER);
   ImageView pic=put(face,new ImageView(a),0,0,118,118);pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
   portrait(pic,person);
   text(canvas,person,13,x0-13,489,144,21,true).setGravity(Gravity.CENTER);
   text(canvas,roles.get(i),12,x0-13,509,144,18,false).setGravity(Gravity.CENTER);
  }
 }
 void portrait(ImageView view,String person){
  a.relatedWorker.submit(()->{
   if(!alive())return;
   try{
    String query=person.toLowerCase(Locale.ROOT).trim();
    if(query.isEmpty())return;
    String endpoint="https://v3.sg.media-imdb.com/suggestion/"+Api.enc(query.substring(0,1))+"/"+Api.enc(query)+".json";
    JSONArray people=a.api.get(endpoint,true,3000,4000).getJSONArray("d");
    for(int i=0;i<people.length();i++){
     JSONObject personInfo=people.getJSONObject(i);
     if(!personInfo.optString("id").startsWith("nm")||!personInfo.optString("l").equalsIgnoreCase(person))continue;
     String source=personInfo.getJSONObject("i").getString("imageUrl");
     if(!source.startsWith("https://m.media-amazon.com/images/")||!source.endsWith(".jpg"))continue;
     String thumb=source.substring(0,source.length()-4)+"._V1_UX320_.jpg";
     a.clock.post(()->{if(alive())a.artwork(view,thumb,generation,480,700,source);});break;
    }   }catch(Exception ignored){}
  });
 }
 void series(JSONObject m){
  List<Integer> seasons=new ArrayList<>(EpisodeInfo.seasons(m));
  if(seasons.isEmpty()){initial(button(canvas,"Reload episodes","retry",41,245,182,40,15,glass,()->a.current.run()));return;}
  String id=m.optString("id");JSONObject candidate=null;long latest=-1;
  for(int s:seasons)for(JSONObject v:EpisodeInfo.episodes(m,s)){
   String key=v.optString("id");if(EpisodeInfo.upcoming(v)||WatchLibrary.watched(a,key))continue;
   long time=position(key)>0?history.getLong("updated."+key,1):s>0?0:-1;
   if(candidate==null||time>latest){latest=time;candidate=v;}
  }
  final JSONObject next=candidate;
  int current=a.seriesSeasons.getOrDefault(id,next==null?seasons.get(0):next.optInt("season"));
  if(!seasons.contains(current))current=seasons.get(0);
  final int season=current;
  String label=next==null?"Episodes":(latest>0?"Resume ":"Sources  ")+"S"+next.optInt("season")+" E"+next.optInt("episode");
  TextView first=button(canvas,label,"play",40,244,193,41,16,glass,()->{if(next!=null)play(m,next);else tags.get("season").requestFocus();});
  save(canvas,m,"series",246,245);
  button(canvas,"•••","more",297,245,39,39,14,glass,()->CinemaLibrary.menu(a,m,"series",()->a.current.run()));
  text(canvas,"Episodes",23,29,322,124,38,true);
  String[] labels=new String[seasons.size()];for(int j=0;j<labels.length;j++)labels[j]=EpisodeInfo.label(seasons.get(j));
  button(canvas,EpisodeInfo.label(season)+"  ⌄","season",157,326,126,31,14,glass,()->new CinemaMenu(a).setTitle("Season").setSingleChoiceItems(labels,seasons.indexOf(season),(dialog,k)->{
   dialog.dismiss();a.seriesSeasons.put(id,seasons.get(k));a.restoreFocus="season";a.current.run();
  }).show());
  List<JSONObject> eps=EpisodeInfo.episodes(m,season);
  FrameLayout strip=rail(362,eps.size(),232,177);int i=0;
  for(JSONObject v:eps){
   int x=26+i++*232;String key=v.optString("id");String title=v.optInt("episode")+". "+v.optString("name",v.optString("title","Episode "+v.optInt("episode")));
   FrameLayout tile=card(strip,"ep"+key,title,EpisodeInfo.image(v,m),art(m),x,8,220,121,key,()->{
    if(EpisodeInfo.upcoming(v))Toast.makeText(a,EpisodeInfo.date(v),Toast.LENGTH_SHORT).show();else play(m,v);
   });
   tile.setOnLongClickListener(b->{TitlePages.watchedMenu(a,key,()->{a.restoreFocus="ep"+key;a.current.run();});return true;});
   text(strip,(WatchLibrary.watched(a,key)?"✓  ":"")+title,14,x+2,133,161,24,true);
   text(strip,v.optString("runtime",m.optString("runtime")),12,x+162,133,56,24,false).setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  }
  first.setNextFocusUpId(tabs.get(2).getId());initial(first);
 }
 TextView input,results;
 FrameLayout board;
 ScrollView matches;
 TextView[] filters=new TextView[3];
 volatile int serial;boolean numbers;
 void search(){
  gradient(canvas,0,0,960,540,GradientDrawable.Orientation.TR_BL,0xff07363b,0xff071013,0xff020405,0xff010203);
  nav();
  input=text(canvas,"",22,29,89,327,56,false);input.setBackground(shape(0x33afbbc3,17,0));input.setPadding(d(53),0,d(60),0);
  input.setSingleLine();input.setEllipsize(TextUtils.TruncateAt.START);
  icon(canvas,44,105,24,input,false);
  TextView voice=button(canvas,"","voice",302,95,44,44,14,0,this::voice);
  icon(canvas,311,105,25,voice,true);voice.setContentDescription("Voice search");
  results=text(canvas,"",23,388,76,545,39,true);
  for(int i=0;i<3;i++){
   final int k=i;String label=new String[]{"All","Movies","Series"}[i];
   filters[i]=button(canvas,label,"filter"+i,new int[]{388,459,554}[i],120,i==0?60:84,31,14,glass,()->{a.cinemaFilter=k;lookup();});
  }
  matches=put(canvas,new ScrollView(a),382,161,567,372);matches.setVerticalScrollBarEnabled(false);matches.setFocusable(false);
  board=put(canvas,new FrameLayout(a),27,160,333,326);keyboard();lookup();
 }
 void keyboard(){
  tags.keySet().removeIf(key->key.startsWith("key"));
  board.removeAllViews();String chars=numbers?"1234567890-'.&!?/:()@+*#, ":"ABCDEFGHIJKLMNOPQRSTUVWXYZ";
  for(int i=0;i<26;i++){
   int col=i%6,r=i/6;String s=chars.substring(i,i+1);
   key(s,2+col*56,5+r*52,51,()->{if(a.cinemaQuery.length()<80){a.cinemaQuery+=s;lookup();}});
  }
  key(numbers?"ABC":"123",114,213,104,()->{numbers=!numbers;keyboard();});
  key("⌫",226,213,103,()->{String q=a.cinemaQuery;if(!q.isEmpty()){a.cinemaQuery=q.substring(0,q.offsetByCodePoints(q.length(),-1));lookup();}});
  key("Space",2,265,327,()->{if(a.cinemaQuery.length()<80){a.cinemaQuery+=" ";lookup();}});
  board.getChildAt(0).requestFocus();
 }
 void key(String s,int x,int y,int w,Runnable run){
  TextView k=button(board,s,"key"+x+"-"+y,x,y,w,47,21,0x20a2acb7,run);
  k.setBackground(shape(0x20a2acb7,12,0));
  k.setOnFocusChangeListener((v,f)->{k.setTextColor(f?0xff080909:-1);k.setBackground(shape(f?-1:0x20a2acb7,f?24:12,0));zoom(k,f);});
 }
 void voice(){
  try{a.startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
   .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
   .putExtra(RecognizerIntent.EXTRA_PROMPT,"Search Cinema"),817);}
  catch(Exception e){Toast.makeText(a,"Voice search unavailable. Use the keyboard.",Toast.LENGTH_SHORT).show();}
 }
 void lookup(){
  final int request=++serial,filter=a.cinemaFilter;String q=a.cinemaQuery.trim();
  input.setText(a.cinemaQuery+"│");
  results.setText(q.isEmpty()?"Popular now":"Results for “"+q+"”");
  for(int i=0;i<3;i++){
   final int idx=i;TextView f=filters[i];
   f.setOnFocusChangeListener((v,on)->{f.setBackground(shape(on?-1:idx==a.cinemaFilter?0xff435861:glass,16,0));f.setTextColor(on?0xff000000:-1);zoom(f,on);});
   f.getOnFocusChangeListener().onFocusChange(f,f.isFocused());
  }
  tags.keySet().removeIf(key->key.startsWith("result"));
  matches.removeAllViews();
  FrameLayout grid=new FrameLayout(a);matches.addView(grid);
  TextView status=text(grid,"Searching…",16,8,12,521,36,false);
  a.clock.postDelayed(()->{
   if(!alive()||serial!=request)return;
   a.searchWorker.submit(()->{
    if(serial!=request||!alive())return;
    List<JSONObject> items=new ArrayList<>();int ok=0;
    for(String t:new String[]{"movie","series"}){
     if((filter==1&&t.equals("series"))||(filter==2&&t.equals("movie")))continue;
     if(serial!=request||generation!=a.generation)return;
     try{
      JSONArray raw=q.isEmpty()?a.api.get(Api.META+"/catalog/"+t+"/top.json",true).getJSONArray("metas"):a.api.quickSearch(t,q);
      if(raw!=null)for(int i=0;i<Math.min(20,raw.length());i++)items.add(CinemaLibrary.compact(raw.getJSONObject(i),t));
      ok++;
     }catch(Exception ignored){}
    }
    final boolean offline=ok==0;
    if(!q.isEmpty())items.sort((x,y)->Integer.compare(rank(x,q),rank(y,q)));
    a.clock.post(()->{
     if(!alive()||serial!=request)return;
     if(items.isEmpty()){status.setText(offline?"Search unavailable · try again":"No matching titles");return;}
     status.setVisibility(View.GONE);int i=0;
     for(JSONObject item:items){
      int x=7+i%2*278,y=8+i/2*175;
      String t=item.optString("type");
      card(grid,"result"+i,name(item),art(item),item.optString("poster"),x,y,266,137,null,()->open(item,t));
      text(grid,name(item),15,x+3,y+139,263,26,true);i++;
     }
    });
   });
  },300);
 }
 int rank(JSONObject m,String q){String n=name(m).toLowerCase(Locale.ROOT);String s=q.toLowerCase(Locale.ROOT);return n.equals(s)?0:n.startsWith(s)?1:2;}
}








