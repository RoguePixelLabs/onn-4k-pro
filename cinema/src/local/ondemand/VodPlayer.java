package local.ondemand;
import local.playback.NativePlayback;
import android.content.*;import android.os.*;import android.view.*;import android.widget.*;import android.net.Uri;import java.util.*;import org.videolan.libvlc.*;import org.videolan.libvlc.interfaces.IMedia;
/** Finite-video player: checkpoint before release, single surface, bounded repair. */
final class VodPlayer extends FrameLayout {
 HttpsPlaybackBridge bridge; boolean connectionRetried,terminalFailure,restarting; long tracksChangedAt,lastPictureProgress; int lastPresented; int startupTimeoutMs=30000,stallTimeoutMs=20000; Runnable sourceFailure,completed;boolean completionQueued;
 final VideoOutputLayout outputLayout=new VideoOutputLayout(this,()->resize());int missingPictures;boolean pictureRetried;
 org.json.JSONObject libraryTitle;String libraryType="movie";boolean libraryRecorded;final long librarySession=System.currentTimeMillis();
 SourceExperience.Tracker experience=new SourceExperience.Tracker();
 String requiredLanguage="any",externalSubtitle="",assetKey="",languageState="Manual / any language";MediaHeader.Info languageHeader;Runnable languageFailure;boolean languageApplied,languageAlerted,manualTracks,autoSubtitles;int selectedEnglishAudio=-1,selectedEnglishSubtitle=-1;
 final SurfaceView surface;final SurfaceView captions;final Context context;final String url,id,name;final Handler clock=new Handler();LibVLC lib;MediaPlayer engine;Media media;boolean closed,paused,ended,software,attempted,resumePending;long resumeAt,openedAt,lastSeek;int badWindows,width,height,sarNum=1,sarDen=1;String codec="unknown";long healthStamp,cpuStamp;double sampledCpu;final VodHealthPolicy health=new VodHealthPolicy();IMedia.Stats previous;String state="Connecting",repair="Monitoring";int cacheMs=1500;

