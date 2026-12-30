package local.ondemand;
import android.app.*;import android.view.*;import android.widget.*;import org.json.*;import java.util.*;
/** Remote-first filtered discovery. Filters and loaded posters survive title/Back navigation. */
final class DiscoverBrowser {
 final MainActivity a;String media,genre;int year;final List<JSONObject> results=new ArrayList<>();final Set<String> seen=new HashSet<>();final Map<String,Integer> offsets=new HashMap<>();final Set<String> finished=new HashSet<>();boolean busy;TextView[] filters;TextView more;CinemaUI ui;int lastFilter;
 DiscoverBrowser(MainActivity app){this(app,null);}
 DiscoverBrowser(MainActivity app,String initialType){a=app;android.content.SharedPreferences p=a.getSharedPreferences("discover",0);media=initialType!=null?initialType:p.getString("type","movie");genre=p.getString("genre","");year=p.getInt("year",0);a.current=this::show;show();}
 String label(){return media.equals("both")?"Movies & Series":media.equals("series")?"Series":"Movies";}
 void save(){a.getSharedPreferences("discover",0).edit().putString("type",media).putString("genre",genre).putInt("year",year).apply();}
 void change(String type,String g,int y){if(media.equals(type)&&genre.equals(g)&&year==y)return; int keep=filters[2].hasFocus()?2:filters[1].hasFocus()?1:0;media=type;genre=g;year=y;save();results.clear();seen.clear();offsets.clear();finished.clear();busy=false;lastFilter=keep;show();}
 void show(){
  ui=new CinemaUI(a,"Discovery",false);
  ui.leave=()->{
   epoch++;
   for(java.util.concurrent.Future<?> job:jobs.values())job.cancel(false);
   jobs.clear();cards.clear();requested.clear();images.clear();
   line=null;scroll=null;more=null;empty=null;filters=null;ui=null;
  };
  busy=false;failed=false;
  ui.gradient(ui.root,0,0,960,350,android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,0xff192837,0xff080f17,0xff020507);
  ui.nav();
  ui.text(ui.root,"Discovery",27,32,56,225,39,true);
  a.status=ui.text(ui.root,"",13,265,61,660,31,false);
  a.status.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);a.status.setTextColor(0xffbdc8d5);
  filters=new TextView[]{
   chip(label(),0,32,168,this::chooseType),
   chip(genre.isEmpty()?"All genres":genre,1,211,176,this::chooseGenre),
   chip(year==0?"Any year":String.valueOf(year),2,398,140,this::chooseYear),
   chip("Reset",3,549,96,()->change("movie","",0)),
   chip("My Library",4,787,141,()->ui.route("My Library"))
  };
  scroll=ui.put(ui.root,new ScrollView(a),0,150,960,390);
  scroll.setVerticalScrollBarEnabled(false);scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
  scroll.setFocusable(false);scroll.setSmoothScrollingEnabled(true);
  a.rows=new LinearLayout(a);a.rows.setOrientation(LinearLayout.VERTICAL);
  a.rows.setPadding(0,0,0,a.dp(22));scroll.addView(a.rows,new ScrollView.LayoutParams(-1,-2));
  initGrid();
  for(View tab:ui.tabs)tab.setNextFocusDownId(filters[0].getId());
  filters[lastFilter].requestFocus();
  if(results.isEmpty()&&!done())load();else draw();
 }
 TextView chip(String name,int index,int x,int width,Runnable action){
  return ui.button(ui.root,name+(index<3?"   ▾":""),"filter"+index,x,102,width,35,15,
   index<3?0x554a637c:0x343f5368,action);
 }
 void chooseType(){
  new CinemaMenu(a).setTitle("Show").setSingleChoiceItems(new String[]{"Movies","Series","Movies & Series"},
   media.equals("movie")?0:media.equals("series")?1:2,(d,n)->{
    d.dismiss();change(new String[]{"movie","series","both"}[n],genre,year);
   }).setNegativeButton("Cancel",null).show();
 }
 void chooseGenre(){int chosen=0;for(int i=1;i<DiscoverFilter.GENRES.length;i++)if(DiscoverFilter.GENRES[i].equals(genre))chosen=i;new CinemaMenu(a).setTitle("Genre").setSingleChoiceItems(DiscoverFilter.GENRES,chosen,(d,n)->{d.dismiss();change(media,n==0?"":DiscoverFilter.GENRES[n],year);}).setNegativeButton("Cancel",null).show();}
 void chooseYear(){
  int now=Calendar.getInstance().get(Calendar.YEAR);
  CinemaMenu menu=new CinemaMenu(a).setTitle("Release year · Series use first year");
  menu.row("Any year",year==0,()->{menu.dismiss();change(media,genre,0);});
  LinearLayout row=null;
  for(int y=now;y>=1920;y--){
   final int value=y;
   if((now-y)%5==0){row=new LinearLayout(a);menu.body.addView(row);}
   TextView cell=new TextView(a);cell.setText(String.valueOf(y));cell.setGravity(Gravity.CENTER);cell.setTextSize(15);
   CinemaMenu.focusStyle(a,cell,11);
   cell.setOnClickListener(v->{menu.dismiss();change(media,genre,value);});
   LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,a.dp(42),1);
   lp.setMargins(a.dp(2),a.dp(2),a.dp(2),a.dp(2));row.setWeightSum(5);row.addView(cell,lp);
   if(year==y)menu.preferred=cell;
  }
  menu.setNegativeButton("Cancel",null).show();
 }
 List<String> types(){return media.equals("both")?Arrays.asList("movie","series"):Collections.singletonList(media);}
 boolean done(){for(String t:types())if(!finished.contains(t)&&!(t.equals("series")&&year>0&&year<1960))return false;return true;}
 String summary(){return label()+" · "+(genre.isEmpty()?"All genres":genre)+" · "+(year==0?"Any year":year)+(!media.equals("movie")&&year>0?" (series first year)":"");}
 final List<View> cards=new ArrayList<>();
 final Map<Integer,java.util.concurrent.Future<?>> jobs=new HashMap<>();
 final Set<Integer> requested=new HashSet<>();
 FrameLayout line;
 final List<ImageView> images=new ArrayList<>();
 ScrollView scroll;
 TextView empty;
 int columns,token;
 volatile int epoch;
 long started;
 int remaining;
 boolean failed;

 void initGrid(){
  cards.clear();requested.clear();jobs.clear();line=null;
  token=a.generation;epoch++;columns=5;images.clear();

  scroll.setOnScrollChangeListener((v,x,y,ox,oy)->loadVisible());
  empty=a.text("",15);empty.setGravity(Gravity.CENTER);empty.setPadding(0,a.dp(24),0,a.dp(20));a.rows.addView(empty);
  more=new TextView(a);more.setTextSize(15);more.setGravity(Gravity.CENTER);
  CinemaMenu.focusStyle(a,more,20);more.setTag("discover:more");more.setOnClickListener(v->load());
  LinearLayout.LayoutParams footer=new LinearLayout.LayoutParams(a.dp(204),a.dp(40));
  footer.gravity=Gravity.CENTER_HORIZONTAL;footer.topMargin=a.dp(8);a.rows.addView(more,footer);
  more.setOnKeyListener((v,k,e)->{
   if(k!=19)return false;
   if(e.getAction()==0)(cards.isEmpty()?filters[0]:cards.get(cards.size()-1)).requestFocus();
   return true;
  });
  for(int i=0;i<filters.length;i++){
   final int index=i;
   filters[i].setOnKeyListener((v,k,e)->{
    View next=k==21?filters[Math.max(0,index-1)]:k==22?filters[Math.min(filters.length-1,index+1)]:k==20?cards.isEmpty()?more:cards.get(0):k==19?ui.tabs.get(3):null;
    if(next==null)return false;
    if(e.getAction()==0&&next.isEnabled()&&next.getVisibility()==View.VISIBLE){if(k==20)lastFilter=index;next.requestFocus();}
    return true;
   });
  }
 }
 void loadVisible(){
  if(scroll==null||token!=a.generation||cards.isEmpty()||scroll.getHeight()==0)return;
  int h=a.dp(157);
  int first=scroll.getScrollY()/h*columns;
  int end=Math.min(cards.size(),((scroll.getScrollY()+scroll.getHeight()+h-1)/h+1)*columns);
  for(Iterator<Map.Entry<Integer,java.util.concurrent.Future<?>>> it=jobs.entrySet().iterator();it.hasNext();){
   Map.Entry<Integer,java.util.concurrent.Future<?>> entry=it.next();
   int i=entry.getKey();
   if(entry.getValue().isDone())it.remove();
   else if(i<first-columns||i>=end){
    if(entry.getValue().cancel(false))requested.remove(i);
    it.remove();
   }
  }
  for(int i=first;i<end;i++)if(requested.add(i)){
   ImageView image=images.get(i);
   java.util.concurrent.Future<?> job=a.artwork(image,ui.art(results.get(i)),token,640,480,results.get(i).optString("poster"),a.gridImages);
   if(job!=null)jobs.put(i,job);
  }
 }
 void draw(){
  for(int i=cards.size();i<results.size();i++){
   final int at=i;
   JSONObject m=results.get(i);
   String t=m.optString("type","movie");
   if(at%columns==0){
    line=new FrameLayout(a);line.setClipChildren(false);
    a.rows.addView(line,a.rows.getChildCount()-2,new LinearLayout.LayoutParams(-1,a.dp(157)));
   }
   int x=32+at%columns*182;
   String id=m.optString("id"),name=ui.name(m);
   FrameLayout card=ui.card(line,"discover:title:"+t+":"+id,name,"","",x,6,168,95,null,()->ui.open(m,t));
   ImageView image=ui.image(card,"",0,0,168,95,0,"");images.add(image);
   ui.progress(card,ui.last(m),168,95);
   ui.text(line,name,14,x+2,105,165,20,true);
   String info=(t.equals("series")?"Series":"Movie");
   int date=DiscoverFilter.year(m);
   if(date>0)info+="  ·  "+date;
   if(m.optDouble("imdbRating",0)>0)info+="  ·  ★ "+m.optString("imdbRating");
   if(t.equals("movie")&&WatchLibrary.watched(a,id))info+="  ✓";
   ui.text(line,info,12,x+2,125,166,18,false).setTextColor(0xffabb8c7);
   card.setContentDescription(name+" · "+info);
   card.setOnLongClickListener(v->{CinemaLibrary.menu(a,m,t,()->{if(token==a.generation){a.restoreFocus=(String)v.getTag();show();}});return true;});
   cards.add(card);
   card.setOnKeyListener((v,k,e)->{
    View next=k==21?cards.get(at%columns==0?at:at-1):k==22?cards.get(at%columns==columns-1?at:Math.min(at+1,cards.size()-1)):k==19?at<columns?filters[lastFilter]:cards.get(at-columns):k==20?at+columns<cards.size()?cards.get(at+columns):more.getVisibility()==View.VISIBLE?more:v:null;
    if(next==null)return false;
    if(e.getAction()==0)next.requestFocus();
    return true;
   });
  }
  empty.setVisibility(results.isEmpty()||results.size()>=200?View.VISIBLE:View.GONE);
  empty.setText(results.size()>=200?"200 matches shown · Narrow the filters to explore further.":busy?"Finding titles…":done()?"No matches found.":"Load more to keep looking.");
  more.setVisibility(!done()&&results.size()<200&&(!busy||!cards.isEmpty())?View.VISIBLE:View.GONE);
  more.setText(busy?"Loading…":"Load more titles");
  a.status.setText((busy?"Loading · ":"")+summary()+" · "+results.size()+" matches"+(failed?" · Some titles could not load. Retry Load more.":""));
  if(!ui.target.isEmpty()){
   View target=ui.root.findViewWithTag(ui.target);
   if(target!=null){target.requestFocus();ui.target="";}
  }
  scroll.post(this::loadVisible);
 }
 void load(){
  if(busy||done()||results.size()>=200)return;
  busy=true;failed=false;started=android.os.SystemClock.elapsedRealtime();
  final int version=epoch,screen=token;
  final String g=genre;final int y=year;
  final Api api=a.api;
  remaining=0;draw();
  for(String t:types()){
   if(finished.contains(t)||t.equals("series")&&y>0&&y<1960)continue;
   remaining++;
   final int skip=offsets.getOrDefault(t,0);
   a.filtersPool.submit(()->{
    if(version!=epoch||screen!=a.generation)return;
    List<JSONObject> added=new ArrayList<>();
    int next=skip;boolean ended=false,error=false;
    try{
     // When both filters apply, the server filters by year and we match genres locally.
     for(int page=0;page<3;page++){
      if(version!=epoch||screen!=a.generation)return;
      JSONArray batch=api.discoverPage(t,g,y,next);
      if(batch==null)throw new java.io.IOException();
      if(batch.length()==0){ended=true;break;}
      next+=50;
      for(int i=0;i<batch.length();i++){
       JSONObject m=batch.optJSONObject(i);
       if(m!=null&&DiscoverFilter.accepts(m,g,y)&&!m.optString("id").isEmpty()){
        m.put("type",t);added.add(m);
       }
      }
      if(!added.isEmpty()||y==0||g.isEmpty())break;
     }
    }catch(Exception e){error=true;}
    final int position=next;final boolean last=ended,problem=error;
    a.clock.post(()->{
     if(version!=epoch||screen!=a.generation||a.isFinishing())return;
     offsets.put(t,position);if(last)finished.add(t);failed|=problem;busy=--remaining>0;
     int before=results.size();boolean advance=more.hasFocus();
     for(JSONObject m:added)if(results.size()<200&&seen.add(t+":"+m.optString("id")))results.add(m);
     draw();
     if(advance&&results.size()>before)cards.get(before).requestFocus();
     else if(advance&&more.getVisibility()!=View.VISIBLE)(cards.isEmpty()?filters[0]:cards.get(cards.size()-1)).requestFocus();
     android.util.Log.d("CinemaDiscover","grid ready ms="+(android.os.SystemClock.elapsedRealtime()-started)+" added="+(results.size()-before)+" total="+results.size()+" error="+problem);
    });
   });
  }
 }
}