package local.ondemand;
import android.app.*;import android.content.*;import android.view.*;import android.widget.*;import java.util.*;
/** Small remote-first source list; all uncertain alternatives remain inspectable. */
final class SourcePicker {
 final MainActivity a;final List<SourcePolicy.Source> all;final String id,name,type;boolean busy;int token;SourcePolicy.Options options;
 SourcePicker(MainActivity a,List<SourcePolicy.Source> all,String id,String name,String type){this.a=a;this.all=all;this.id=id;this.name=name;this.type=type;SourceExperience.read(a,all);readOptions();}
 void readOptions(){SharedPreferences p=a.getSharedPreferences("source-picker",0);options=new SourcePolicy.Options();options.language=p.getString("language","fallback");options.order=p.getString("order","match");options.experimental=p.getBoolean("experimental",false);options.skipStalled=p.getBoolean("avoid-stalls",true);options.maxGb=a.getSharedPreferences("filters",0).getFloat("gb",0);}
 List<SourcePolicy.Source> accepted(){List<SourcePolicy.Source> list=new ArrayList<>();for(SourcePolicy.Source s:all)if(a.accept(s.raw))list.add(s);return list;}
 List<SourcePolicy.Source> best(){return SourcePolicy.recommended(accepted(),options);}
 String languageTitle(){return options.language.equals("audio")?"English audio only":options.language.equals("any")?"Any language":"English audio, else English subtitles";}
 void bind(){a.picker=this;token=a.generation;}
 Button button(String text,Runnable action){Button b=a.button(text,action);b.setId(View.generateViewId());b.setTag(text);b.setBackground(a.shape(0xff1c2936,0,15));b.setOnFocusChangeListener((v,f)->{b.setBackground(a.shape(f?-1:0xff1c2936,0,15));b.setTextColor(f?0xff07111c:-1);b.animate().translationZ(f?a.dp(4):0).setDuration(140).start();});b.setTextSize(13);b.setPadding(a.dp(9),a.dp(4),a.dp(9),a.dp(4));return b;}
 Button compact(LinearLayout rail,String text,int height,Runnable action){Button b=button(text,action);b.setTextSize(11);b.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);b.setPadding(a.dp(9),a.dp(3),a.dp(9),a.dp(3));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,a.dp(height));p.bottomMargin=a.dp(5);rail.addView(b,p);return b;}
 void show(){new SourceScreen(this);}
 void wire(){List<View> focus=new ArrayList<>();collect(a.rows,focus);for(View v:focus)v.setOnKeyListener((view,key,event)->{int direction=key==KeyEvent.KEYCODE_DPAD_DOWN?View.FOCUS_DOWN:key==KeyEvent.KEYCODE_DPAD_UP?View.FOCUS_UP:key==KeyEvent.KEYCODE_DPAD_LEFT?View.FOCUS_LEFT:key==KeyEvent.KEYCODE_DPAD_RIGHT?View.FOCUS_RIGHT:0;if(direction==0)return false;View art=a.rows.findViewWithTag("selection:artwork");View next=direction==View.FOCUS_LEFT&&art!=null?art:view.focusSearch(direction);if(next!=null&&next!=view&&event.getAction()==KeyEvent.ACTION_DOWN)next.requestFocus();return true;});}
 void collect(View v,List<View> out){if(v.isFocusable()&&v instanceof Button)out.add(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),out);}}
 void goDetails(SourcePolicy.Source s){a.go(()->details(s));}
 void more(int page,boolean unavailable){new SourceScreen(this,page,unavailable);}
 static String safe(String s){return s.replaceAll("https?://\\S+","[address hidden]");}
 void details(SourcePolicy.Source s){a.screen(SourcePolicy.summary(s),s.language()+" · "+SourcePolicy.size(s)+"\n"+s.reason());bind();a.rows.addView(a.text("Connection: "+s.checkState+"\n"+(s.header==null?"Details are release-label hints; unknown fields remain uncertain.":"Video header inspected; this does not establish smooth playback."),14));if(s.header!=null){StringBuilder tracks=new StringBuilder();for(MediaHeader.Track t:s.header.tracks)if(t.type==2||t.type==17)tracks.append(t.type==2?"Audio: ":"Subtitles: ").append(t.lang.isEmpty()?"unknown":t.lang).append(t.forced?" (forced only)":"").append("  ");if(tracks.length()>0)a.rows.addView(a.text(tracks.toString(),14));}
  if(s.playable()){a.rows.addView(button("Play this source",()->prepare(s,true)));a.rows.addView(button("Check connection and language",()->inspect(s)));}TextView release=a.text(safe(s.label),13);release.setPadding(0,a.dp(10),0,a.dp(10));a.rows.addView(release);a.rows.addView(button("Back",a::onBackPressed));wire();a.focus();}
 void inspect(SourcePolicy.Source s){if(busy)return;busy=true;final int g=a.generation;a.status.setText("Checking a bounded video header · no decoder or download transfer");a.worker.submit(()->{try{a.probe.inspect(s);if(!s.englishAudio()&&!s.englishSubs()&&s.subsReported)a.probe.checkExternalSubtitle(s);}catch(Exception ignored){s.connected=false;s.checkState="Connection / header check failed · details remain uncertain";s.failedUntil=System.currentTimeMillis()+5*60*1000L;}a.clock.post(()->{busy=false;if(g==a.generation&&!a.isFinishing())details(s);});});}
 void checkCandidates(boolean play){if(busy)return;busy=true;final int g=a.generation;List<SourcePolicy.Source> list=best();if(list.isEmpty()){list=new ArrayList<>();for(SourcePolicy.Source s:accepted())if(s.playable()&&(s.smooth()||options.experimental))list.add(s);}final List<SourcePolicy.Source> check=new ArrayList<>(list.subList(0,Math.min(3,list.size())));a.status.setText("Checking up to 3 candidates · bounded requests · no playback");a.worker.submit(()->{int n=0;for(SourcePolicy.Source s:check){if(g!=a.generation||Thread.currentThread().isInterrupted())break;try{a.probe.inspect(s);if(!s.englishAudio()&&!s.englishSubs()&&s.subsReported)a.probe.checkExternalSubtitle(s);}catch(Exception ignored){s.connected=false;s.checkState="Connection check failed; retry from Details";s.failedUntil=System.currentTimeMillis()+5*60*1000L;}n++;}final int count=n;a.clock.post(()->{busy=false;if(g!=a.generation||a.isFinishing())return;show();a.status.setText("Checked "+count+" candidates. "+best().size()+" device-compatible language matches.\nA brief connection sample does not guarantee speed or smooth decoding.");});});}
 void prepareNext(Set<String> tried){
  if(busy||a.picker!=this||!a.foreground||!id.equals(a.videoId))return;
  if(tried.size()<3){
   List<SourcePolicy.Source> remaining=accepted();
   remaining.removeIf(candidate->tried.contains(candidate.url));
   for(SourcePolicy.Source candidate:SourcePolicy.recommended(remaining,options)){
    tried.add(candidate.url);
    prepare(candidate,false,tried);
    return;
   }
  }
  show();
  a.status.setText("No matching stream confirmed. Choose manually under More sources.");
 }
 void prepare(SourcePolicy.Source s,boolean manual){prepare(s,manual,null);}
 void prepare(SourcePolicy.Source s,boolean manual,Set<String> tried){if(busy)return;busy=true;final int g=a.generation;a.status.setText("Checking selected source and language before playback…");android.widget.LinearLayout preparing=new android.widget.LinearLayout(a);preparing.setGravity(android.view.Gravity.CENTER_VERTICAL);preparing.setPadding(a.dp(24),a.dp(18),a.dp(24),a.dp(18));preparing.addView(new android.widget.ProgressBar(a),new android.widget.LinearLayout.LayoutParams(a.dp(34),a.dp(34)));android.widget.TextView note=a.text(tried==null?"Checking connection and language…":"Checking source "+tried.size()+" of up to 3…",16);note.setPadding(a.dp(18),0,0,0);preparing.addView(note);final CinemaMenu waiting=new CinemaMenu(a).setTitle("Preparing video…").setView(preparing).lock().setNegativeButton("Cancel",(d,w)->{a.generation++;busy=false;a.status.setText("Playback cancelled");});a.prepareDialog=waiting;waiting.show();a.worker.submit(()->{boolean ok=true;try{if(!s.connected||System.currentTimeMillis()-s.checkedAt>5*60*1000L)a.probe.inspect(s);if(!s.englishAudio()&&!s.englishSubs()&&s.subsReported)a.probe.checkExternalSubtitle(s);}catch(Exception ignored){ok=false;s.connected=false;s.checkState="Source unavailable or metadata timed out";s.failedUntil=System.currentTimeMillis()+5*60*1000L;}final boolean ready=ok;a.clock.post(()->{waiting.dismiss();if(a.prepareDialog==waiting)a.prepareDialog=null;busy=false;if(g!=a.generation||a.isFinishing())return;if(!manual&&s.dv&&tried==null){
     Set<String> skipped=new HashSet<>();
     skipped.add(s.url);
     prepareNext(skipped);
     return;
    }
    if(tried!=null){
     if(!a.foreground||a.picker!=this||!id.equals(a.videoId))return;
     if(!ready||!SourcePolicy.recommended(Collections.singletonList(s),options).contains(s)){
      prepareNext(tried);
      return;
     }
    }
    if(!ready){details(s);a.status.setText("Could not confirm this source. Try another or retry the check.");return;}boolean compatible=s.smooth()||options.experimental;boolean language=options.language.equals("any")||s.englishAudio()||options.language.equals("fallback")&&s.englishSubs();boolean audioConfirmed=s.header!=null&&s.header.englishAudio();if(!manual&&!compatible){show();a.status.setText("The inspected format/language does not match device-compatible. Other options remain available.");return;}
    start(s,!language||!audioConfirmed&&!s.englishSubs());
   });});}
 void start(SourcePolicy.Source s,boolean override){String mode=override||options.language.equals("any")?"any":s.header!=null&&s.header.englishAudio()?"audio":s.englishSubs()?"subs":"audio";a.go(()->a.playConfigured(s.url,id,name,mode,s.header,s.externalSub,SourceExperience.key(s)));}
}




