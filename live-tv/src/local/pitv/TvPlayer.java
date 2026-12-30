package local.pitv;
import android.app.*;import android.content.*;import android.media.*;import android.net.Uri;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;
final class TvPlayer extends FrameLayout {
 interface Host {void previous();void next();void recall();void guide();void back();void completed();void nextEpisode();}
 final LiveReconnect watch=new LiveReconnect();

 void monitorInput(){
  if(!live||!ready||paused||released||suspended||reconnect!=null||video.engine==null||
     !video.isShown()||video.manuallyPaused){watch.reset();return;}
  org.videolan.libvlc.interfaces.IMedia.Stats s=video.sample();
  if(s==null){watch.reset();return;}

  if(watch.stalled(SystemClock.elapsedRealtime(),s.readBytes,s.displayedPictures,s.playedAbuffers,video.inBuffer)
     &&scheduleReconnect())android.util.Log.i("LiveFix","Input stalled; reconnecting current channel");
 }
 int reconnectAttempts;long healthySince;Runnable reconnect;boolean released;
 Runnable onReady,onStatistics;int openCount=0;boolean miniMode=false,infoNavigation=false,consumeInfoSelectUp=false;TextView miniLabel;final VlcVideoView video;final Host host;final boolean live,hasEpisodes;LinearLayout overlay;TextView title,status,schedule,elapsed,infoProgramme,infoTechnical,infoNetwork;LinearLayout infoBar;Runnable hideInfo=()->{infoNavigation=false;if(infoBar!=null)infoBar.setVisibility(GONE);};SeekBar seek;Button play;MediaPlayer media;String url,primaryUrl;boolean ready=false,paused=false,alternate=false,suspended=false;int resumePosition=0;Handler handler=new Handler();Runnable hide=()->showControls(false);Runnable progress=new Runnable(){public void run(){if(suspended||released)return;monitorInput();if(ready&&!paused&&healthySince>0&&SystemClock.elapsedRealtime()-healthySince>=30000){reconnectAttempts=0;}if(onStatistics!=null&&ready)onStatistics.run();if(ready){if(live&&infoBar!=null&&infoBar.getVisibility()==VISIBLE)updateInfo();int pos=video.getCurrentPosition(),duration=video.getDuration();if(duration>0){seek.setMax(duration);seek.setProgress(Math.max(0,pos));elapsed.setText(format(pos)+" / "+format(duration));}}handler.postDelayed(this,1000);}};
 TvPlayer(Activity activity,String name,String address,boolean isLive,boolean episodes,Host callback){super(activity);host=callback;url=address;primaryUrl=address;live=isLive;hasEpisodes=episodes;setBackgroundColor(0xff000000);setFocusable(true);setFocusableInTouchMode(true);video=new VlcVideoView(activity);video.autoLive=isLive;video.onAdjustment=()->{watch.reset();ready=false;if(status!=null)status.setText("Adjusting playback…");};FrameLayout.LayoutParams vp=new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER);addView(video,vp);overlay=new LinearLayout(activity);overlay.setOrientation(1);overlay.setPadding(dp(22),dp(18),dp(22),dp(16));android.graphics.drawable.GradientDrawable shade=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xec091322,0x30050910,0xf2070b12});overlay.setBackground(shade);addView(overlay,new FrameLayout.LayoutParams(-1,-1));title=TvStyle.text(activity,name,24);title.setMaxLines(1);overlay.addView(title);schedule=TvStyle.text(activity,live?"Loading program information…":"",14);schedule.setMaxLines(2);overlay.addView(schedule);Space spacer=new Space(activity);overlay.addView(spacer,new LinearLayout.LayoutParams(1,0,1));status=TvStyle.text(activity,"Connecting…",13);overlay.addView(status);LinearLayout position=new LinearLayout(activity);seek=new SeekBar(activity);seek.setEnabled(!live);seek.setFocusable(!live);position.addView(seek,new LinearLayout.LayoutParams(0,dp(34),1));elapsed=TvStyle.text(activity,live?"LIVE":"",13);elapsed.setGravity(Gravity.CENTER);position.addView(elapsed,new LinearLayout.LayoutParams(dp(130),dp(34)));overlay.addView(position);LinearLayout controls=new LinearLayout(activity);Button back=button(activity,"Back",controls,()->host.back());play=button(activity,"Pause",controls,()->toggle());if(live){button(activity,"Previous",controls,()->host.previous());button(activity,"Next",controls,()->host.next());button(activity,"Last channel",controls,()->host.recall());button(activity,"Guide",controls,()->host.guide());}else{button(activity,"−10 sec",controls,()->skip(-10000));button(activity,"+10 sec",controls,()->skip(10000));if(episodes)button(activity,"Next episode",controls,()->host.nextEpisode());}button(activity,"Audio / CC",controls,()->tracks());button(activity,"More",controls,()->more());overlay.addView(controls);TextView hint=TvStyle.text(activity,live?"OK Info then ↓ Controls  ·  ← Mini guide  ·  ↑↓ Channels  ·  Back Guide":"OK controls  ·  ←→ seek  ·  Back library",11);overlay.addView(hint);seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int value,boolean user){if(user&&ready&&!live)video.seekTo(value);}public void onStartTrackingTouch(SeekBar s){handler.removeCallbacks(hide);}public void onStopTrackingTouch(SeekBar s){delayHide();}});video.setOnPreparedListener(mp->{if(suspended){video.stopPlayback();return;}cancelReconnect();watch.reset();healthySince=SystemClock.elapsedRealtime();media=mp;ready=true;if(miniLabel!=null)miniLabel.setText("PLAYING · "+title.getText());applyPreviewVolume();status.setText(live?"Live television":"Ready to watch");if(resumePosition>0&&!live)video.seekTo(resumePosition);if(!paused)video.start();else video.pause();play.setText(paused?"Play":"Pause");if(live){showControls(false);showInfo();}else delayHide();if(onReady!=null)onReady.run();});video.setOnInfoListener((mp,what,extra)->{if(what==MediaPlayer.MEDIA_INFO_BUFFERING_START)status.setText("Buffering…");if(what==MediaPlayer.MEDIA_INFO_BUFFERING_END)status.setText(live?"Live television":"Playing");return false;});video.setOnErrorListener((mp,what,extra)->{ready=false;if(released||suspended)return true;if(live&&!alternate&&url.endsWith(".m3u8")){alternate=true;open(url.substring(0,url.length()-5)+".ts");return true;}if(live&&scheduleReconnect())return true;if(miniMode&&miniLabel!=null)miniLabel.setText("Unavailable · OK to retry");showControls(true);status.setText("Stream unavailable · Retry or view diagnostics in More");return true;});video.setOnCompletionListener(mp->{ready=false;if(live){if(!scheduleReconnect()){showControls(true);status.setText("Channel disconnected · Retry stream in More");}return;}showControls(true);status.setText("Playback finished");host.completed();});createInfo(activity,name);open(address);handler.post(progress);if(live){showControls(false);showInfo();}requestFocus();}
 int dp(int n){return TvStyle.dp(getContext(),n);}Button button(Activity a,String name,LinearLayout row,Runnable action){Button b=TvStyle.button(a,name,()->{handler.removeCallbacks(hide);action.run();delayHide();});LiveStyle.button(b);b.setTextSize(12);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(34),1);p.setMargins(dp(2),0,dp(2),0);row.addView(b,p);return b;}
 static String format(int milliseconds){int seconds=Math.max(0,milliseconds)/1000;return seconds>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60):String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
 static int seekPosition(int position,int delta,int duration){return Math.max(0,Math.min(Math.max(0,duration-250),position+delta));}
 void cancelReconnect(){if(reconnect!=null)handler.removeCallbacks(reconnect);reconnect=null;}
 boolean scheduleReconnect(){if(!live||paused||suspended||released)return false;if(reconnect!=null)return true;long delay=retryDelay(reconnectAttempts+1);if(delay<0)return false;
 reconnectAttempts++;watch.reset();ready=false;healthySince=0;
 android.util.Log.i("LiveFix","Channel reconnect attempt "+reconnectAttempts);video.stopPlayback();status.setText("Channel disconnected · Reconnecting in "+(delay/1000.0)+" sec…");if(miniMode&&miniLabel!=null)miniLabel.setText("RECONNECTING · "+title.getText());else showControls(true);reconnect=()->{reconnect=null;if(released||suspended||paused||!isAttachedToWindow())return;status.setText("Reconnecting channel…");open(url);};handler.postDelayed(reconnect,delay);return true;}
 static long retryDelay(int attempt){return LiveReconnect.delay(attempt);}
 void open(String address){watch.reset();cancelReconnect();healthySince=0;openCount++;ready=false;url=address;Map<String,String> headers=new HashMap<>();if(!live)headers.put("User-Agent","PiTV/0.4");video.language(getContext().getSharedPreferences("channel-language",0).getString("selected","en"));video.setVideoURI(Uri.parse(address),headers);}
 void decoderOptions(){new TvMenu(getContext()).setTitle("Decoder for this channel").setSingleChoiceItems(new String[]{"Balanced · hardware preferred","Software compatibility · more CPU"},video.softwareActive?1:0,(d,i)->{video.rememberSoftware(i==1);d.dismiss();alternate=false;open(primaryUrl);}).setNegativeButton("Close",null).show();}
 void diagnostics(){TextView text=TvStyle.text(getContext(),"",13);text.setPadding(dp(18),dp(12),dp(18),dp(12));ScrollView scroll=new ScrollView(getContext());scroll.addView(text);AlertDialog dialog=new TvMenu(getContext()).setTitle("Stream diagnostics").setView(scroll).setNegativeButton("Close",null).create();Runnable refresh=new Runnable(){public void run(){if(!dialog.isShowing())return;text.setText(video.diagnostics()+"\n\n"+StreamInfo.connection(getContext(),url)+"\n\nReported formats describe the source. Input or demux rate is measured from the corresponding byte counter, not a connection speed test. IPTV has no broadcast signal strength. Missing fields were not supplied.");handler.postDelayed(this,1000);}};dialog.setOnDismissListener(d->handler.removeCallbacks(refresh));dialog.show();refresh.run();}
 void toggle(){if(!ready)return;paused=video.isPlaying();if(paused)video.pause();else video.start();play.setText(paused?"Play":"Pause");showControls(true);}
 void skip(int amount){if(ready&&!live)video.seekTo(seekPosition(video.getCurrentPosition(),amount,video.getDuration()));showControls(true);}
 void delayHide(){handler.removeCallbacks(hide);if(ready&&!paused)handler.postDelayed(hide,6000);}
 void showControls(boolean show){infoNavigation=false;if(miniMode){overlay.setVisibility(GONE);if(infoBar!=null)infoBar.setVisibility(GONE);return;}if(show&&infoBar!=null)infoBar.setVisibility(GONE);overlay.setVisibility(show?VISIBLE:GONE);if(show){play.requestFocus();delayHide();}else requestFocus();}
 boolean dismissPlaybackOverlay(){
  if(overlay.getVisibility()==VISIBLE&&(live||ready)){
   handler.removeCallbacks(hide);
   showControls(false);
   return true;
  }
  if(infoBar!=null&&infoBar.getVisibility()==VISIBLE){
   handler.removeCallbacks(hideInfo);
   hideInfo.run();
   requestFocus();
   return true;
  }
  return false;
 }
 TextView infoNext;
 void setSchedule(String value){
  schedule.setText(value);
  if(infoProgramme==null)return;
  String[] lines=value.split("\n",2);
  boolean onlyNext=value.startsWith("Next:");
  infoProgramme.setText(onlyNext||value.isEmpty()?"Program information unavailable":lines[0]);
  infoNext.setText(onlyNext?value:lines.length>1?lines[1]:"");
  infoNext.setVisibility(infoNext.length()==0?GONE:VISIBLE);
 }
 LinearLayout infoColumn(int weight){
  if(infoBar.getChildCount()>0){
   View rule=new View(getContext());rule.setBackgroundColor(0x35ffffff);
   infoBar.addView(rule,new LinearLayout.LayoutParams(dp(1),dp(54)));
  }
  LinearLayout col=new LinearLayout(getContext());
  col.setOrientation(LinearLayout.VERTICAL);col.setGravity(Gravity.CENTER_VERTICAL);
  col.setPadding(dp(14),0,dp(14),0);
  infoBar.addView(col,new LinearLayout.LayoutParams(0,-2,weight));
  return col;
 }
 TextView infoLine(LinearLayout col,String text,int size,int color,int lines){
  TextView label=TvStyle.text(getContext(),text,size);
  label.setTextColor(color);label.setIncludeFontPadding(false);
  label.setMaxLines(lines);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
  label.setLineSpacing(0,1.07f);
  col.addView(label,new LinearLayout.LayoutParams(-1,-2));
  return label;
 }
 void createInfo(Activity activity,String name){
  infoBar=new LinearLayout(activity);
  infoBar.setOrientation(LinearLayout.HORIZONTAL);infoBar.setGravity(Gravity.CENTER_VERTICAL);
  infoBar.setBaselineAligned(false);infoBar.setPadding(dp(5),dp(10),dp(5),dp(10));
  infoBar.setMinimumHeight(dp(86));LiveStyle.glass(infoBar);
  LinearLayout shows=infoColumn(37);
  TextView channel=infoLine(shows,name,17,LiveStyle.INK,1);
  channel.setTypeface(LiveStyle.MEDIUM);channel.setPadding(0,0,0,dp(4));
  infoProgramme=infoLine(shows,"Loading program information…",13,LiveStyle.INK,1);
  infoNext=infoLine(shows,"",12,LiveStyle.SUB,1);infoNext.setPadding(0,dp(2),0,0);
  LinearLayout playback=infoColumn(29);
  TextView decoder=infoLine(playback,"PLAYBACK",10,0xffb8d2ef,1);
  decoder.setTypeface(LiveStyle.MEDIUM);decoder.setLetterSpacing(.13f);decoder.setPadding(0,0,0,dp(4));
  infoTechnical=infoLine(playback,"",11,LiveStyle.INK,4);
  LinearLayout stream=infoColumn(34);
  TextView network=infoLine(stream,"STREAM & NETWORK",10,0xffb8d2ef,1);
  network.setTypeface(LiveStyle.MEDIUM);network.setLetterSpacing(.13f);network.setPadding(0,0,0,dp(4));
  infoNetwork=infoLine(stream,"",11,LiveStyle.INK,5);
  FrameLayout.LayoutParams layout=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
  layout.setMargins(dp(12),0,dp(12),dp(10));addView(infoBar,layout);infoBar.setVisibility(GONE);
 }
 void showInfo(){if(!live||miniMode)return;infoNavigation=false;infoBar.setVisibility(VISIBLE);updateInfo();handler.removeCallbacks(hideInfo);handler.postDelayed(hideInfo,8000);}
 void updateInfo(){infoTechnical.setText(video.technical().replace("H264 - MPEG-4 AVC (part 10)","H.264").replace("HEVC - MPEG-H Part2/HEVC (H.265)","H.265").replace(" × ","×").replace(" declared","").replace("Software compatibility","Software"));infoNetwork.setText(video.health().replace("Audio buffers lost","Audio lost").replace("Discontinuities","Gaps")+"\n"+StreamInfo.connection(getContext(),url));}

 void preferEnglish(MediaPlayer mp){try{MediaPlayer.TrackInfo[] tracks=mp.getTrackInfo();for(int i=0;i<tracks.length;i++)if(tracks[i].getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO&&ChannelLanguage.tag(tracks[i].getLanguage(),getContext().getSharedPreferences("channel-language",0).getString("selected","en").equals("all")?"en":getContext().getSharedPreferences("channel-language",0).getString("selected","en"))){mp.selectTrack(i);return;}}catch(Exception ignored){}}
 void tracks(){video.tracks((Activity)getContext());}
 void more(){new TvMenu(getContext()).setTitle("Playback options").setItems(new String[]{"Retry stream","Fit picture","Fill screen","Stream diagnostics","Decoder for this channel","Audio synchronization"},(d,n)->{if(n==0){reconnectAttempts=0;paused=false;alternate=false;resumePosition=ready&&!live?video.getCurrentPosition():0;open(primaryUrl);}else if(n==1||n==2){float scale=n==1?1f:Math.max(getWidth()/(float)Math.max(1,video.getWidth()),getHeight()/(float)Math.max(1,video.getHeight()));video.setScaleX(scale);video.setScaleY(scale);}else if(n==3){diagnostics();}else if(n==4){decoderOptions();}else if(n==5){video.audioSync((Activity)getContext());}}).setNegativeButton("Close",null).show();}
 boolean mediaKey(int key){if(key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){toggle();return true;}if(key==KeyEvent.KEYCODE_MEDIA_PLAY){paused=false;if(ready)video.start();return true;}if(key==KeyEvent.KEYCODE_MEDIA_PAUSE){paused=true;cancelReconnect();if(ready)video.pause();return true;}if(key==KeyEvent.KEYCODE_MEDIA_REWIND){skip(-10000);return true;}if(key==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD){skip(10000);return true;}return false;}
 @Override public boolean dispatchKeyEvent(KeyEvent e){int key=e.getKeyCode();boolean select=key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER;if(e.getAction()==KeyEvent.ACTION_UP&&select&&consumeInfoSelectUp){consumeInfoSelectUp=false;return true;}if(e.getAction()==KeyEvent.ACTION_DOWN){if(mediaKey(key))return true;if(live&&!miniMode&&overlay.getVisibility()!=VISIBLE){if(select){if(e.getRepeatCount()==0){showInfo();infoNavigation=true;}consumeInfoSelectUp=true;return true;}if(key==KeyEvent.KEYCODE_DPAD_DOWN&&infoNavigation&&infoBar.getVisibility()==VISIBLE){if(e.getRepeatCount()==0)showControls(true);return true;}if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){if(e.getRepeatCount()==0){infoNavigation=false;if(key==KeyEvent.KEYCODE_DPAD_UP)host.next();else host.previous();}return true;}}if(overlay.getVisibility()!=VISIBLE){if(select||key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_MENU){showControls(true);return true;}if(!live&&key==KeyEvent.KEYCODE_DPAD_LEFT){skip(-10000);return true;}if(!live&&key==KeyEvent.KEYCODE_DPAD_RIGHT){skip(10000);return true;}}}return super.dispatchKeyEvent(e);}
 boolean keepGuideAudio=false;
 void applyPreviewVolume(){video.setVolume(miniMode&&!keepGuideAudio&&getContext().getSharedPreferences("television",0).getBoolean("previewMuted",true));}
 void setMiniMode(boolean value){miniMode=value;infoNavigation=false;consumeInfoSelectUp=false;applyPreviewVolume();handler.removeCallbacks(hide);handler.removeCallbacks(hideInfo);overlay.setVisibility(GONE);if(infoBar!=null)infoBar.setVisibility(GONE);setDescendantFocusability(value?FOCUS_BLOCK_DESCENDANTS:FOCUS_AFTER_DESCENDANTS);setFocusable(!value);setFocusableInTouchMode(!value);if(miniLabel==null){miniLabel=TvStyle.text(getContext(),"",10);miniLabel.setPadding(dp(5),dp(3),dp(5),dp(3));miniLabel.setBackgroundColor(0xc4101115);miniLabel.setSingleLine(true);miniLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);addView(miniLabel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));}miniLabel.setText("PLAYING · "+title.getText());miniLabel.setVisibility(value?VISIBLE:GONE);if(!value)showInfo();}
 void suspend(){if(suspended)return;suspended=true;handler.removeCallbacks(progress);cancelReconnect();resumePosition=ready&&!live?video.getCurrentPosition():0;video.stopPlayback();ready=false;}
 void resume(){if(suspended&&!released){suspended=false;open(url);handler.removeCallbacks(progress);handler.post(progress);}}
 @Override protected void onDetachedFromWindow(){released=true;cancelReconnect();handler.removeCallbacksAndMessages(null);video.stopPlayback();super.onDetachedFromWindow();}
}