 int volume,restoreVolume;
 void changeVolume(int direction){
  if(closed)return;
  if(direction==0)volume=volume==0?restoreVolume:0;
  else volume=Math.min(100,Math.max(0,volume+direction*5));
  if(volume>0)restoreVolume=volume;
  if(nativePlayer!=null)nativePlayer.player.setVolume(volume/100f);if(engine!=null)engine.setVolume(volume);
  context.getSharedPreferences("playback",0).edit().putInt("episodeVolume",volume).putInt("episodeRestore",restoreVolume).apply();
 }
 VodPlayer(Context c,String u,String key,String title){super(c);context=c;

  SharedPreferences prefs=c.getSharedPreferences("playback",0);
  volume=Math.max(0,Math.min(100,prefs.getInt("episodeVolume",100)));
  restoreVolume=volume>0?volume:Math.max(1,Math.min(100,prefs.getInt("episodeRestore",100)));
  autoSubtitles=c.getSharedPreferences("playback",0).getBoolean("auto-subtitles",false);url=u;id=key;name=title;surface=new SurfaceView(c);surface.setFocusable(false);addView(surface,new LayoutParams(-1,-1,Gravity.CENTER));captions=new SurfaceView(c);captions.setFocusable(false);captions.setZOrderMediaOverlay(true);captions.getHolder().setFormat(android.graphics.PixelFormat.TRANSLUCENT);addView(captions,new LayoutParams(-1,-1,Gravity.CENTER));resumeAt=c.getSharedPreferences("history",0).getLong("position."+id,0);software=false;post(()->{if(!closed)open();});}
 void configureLanguage(String mode,MediaHeader.Info info,String external,String asset,Runnable onFailure){requiredLanguage=mode;languageHeader=info;externalSubtitle=external;assetKey=asset;languageFailure=onFailure;languageState=mode.equals("subs")?"Original audio + English subtitles required":mode.equals("audio")?"English audio required":"Manual / any language";}
 void configureFonts(){try{java.io.File folder=new java.io.File(context.getFilesDir(),"subtitle-fonts"),cache=new java.io.File(context.getCacheDir(),"subtitle-font-cache");folder.mkdirs();cache.mkdirs();java.io.File font=new java.io.File(folder,"Roboto.ttf");if(!font.exists()){java.io.File[] fonts=new java.io.File("/system/fonts").listFiles((d,n)->n.startsWith("Roboto")&&n.endsWith(".ttf"));if(fonts!=null&&fonts.length>0)java.nio.file.Files.copy(fonts[0].toPath(),font.toPath());}java.io.File config=new java.io.File(context.getFilesDir(),"subtitle-fonts.conf");String xml="<?xml version=\"1.0\"?><fontconfig><dir>"+folder.getAbsolutePath()+"</dir><cachedir>"+cache.getAbsolutePath()+"</cachedir></fontconfig>";java.nio.file.Files.write(config.toPath(),xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));android.system.Os.setenv("FONTCONFIG_FILE",config.getAbsolutePath(),true);}catch(Exception ignored){}}
 int headerTrack(int type,boolean subtitle){if(languageHeader==null)return -1;java.util.List<MediaHeader.Track> tracks=new java.util.ArrayList<>();for(MediaHeader.Track t:languageHeader.tracks)if(t.type==type)tracks.add(t);org.videolan.libvlc.MediaPlayer.TrackDescription[] descriptions=subtitle?engine.getSpuTracks():engine.getAudioTracks();java.util.List<Integer> ids=new java.util.ArrayList<>();if(descriptions!=null)for(org.videolan.libvlc.MediaPlayer.TrackDescription t:descriptions)if(t.id>=0)ids.add(t.id);if(ids.size()!=tracks.size())return -1;for(int i=0;i<tracks.size();i++){MediaHeader.Track t=tracks.get(i);if(MediaHeader.english(t.lang)&&(!subtitle||t.full&&!t.forced))return ids.get(i);}return -1;}
 void selectLanguage(){if(languageApplied||engine==null||terminalFailure||!"Playing".equals(state)||SystemClock.elapsedRealtime()-tracksChangedAt<1500)return;int audio=-1,subtitle=-1;int textOrdinal=0;try{for(int i=0;media!=null&&i<media.getTrackCount();i++){IMedia.Track t=media.getTrack(i);if(t.type==IMedia.Track.Type.Audio&&MediaHeader.english(t.language))audio=t.id;if(t.type==IMedia.Track.Type.Text){boolean forced=t.description!=null&&t.description.toLowerCase(java.util.Locale.ROOT).contains("forced");if(languageHeader!=null){java.util.List<MediaHeader.Track> subs=new java.util.ArrayList<>();for(MediaHeader.Track x:languageHeader.tracks)if(x.type==17)subs.add(x);if(textOrdinal<subs.size())forced|=subs.get(textOrdinal).forced||!subs.get(textOrdinal).full;}if(MediaHeader.english(t.language)&&!forced&&subtitle<0)subtitle=t.id;textOrdinal++;}}}catch(Exception ignored){}
  if(audio<0)audio=headerTrack(2,false);if(subtitle<0)subtitle=headerTrack(17,true);
  android.content.SharedPreferences prefs=context.getSharedPreferences("source-tracks",0);if(!assetKey.isEmpty()&&prefs.getBoolean("manual."+assetKey,false)){requiredLanguage="any";manualTracks=true;boolean a=setAudioTrack(prefs.getInt("audio."+assetKey,engine.getAudioTrack()));int sub=autoSubtitles?prefs.getInt("subs."+assetKey,-1):-1;boolean b=setSubtitleTrack(sub);if(a&&b){languageApplied=true;languageState="Saved manual audio / subtitle choice";return;}}
  if(requiredLanguage.equals("audio")&&audio>=0&&setAudioTrack(audio)){setSubtitleTrack(-1);selectedEnglishAudio=audio;languageState="English audio selected";languageApplied=true;}
  else if(requiredLanguage.equals("subs")&&!autoSubtitles){setSubtitleTrack(-1);languageState="Original audio · English subtitles available, off";languageApplied=true;}
  else if(requiredLanguage.equals("subs")){if(!externalSubtitle.isEmpty()&&engine.getSpuTrack()>=0)subtitle=engine.getSpuTrack();if(subtitle>=0&&setSubtitleTrack(subtitle)){selectedEnglishSubtitle=subtitle;languageState="Original audio + English subtitles selected";languageApplied=true;}}
  else if(requiredLanguage.equals("any")){if(audio>=0&&setAudioTrack(audio))selectedEnglishAudio=audio;if(!autoSubtitles)setSubtitleTrack(-1);languageApplied=true;languageState=manualTracks?"Manual audio / subtitle choice":"Any language · English preferred when available";}
  if(!languageApplied&&!languageAlerted&&SystemClock.elapsedRealtime()-openedAt>5000){languageAlerted=true;manuallyPauseForLanguage();}
 }
 void manuallyPauseForLanguage(){requiredLanguage="any";languageApplied=true;languageAlerted=true;languageState="Playing available audio · English not identified";if(!autoSubtitles)setSubtitleTrack(-1);if(languageFailure!=null)languageFailure.run();}
 void acceptLanguage(){requiredLanguage="any";languageApplied=true;if(engine!=null&&!autoSubtitles)setSubtitleTrack(-1);languageState="Manual language override";paused=false;if(nativePlayer!=null)nativePlayer.player.play();if(engine!=null)engine.play();}
 void rememberTracks(){if(assetKey.isEmpty()||engine==null)return;context.getSharedPreferences("source-tracks",0).edit().putBoolean("manual."+assetKey,true).putInt("audio."+assetKey,engine.getAudioTrack()).putInt("subs."+assetKey,engine.getSpuTrack()).apply();}
 void trackMenu(android.app.Activity activity){if(nativePlayer!=null){nativeTracks(activity);return;}
  if(engine==null||closed)return;
  CinemaMenu menu=new CinemaMenu(activity).overlay().setTitle("Audio & CC");
  for(int group=0;group<2;group++){
   final boolean audio=group==0;
   menu.section(audio?"Audio":"Subtitles");
   org.videolan.libvlc.MediaPlayer.TrackDescription[] tracks=audio?engine.getAudioTracks():engine.getSpuTracks();
   int current=audio?engine.getAudioTrack():engine.getSpuTrack();
   if(!audio)menu.row("Off",current<0,()->chooseTrack(menu,false,-1));
   int count=0;
   if(tracks!=null)for(org.videolan.libvlc.MediaPlayer.TrackDescription track:tracks){
    if(track==null||track.id<0)continue;
    String name=track.name==null?"":track.name.trim();
    if(name.isEmpty())name=(audio?"Audio ":"Subtitle ")+(count+1);
    menu.row(name,current==track.id,()->chooseTrack(menu,audio,track.id));count++;
   }
   if(count==0)menu.setMessage(audio?"No audio tracks available yet":"No subtitle tracks available yet");
  }
  menu.setNegativeButton("Done",null);
  if(activity instanceof MainActivity){
   MainActivity host=(MainActivity)activity;
   host.clock.removeCallbacks(host.hidePlaybackControls);
   menu.setOnDismissListener(d->{if(host.player==this&&host.playbackUi!=null)host.keepControls();});
  }
  menu.show();
 }
 void chooseTrack(CinemaMenu menu,boolean audio,int id){
  if(engine==null||closed){menu.dismiss();return;}
  boolean changed=audio?setAudioTrack(id):setSubtitleTrack(id);
  if(!changed){Toast.makeText(context,"Track unavailable",Toast.LENGTH_SHORT).show();return;}
  manualTracks=true;requiredLanguage="any";languageApplied=true;
  languageState="Manual audio / subtitle choice";rememberTracks();menu.dismiss();
 }
 boolean setSubtitleTrack(int track){return engine!=null&&(engine.getSpuTrack()==track||engine.setSpuTrack(track));}
 boolean setAudioTrack(int track){return engine!=null&&(engine.getAudioTrack()==track||engine.setAudioTrack(track));}
 void connectionProblem(String reason){if(closed||terminalFailure||restarting)return;if(!connectionRetried&&url.startsWith("https://")){connectionRetried=true;cacheMs=3000;restart(software,reason+" · reconnecting once");return;}terminalFailure=true;state="Source failed · "+reason;repair="Automatic retry limit reached · choose another source";setKeepScreenOn(false);SourceExperience.bad(context,assetKey,reason,true);snapshot();dispose();if(sourceFailure!=null)clock.post(sourceFailure);}
 void watchProgress(){if(closed||engine==null||media==null||terminalFailure||restarting)return;long now=SystemClock.elapsedRealtime();if(paused||ended||now-lastSeek<10000){lastPictureProgress=now;return;}IMedia.Stats stats=media.getStats();if(stats==null)return;int shown=stats.displayedPictures;if(shown>lastPresented){lastPresented=shown;lastPictureProgress=now;}boolean starting=shown==0;if(starting&&now-lastPictureProgress>=startupTimeoutMs)connectionProblem("No video received before startup timeout");else if(!starting&&now-lastPictureProgress>=stallTimeoutMs)connectionProblem("Playback stopped advancing");}
 NativePlayback nativePlayer;
 boolean usedVlc;
 int ticks;
 boolean activeEngine(){return engine!=null||nativePlayer!=null;}
 long position(){return nativePlayer!=null?nativePlayer.position():engine!=null?engine.getTime():0;}
 long duration(){return nativePlayer!=null?nativePlayer.length():engine!=null?engine.getLength():0;}
 boolean seekable(){return nativePlayer!=null?nativePlayer.seekable():engine!=null&&engine.isSeekable();}
 void seekTo(long where){if(nativePlayer!=null)nativePlayer.seek(where);else if(engine!=null)engine.setTime(where);}
 int shown(){return nativePlayer!=null?nativePlayer.shown():media==null||media.getStats()==null?0:media.getStats().displayedPictures;}
 void open(){
  if(closed||terminalFailure)return;
  if(usedVlc){openVlc();return;}
  restarting=false;ticks=0;openedAt=SystemClock.elapsedRealtime();lastPresented=0;
  captions.setVisibility(GONE);
  try{
   nativePlayer=new NativePlayback(this,surface,new NativePlayback.Host(){
    public void state(String value){
     state=value;
     setKeepScreenOn(!paused&&!"Ended".equals(value));
     if("Ended".equals(value)){
      ended=true;checkpoint();
      if(!completionQueued&&completed!=null){completionQueued=true;clock.post(completed);}
     }
    }
    public void size(int w,int h,int ratio){width=w;height=h;sarNum=ratio;sarDen=1000;resize();}
    public void picture(){
     if(!libraryRecorded&&libraryTitle!=null){libraryRecorded=true;WatchLibrary.started(context,libraryTitle,libraryType,id);}
     applyNativeLanguage();
    }
    public void progress(){
     lastPresented=nativePlayer.shown();
     if(lastPresented>0&&!languageApplied)applyNativeLanguage();
     if(++ticks%5==0){checkpoint();snapshot();experience.sampleNative(VodPlayer.this);}
    }
    public void fallback(String why){fallbackVlc(why);}
   },"PiOnDemand/0.5",requiredLanguage.equals("subs")?null:"en",autoSubtitles&&!requiredLanguage.equals("audio"),false,stallTimeoutMs);
   nativePlayer.start(url,resumeAt,volume/100f,paused,externalSubtitle);
  }catch(RuntimeException|LinkageError e){fallbackVlc(e.getClass().getSimpleName());}
 }
 void fallbackVlc(String why){
  if(closed||usedVlc)return;
  usedVlc=true;
  if(nativePlayer!=null){
   if(nativePlayer.shown()>0){resumeAt=position();checkpoint();}
   nativePlayer.release();nativePlayer=null;
  }
  captions.setVisibility(VISIBLE);
  repair="Media3 · "+why+" · VLC fallback";
  android.util.Log.w("OnnMedia",repair);
  state="Connecting";openVlc();
 }
 void applyNativeLanguage(){
  if(languageApplied)return;
  SharedPreferences saved=context.getSharedPreferences("source-tracks",0);
  boolean manual=false,english=false,full=false;
  for(boolean audio:new boolean[]{true,false}){
   String key=saved.getString("media3."+audio+"."+assetKey,"");
   NativePlayback.Choice pick=null;
   for(NativePlayback.Choice opt:nativePlayer.choices(audio)){
    if(opt.key.equals(key)&&!assetKey.isEmpty()){pick=opt;manual=true;break;}
    if(pick==null&&MediaHeader.english(opt.language)&&!opt.forced){
     if(audio){english=true;if(!requiredLanguage.equals("subs"))pick=opt;}
     else{full=true;if(autoSubtitles&&!requiredLanguage.equals("audio"))pick=opt;}
    }
   }
   if(pick!=null&&!pick.selected)pick.select.run();
  }
  languageApplied=true;manualTracks=manual;
  selectedEnglishAudio=english&&!requiredLanguage.equals("subs")?0:-1;
  boolean missing=!manual&&((requiredLanguage.equals("audio")&&!english)||(requiredLanguage.equals("subs")&&autoSubtitles&&!full));
  languageState=manual?"Saved track selection":missing?"English track unavailable":"Automatic track selection";
  if(missing&&languageFailure!=null)languageFailure.run();
 }
 void nativeTracks(android.app.Activity activity){
  NativePlayback owner=nativePlayer;
  CinemaMenu menu=new CinemaMenu(activity).overlay().setTitle("Audio & CC");
  for(boolean audio:new boolean[]{true,false}){
   menu.section(audio?"Audio":"Subtitles");
   for(NativePlayback.Choice option:owner.choices(audio)){
    menu.row(option.label,option.selected,()->{
     if(nativePlayer==owner){
      option.select.run();manualTracks=true;languageApplied=true;
      if(!assetKey.isEmpty())context.getSharedPreferences("source-tracks",0).edit()
       .putString("media3."+audio+"."+assetKey,option.key).apply();
     }
     menu.dismiss();
    });
   }
  }
  MainActivity host=(MainActivity)activity;
  host.clock.removeCallbacks(host.hidePlaybackControls);
  menu.setOnDismissListener(d->{if(host.player==this&&host.playbackUi!=null)host.keepControls();});
  menu.setNegativeButton("Done",null).show();
 }
 void openVlc(){if(closed||terminalFailure)return;restarting=false;width=height=0;sarNum=sarDen=1;missingPictures=0;configureFonts();languageApplied=false;languageAlerted=false;previous=null;healthStamp=cpuStamp=0;openedAt=SystemClock.elapsedRealtime();tracksChangedAt=lastPictureProgress=openedAt;lastPresented=0;resumePending=resumeAt>0;lib=new LibVLC(context.getApplicationContext(),new ArrayList<>(Arrays.asList("--no-video-title-show","--vout=android-opaque,android-display","--aout=android_audiotrack","--no-audio-time-stretch","--stats","--quiet")));engine=new MediaPlayer(lib);engine.setAudioDigitalOutputEnabled(false);engine.setVolume(volume);engine.getVLCVout().setVideoView(surface);engine.getVLCVout().setSubtitlesView(captions);engine.getVLCVout().attachViews((out,w,h,vw,vh,sn,sd)->{width=vw>0?vw:w;height=vh>0?vh:h;sarNum=sn>0?sn:1;sarDen=sd>0?sd:1;resize();});MediaPlayer owner=engine;engine.setEventListener(e->{if(closed||engine!=owner)return;switch(e.type){case MediaPlayer.Event.ESAdded:case MediaPlayer.Event.ESDeleted:tracksChangedAt=SystemClock.elapsedRealtime();break;case MediaPlayer.Event.Playing:engine.setVolume(volume);if(terminalFailure)break;setKeepScreenOn(true);state="Playing";if(!libraryRecorded&&libraryTitle!=null){libraryRecorded=true;WatchLibrary.started(context,libraryTitle,libraryType,id);}break;case MediaPlayer.Event.Paused:setKeepScreenOn(false);state="Paused";break;case MediaPlayer.Event.Buffering:state=e.getBuffering()<100?"Buffering":"Playing";break;case MediaPlayer.Event.EndReached:setKeepScreenOn(false);ended=true;state="Ended";checkpoint();if(!completionQueued&&completed!=null){completionQueued=true;clock.post(completed);}break;case MediaPlayer.Event.EncounteredError:clock.post(()->{if(!closed&&engine==owner)connectionProblem("Stream could not be opened");});break;}});String address=url;if(url.startsWith("https://"))try{bridge=new HttpsPlaybackBridge(url);address=bridge.url();}catch(java.io.IOException e){connectionProblem("Could not prepare source connection");return;}media=new Media(lib,Uri.parse(address));media.setHWDecoderEnabled(!software,false);media.addOption(software?":codec=avcodec,all":":codec=mediacodec_jni,all");media.addOption(":network-caching="+cacheMs);media.addOption(":audio-language=en,eng");media.addOption(autoSubtitles?":sub-language=en,eng":":sub-language=none");if(!externalSubtitle.isEmpty())media.addSlave(new IMedia.Slave(IMedia.Slave.Type.Subtitle,4,externalSubtitle));engine.setMedia(media);engine.play();if(paused)engine.pause();clock.postDelayed(tick,1000);}
 final Runnable tick=new Runnable(){int count;public void run(){if(closed||engine==null)return;if(resumePending&&engine.isSeekable()){engine.setTime(resumeAt);resumePending=false;lastSeek=SystemClock.elapsedRealtime();}watchProgress();if(engine==null||restarting||terminalFailure)return;updateVideoSize();selectLanguage();if(++count%5==0){checkpoint();experience.sample(VodPlayer.this);monitor();snapshot();}if(!closed)clock.postDelayed(this,1000);}};
 void updateVideoSize(){if(engine==null)return;try{IMedia.VideoTrack track=engine.getCurrentVideoTrack();if(track==null&&media!=null)for(int i=0;i<media.getTrackCount();i++){IMedia.Track t=media.getTrack(i);if(t instanceof IMedia.VideoTrack){track=(IMedia.VideoTrack)t;break;}}if(track!=null&&track.width>0&&track.height>0){boolean changed=width!=track.width||height!=track.height||sarNum!=track.sarNum||sarDen!=track.sarDen;width=track.width;height=track.height;sarNum=track.sarNum>0?track.sarNum:1;sarDen=track.sarDen>0?track.sarDen:1;codec=track.codec;if(changed)resize();}}catch(Exception ignored){}}
 void monitor(){resize();long now=SystemClock.elapsedRealtime();boolean active=isShown()&&getWindowVisibility()==VISIBLE&&!paused&&!ended&&"Playing".equals(state)&&now-openedAt>=15000&&now-lastSeek>=15000;if(!active){missingPictures=0;previous=null;health.evaluate(software,false,0,0,0,0,false,false);return;}IMedia.Stats s=media.getStats();if(s==null)return;long cpu=android.os.Process.getElapsedCpuTime();if(previous==null){previous=s;healthStamp=now;cpuStamp=cpu;return;}int shown=Math.max(0,s.displayedPictures-previous.displayedPictures),lost=Math.max(0,s.lostPictures-previous.lostPictures);double seconds=(now-healthStamp)/1000d;sampledCpu=(cpu-cpuStamp)/(double)Math.max(1,now-healthStamp);boolean corrupt=s.demuxCorrupted>previous.demuxCorrupted;
 if(shown==0&&engine.getVideoTracksCount()>0&&s.playedAbuffers>previous.playedAbuffers&&!corrupt)missingPictures++;else missingPictures=0;
 if(missingPictures>=3&&!pictureRetried){pictureRetried=true;connectionProblem("No pictures presented while audio progresses");return;}
 if(missingPictures>=3)repair="Pictures still missing · automatic reconnect limit reached";
 previous=s;healthStamp=now;cpuStamp=cpu;boolean oversized=width>1920||height>1088;VodHealthPolicy.Action action=health.evaluate(software,true,shown,lost,seconds,sampledCpu,oversized,corrupt);if(action==VodHealthPolicy.Action.SOFTWARE){restart(true,"Testing software decoding · position preserved");}else if(action==VodHealthPolicy.Action.ROLLBACK){restart(false,"Software could not keep up · restored hardware. Choose another source if needed.");}else if(action==VodHealthPolicy.Action.KEEP){repair="Software trial passed · this playback only";}else if(oversized&&lost>shown){repair="High resolution · keeping hardware decoding; try a lower bitrate";}}
 void restart(boolean useSoftware,String message){if(closed||engine==null||restarting)return;restarting=true;long position=engine.getTime();if(position>0)resumeAt=position;checkpoint();software=useSoftware;repair=message;Toast.makeText(context,message,Toast.LENGTH_LONG).show();dispose();clock.postDelayed(()->{if(!closed)open();},1000);}
 void resize(){if(!activeEngine()||getWidth()<=0||getHeight()<=0)return;if(engine!=null)engine.getVLCVout().setWindowSize(getWidth(),getHeight());int[] fit=VideoOutputLayout.fit(getWidth(),getHeight(),width,height,sarNum,sarDen);VideoOutputLayout.size(surface,fit[0],fit[1]);VideoOutputLayout.size(captions,fit[0],fit[1]);}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();outputLayout.start();}
 @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);post(this::resize);}
 void replay(){if(closed||!ended||restarting)return;restarting=true;ended=false;paused=false;completionQueued=false;resumeAt=0;resumePending=false;connectionRetried=false;state="Connecting";repair="Restarting episode";dispose();clock.postDelayed(()->{if(!closed)open();},250);}
 void toggle(){if(nativePlayer!=null){paused=!paused;nativePlayer.player.setPlayWhenReady(!paused);return;}if(engine==null)return;paused=!paused;if(paused)engine.pause();else engine.play();previous=null;}
 void seek(int delta){if(nativePlayer!=null){if(seekable()){seekTo(Math.max(0,Math.min(duration()-1000,position()+delta)));lastSeek=SystemClock.elapsedRealtime();}return;}if(engine==null||!engine.isSeekable())return;engine.setTime(Math.max(0,Math.min(engine.getLength()-1000,engine.getTime()+delta)));lastSeek=SystemClock.elapsedRealtime();previous=null;}
 void checkpoint(){if(!activeEngine()||(nativePlayer!=null&&shown()==0&&!ended))return;long pos=Math.max(0,position()),length=duration();if(pos==0&&!ended&&(resumePending||terminalFailure||lastPresented==0))return;if(libraryTitle!=null)WatchLibrary.progress(context,id,pos,length,ended,librarySession);if(ended||(length>0&&length-pos<15000))pos=0;context.getSharedPreferences("history",0).edit().putLong("duration."+id,Math.max(0,length)).putLong("position."+id,pos).putString("name."+id,name).putLong("updated."+id,System.currentTimeMillis()).apply();}
 String diagnostics(){if(nativePlayer!=null)return nativePlayer.details()+"\n"+state+" · "+languageState;IMedia.Stats s=media==null?null:media.getStats();return "LibVLC 3.7.7 · "+state+"\n"+(software?"Software compatibility":"Android decoder preferred")+" · "+codec+" · "+width+" × "+height+"\n"+(engine==null?"Released":"Position "+engine.getTime()/1000+" sec / "+engine.getLength()/1000+" sec")+"\n"+(s==null?"Statistics unavailable":"Shown "+s.displayedPictures+" · lost "+s.lostPictures+"\nAudio buffers played "+s.playedAbuffers+" · lost "+s.lostAbuffers)+"\n"+languageState+"\nAudio track "+(engine==null?-1:engine.getAudioTrack())+" · subtitle track "+(engine==null?-1:engine.getSpuTrack())+"\nCPU cores used: "+String.format(java.util.Locale.ROOT,"%.2f",sampledCpu)+"\n"+outputLayout.describe()+"\nSurface "+surface.getWidth()+" × "+surface.getHeight()+"\n"+repair+"\nHTTPS: "+(url.startsWith("https://")?"Android range relay":"Local / direct")+" · reconnect used: "+connectionRetried+"\nCache "+cacheMs+" ms · Android native video output\n"+"PCM output";}
 void snapshot(){if(!activeEngine())return;try{org.json.JSONObject data=new org.json.JSONObject().put("at",System.currentTimeMillis()).put("id",id).put("asset",assetKey).put("state",state).put("diagnostics",diagnostics());IMedia.Stats stats=media==null?null:media.getStats();if(stats!=null)data.put("read_bytes",Integer.toUnsignedLong(stats.readBytes)).put("demux_bytes",Integer.toUnsignedLong(stats.demuxReadBytes)).put("decoded_video",stats.decodedVideo).put("shown",stats.displayedPictures).put("lost",stats.lostPictures);if(nativePlayer!=null)data.put("shown",shown()).put("lost",nativePlayer.dropped());IMedia.VideoTrack video=engine==null?null:engine.getCurrentVideoTrack();if(video!=null)data.put("profile",video.profile).put("level",video.level).put("fps_num",video.frameRateNum).put("fps_den",video.frameRateDen);android.util.AtomicFile file=new android.util.AtomicFile(new java.io.File(context.getFilesDir(),"playback-status.json"));java.io.FileOutputStream out=file.startWrite();try{out.write(data.toString().getBytes("UTF-8"));file.finishWrite(out);}catch(Exception e){file.failWrite(out);}}catch(Exception ignored){}}
 void dispose(){if(nativePlayer!=null){nativePlayer.release();nativePlayer=null;}setKeepScreenOn(false);clock.removeCallbacksAndMessages(null);if(bridge!=null){bridge.close();bridge=null;}if(engine!=null){engine.setEventListener(null);engine.stop();if(engine.getVLCVout().areViewsAttached())engine.getVLCVout().detachViews();engine.release();engine=null;}if(media!=null){media.release();media=null;}if(lib!=null){lib.release();lib=null;}}
 void close(){if(closed)return;snapshot();checkpoint();closed=true;dispose();}
 @Override protected void onDetachedFromWindow(){outputLayout.stop();close();super.onDetachedFromWindow();}
}



