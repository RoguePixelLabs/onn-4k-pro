package local.pitv;
import local.playback.NativePlayback;
import android.app.*;import android.content.*;import android.graphics.PixelFormat;import android.media.MediaPlayer;import android.net.Uri;import android.os.*;import android.view.*;import android.widget.*;import java.util.*;
import org.videolan.libvlc.LibVLC;import org.videolan.libvlc.Media;import org.videolan.libvlc.interfaces.IMedia;
/** App-owned engine. A single output surface survives guide/full-screen resizing. */
final class VlcVideoView extends FrameLayout {
 final SurfaceView surface,subtitles;LibVLC lib;org.videolan.libvlc.MediaPlayer engine;IMedia source;final Handler clock=new Handler();
 Runnable onAdjustment,onRenderedPicture;boolean commercialMode;MediaPlayer.OnPreparedListener prepared;MediaPlayer.OnErrorListener error;MediaPlayer.OnCompletionListener completion;MediaPlayer.OnInfoListener info;
 final Runnable renderedPictureTick=new Runnable(){public void run(){if(engine==null||!commercialMode)return;IMedia.Stats stats=sample();if(stats!=null&&stats.displayedPictures>0){if(onRenderedPicture!=null)onRenderedPicture.run();}else clock.postDelayed(this,500);}};
 boolean softwareActive=false,muted=false,notified=false,started=false;String channelKey="";float buffering=0;String playbackState="Idle";long openedAt,firstFrameAt,lastBytes=-1,lastSample;double receiveMbps;String rateKind="Input";boolean rateKnown=false;int bufferEvents=0;boolean inBuffer=false;int nativeWidth,nativeHeight,sarNum=1,sarDen=1;final VideoOutputLayout outputLayout=new VideoOutputLayout(this,()->resize());String requestedLanguage="en";
 int audioDelayMs=0;TsAudioRepair audioRepair;boolean stereoActive=false,trialStereo=false;boolean autoLive=false,manuallyPaused=false,trialForceSoftware=false,trialForceHardware=false;int cacheMs=1500,trialCache=0,previousCache=1500;Uri currentAddress;PlaybackHealthPolicy policy=new PlaybackHealthPolicy();IMedia.Stats healthPrevious;long healthStamp,cpuStamp;int previousBuffers;
 final Runnable healthTick=new Runnable(){public void run(){if(engine==null)return;org.videolan.libvlc.MediaPlayer owner=engine;try{monitorPlayback();}catch(Exception ignored){progress.reset();}if(engine==owner)clock.postDelayed(this,5000);}};
 VlcVideoView(Context c){super(c);surface=new SurfaceView(c);surface.setFocusable(false);addView(surface,new LayoutParams(-1,-1,Gravity.CENTER));subtitles=new SurfaceView(c);subtitles.setFocusable(false);subtitles.getHolder().setFormat(PixelFormat.TRANSLUCENT);subtitles.setZOrderMediaOverlay(true);addView(subtitles,new LayoutParams(-1,-1,Gravity.CENTER));setFocusable(false);setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);}
 void setOnPreparedListener(MediaPlayer.OnPreparedListener l){prepared=l;}void setOnErrorListener(MediaPlayer.OnErrorListener l){error=l;}void setOnCompletionListener(MediaPlayer.OnCompletionListener l){completion=l;}void setOnInfoListener(MediaPlayer.OnInfoListener l){info=l;}
 void setVideoURI(Uri uri){setVideoURI(uri,Collections.emptyMap());}
 void setVideoURI(Uri uri,Map<String,String> headers){policy=new PlaybackHealthPolicy();trialForceSoftware=false;trialForceHardware=false;trialCache=0;bufferAddedRepair=false;trialStereo=false;currentAddress=uri;String key=decoderKey(uri.toString());long last=getContext().getSharedPreferences("vlc-auto-health",0).getLong("attempt."+key,0);if(System.currentTimeMillis()-last<30*60*1000L){policy.retryCooldown=true;policy.status="Watching playback · reconnect cooldown";}policy.videoCooldown=System.currentTimeMillis()-getContext().getSharedPreferences("vlc-auto-health",0).getLong("videoAttempt."+key,0)<30*60*1000L;policy.bufferCooldown=System.currentTimeMillis()-getContext().getSharedPreferences("vlc-auto-health",0).getLong("bufferAttempt."+key,0)<30*60*1000L;long audioLast=getContext().getSharedPreferences("vlc-auto-health",0).getLong("audioAttempt2."+key,0);policy.audioAttempted=System.currentTimeMillis()-audioLast<30*60*1000L;openPreferred(uri,headers);}
 final LiveFixWindow progress=new LiveFixWindow();
 boolean fallbackTune,remembered,learnedStereo,learnedSoftware,manualCompatibility;
 int learnedCache;
 String fixKey;
 SharedPreferences fixes(){return getContext().getSharedPreferences("live-verified-v1",0);}
 void readFix(Uri uri){
  fallbackTune=remembered=learnedStereo=learnedSoftware=false;
  learnedCache=0;fixKey=null;progress.reset();
  if(!autoLive||commercialMode||"unknown".equals(channelKey))return;
  // Preserve channel identifiers carried in query parameters. Never store the URL.
  fixKey=uri.getQuery()==null?channelKey:decoderKey("https://channel.invalid/"+Uri.encode(uri.toString()));
  SharedPreferences p=fixes();
  if(!LiveFixWindow.valid(p.getLong(fixKey,0),System.currentTimeMillis())){
   if(p.contains(fixKey))forgetFix();return;
  }
  remembered=true;
  if(p.getBoolean("native."+fixKey,false)){
   if(!p.getBoolean("backup."+fixKey,false)){
    // An older Media3 fix establishes that the channel needs timing correction.
    learnedStereo=true;remembered=false;fallbackTune=true;
   }
   return;
  }
  learnedStereo=p.getBoolean("audio."+fixKey,false);
  learnedSoftware=p.getBoolean("software."+fixKey,false);
  learnedCache=p.getInt("cache."+fixKey,0);
  policy.status="Using verified Live TV settings";
  android.util.Log.i("LiveFix","Using verified VLC settings · audio repair="+learnedStereo);
 }
 void forgetFix(){
  if(fixKey==null||(!remembered&&!fixes().contains(fixKey)))return;
  fixes().edit().remove(fixKey).remove("backup."+fixKey).remove("native."+fixKey).remove("audio."+fixKey).remove("software."+fixKey).remove("cache."+fixKey).apply();
  remembered=false;
  android.util.Log.i("LiveFix","Removed outdated or failing settings");
 }
 void verifyFix(long elapsed,boolean video,boolean audio,int shown,int lost,int played,int dropped,int stalls,int corrupt,double cores){
  boolean stable=video&&audio&&!inBuffer&&stalls==0&&corrupt==0&&cores<2.5;
  android.util.Log.i("LiveFix","VLC frames="+shown+" played="+played+" lostAudio="+dropped+" corrected="+(audioRepair==null?0:audioRepair.adjusted));
  if(fixKey==null||muted||manualCompatibility||(!fallbackTune&&!remembered))return;
  LiveFixWindow.Result result=progress.sample(elapsed,true,stable,shown,lost,played,dropped);
  if(result==LiveFixWindow.Result.FORGET){forgetFix();return;}
  if(result!=LiveFixWindow.Result.SAVE||!policy.trial.isEmpty()||remembered||!fallbackTune)return;
  if(stereoActive&&audioRepair==null)return;
  fixes().edit().putLong(fixKey,System.currentTimeMillis()).putBoolean("backup."+fixKey,false).putBoolean("native."+fixKey,false).putBoolean("audio."+fixKey,stereoActive)
   .putBoolean("software."+fixKey,softwareActive).putInt("cache."+fixKey,cacheMs).apply();
  remembered=true;policy.status="Verified Live TV settings saved";
  android.util.Log.i("LiveFix","Saved verified VLC settings · audio repair="+stereoActive);
 }
 NativePlayback nativePlayer;
 long fallbackPosition;
 Map<String,String> lastHeaders=Collections.emptyMap();
 void openPreferred(Uri uri,Map<String,String> headers){
  stopPlayback();
  lastHeaders=headers;channelKey=decoderKey(uri.toString());fallbackPosition=0;
  manuallyPaused=false;
  SharedPreferences p=getContext().getSharedPreferences("vlc-auto-health",0);
  SharedPreferences settings=getContext().getSharedPreferences("vlc-playback",0);
  audioDelayMs=commercialMode?0:p.getInt("audioDelay."+channelKey,0);
  boolean compatibility=!commercialMode&&(audioDelayMs!=0||p.getBoolean("stereo."+channelKey,false)
    ||settings.getBoolean("testStereo",false)||settings.getBoolean("testSoftware",false)
    ||getContext().getSharedPreferences("vlc-channel-decoders",0).getBoolean(channelKey,false));
  manualCompatibility=!autoLive&&compatibility;
  readFix(uri);
  returnedNative=repairTried=repairedNative=false;quietWindows=0;
  if(autoLive){
   if(remembered&&fixes().getBoolean("backup."+fixKey,false)){
    learnedStereo=fixes().getBoolean("native."+fixKey,false);
    forgetFix();fallbackTune=true;
   }
   openMedia(uri,headers);return;
  }
  if(compatibility||remembered){openMedia(uri,headers);return;}
  startNative(uri,false);
 }
 boolean repairedNative,repairTried,returnedNative;
 int badPicture,emptyPicture;boolean bufferAddedRepair;
 void backup(boolean repair,String why){
  if(!autoLive||returnedNative||engine==null)return;
  returnedNative=true;forgetFix();
  android.util.Log.w("LiveFix","VLC reconnect requested: "+why);
  if(error!=null)error.onError(null,MediaPlayer.MEDIA_ERROR_UNKNOWN,0);
 }
 int lastFrame,lastLost,lastSound,lastRebuffer,quietWindows;
 long checkedAt;
 void tryNative(String why){
  if(nativePlayer==null)return;
  if(autoLive&&!manualCompatibility&&!repairTried&&("Picture stalled".equals(why)||"Bad timestamps".equals(why))){
   if(onAdjustment!=null)onAdjustment.run();
   startNative(currentAddress,true);return;
  }
  if(repairedNative&&!muted)forgetFix();
  if(returnedNative){
   android.util.Log.w("LiveFix","No working fallback after retry");
   if(error!=null)error.onError(null,MediaPlayer.MEDIA_ERROR_UNKNOWN,0);
   return;
  }
  useVlc(why);
 }
 void nativeProgress(){
  if(!autoLive||nativePlayer==null||fixKey==null)return;
  long now=SystemClock.elapsedRealtime(),elapsed=now-checkedAt;
  if(elapsed<5000)return;
  androidx.media3.exoplayer.DecoderCounters counters=nativePlayer.player.getAudioDecoderCounters();
  if(counters!=null)counters.ensureUpdated();
  int frames=nativePlayer.shown(),lost=nativePlayer.dropped(),sound=counters==null?0:counters.renderedOutputBufferCount;
  int df=frames-lastFrame,dl=lost-lastLost,da=sound-lastSound;
  boolean stable=bufferEvents==lastRebuffer&&nativePlayer.player.isPlaying();
  checkedAt=now;lastFrame=frames;lastLost=lost;lastSound=sound;lastRebuffer=bufferEvents;
  if(manuallyPaused||muted||!isShown()){progress.reset();return;}
  android.util.Log.i("LiveFix","Media3 frames="+df+" dropped="+dl+" audio="+da+" corrected="+(audioRepair==null?0:audioRepair.adjusted));
  if(!repairedNative&&stable&&dl>100&&dl>df*2&&da>0&&!repairTried){
   nativePlayer.fail("Bad timestamps");return;
  }
  LiveFixWindow.Result result=progress.sample(elapsed,true,stable,df,dl,da,0);
  if(result==LiveFixWindow.Result.SAVE&&!remembered){
   fixes().edit().putLong(fixKey,System.currentTimeMillis()).putBoolean("native."+fixKey,repairedNative).putBoolean("backup."+fixKey,true).apply();
   remembered=true;android.util.Log.i("LiveFix","Saved verified Media3 backup");
  }
  if(result==LiveFixWindow.Result.FORGET){
   forgetFix();
   if(!repairedNative&&!repairTried)nativePlayer.fail("Bad timestamps");
  }
 }
 void startNative(Uri uri,boolean repair){
  if(autoLive){openMedia(uri,lastHeaders);return;}
  stopPlayback();progress.reset();
  repairedNative=repair;repairTried|=repair;
  lastFrame=lastLost=lastSound=lastRebuffer=0;checkedAt=SystemClock.elapsedRealtime();
  if(repair){
   android.util.Log.i("LiveFix","Trying Media3 with stream timing repair");
   audioDelayMs=fixKey==null?0:fixes().getInt("sync."+fixKey,0);
   android.util.Log.i("LiveFix","Media3 audio delay ms="+audioDelayMs);
   try{audioRepair=new TsAudioRepair(uri.toString(),audioDelayMs);}
   catch(java.io.IOException e){forgetFix();useVlc("Timing repair unavailable");return;}
  }

  notified=false;started=true;softwareActive=false;nativeWidth=nativeHeight=0;
  firstFrameAt=0;openedAt=SystemClock.elapsedRealtime();playbackState="Connecting";bufferEvents=0;
  subtitles.setVisibility(GONE);
  try{
   nativePlayer=new NativePlayback(this,surface,new NativePlayback.Host(){
    public void state(String value){
     playbackState=value;
     boolean waiting=value.equals("Buffering");
     if(waiting)bufferEvents++;
     buffering=waiting?0:100;
     setKeepScreenOn(!commercialMode&&value.equals("Playing"));
     if(value.equals("Ended")){if(completion!=null)completion.onCompletion(null);return;}
     if(info!=null)info.onInfo(null,waiting?MediaPlayer.MEDIA_INFO_BUFFERING_START:MediaPlayer.MEDIA_INFO_BUFFERING_END,0);
     if(!notified&&value.equals("Playing")){
      notified=true;if(prepared!=null)prepared.onPrepared(null);
     }
    }
    public void size(int w,int h,int ratio){nativeWidth=w;nativeHeight=h;sarNum=ratio;sarDen=1000;resize();}
    public void picture(){firstFrameAt=SystemClock.elapsedRealtime();if(onRenderedPicture!=null)onRenderedPicture.run();}
    public void progress(){nativeProgress();}
    public void fallback(String why){tryNative(why);}
   },"PiTV/0.4",requestedLanguage,false,commercialMode,commercialMode?10000:16000);
   nativePlayer.watchLiveTiming=autoLive&&!repair&&!repairTried;
   nativePlayer.start(repair?audioRepair.url():uri.toString(),0,muted?0f:1f,false,"");
  }catch(RuntimeException|LinkageError ex){useVlc(ex.getClass().getSimpleName());}
 }
 void useVlc(String why){
  android.util.Log.w("OnnMedia","OnTV VLC · "+why);
  fallbackTune=autoLive&&!commercialMode&&!manualCompatibility;if(nativePlayer!=null&&!autoLive)fallbackPosition=nativePlayer.position();
  if(onAdjustment!=null)onAdjustment.run();
  openMedia(currentAddress,lastHeaders);
 }
 void nativeTracks(Activity activity){
  ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
  for(boolean audio:new boolean[]{true,false})for(NativePlayback.Choice choice:nativePlayer.choices(audio)){
   labels.add((audio?"Audio · ":"Subtitles · ")+choice.label+(choice.selected?" ✓":""));actions.add(choice.select);
  }
  new TvMenu(activity).setTitle("Audio and subtitles").setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run()).setNegativeButton("Close",null).show();
 }

 void openMedia(Uri uri,Map<String,String> headers){stopPlayback();emptyPicture=badPicture=quietWindows=0;progress.reset();subtitles.setVisibility(VISIBLE);healthPrevious=null;healthStamp=0;cpuStamp=0;nativeWidth=nativeHeight=0;sarNum=sarDen=1;openedAt=SystemClock.elapsedRealtime();firstFrameAt=0;lastBytes=-1;lastSample=0;receiveMbps=0;rateKnown=false;rateKind="Input";bufferEvents=0;buffering=0;notified=false;inBuffer=false;playbackState="Connecting";
 ArrayList<String> options=new ArrayList<>(Arrays.asList("--no-video-title-show","--aout=android_audiotrack","--no-audio-time-stretch","--stats"));
 stereoActive=!commercialMode&&(trialStereo||learnedStereo||getContext().getSharedPreferences("vlc-auto-health",0).getBoolean("stereo."+decoderKey(uri.toString()),false)||getContext().getSharedPreferences("vlc-playback",0).getBoolean("testStereo",false));if(stereoActive){options.add("--stereo-mode=1");}
 // Home trailers start at the best rendition up to 1080p; IPTV keeps its existing adaptive policy.
 if(commercialMode){options.add("--adaptive-logic=highest");options.add("--adaptive-maxwidth=1920");options.add("--adaptive-maxheight=1080");}
 options.add("--vout=android-opaque,android-display");
 configureFonts();lib=new LibVLC(getContext().getApplicationContext(),options);if(!autoLive)lib.setUserAgent("PiTV/0.4","PiTV/0.4");engine=new org.videolan.libvlc.MediaPlayer(lib);engine.setAudioDigitalOutputEnabled(false);engine.setVolume(muted?0:100);
 engine.getVLCVout().setVideoView(surface);engine.getVLCVout().setSubtitlesView(subtitles);engine.getVLCVout().attachViews((v,w,h,vw,vh,sn,sd)->{nativeWidth=vw>0?vw:w;nativeHeight=vh>0?vh:h;sarNum=sn>0?sn:1;sarDen=sd>0?sd:1;resize();});
 final org.videolan.libvlc.MediaPlayer current=engine;
 engine.setEventListener(e->{if(engine!=current)return;switch(e.type){case org.videolan.libvlc.MediaPlayer.Event.Opening:playbackState="Connecting";break;
 case org.videolan.libvlc.MediaPlayer.Event.Buffering:buffering=e.getBuffering();if(buffering<100){if(!inBuffer){bufferEvents++;inBuffer=true;}playbackState="Buffering";}else{inBuffer=false;playbackState="Playing";}if(info!=null)info.onInfo(null,buffering<100?MediaPlayer.MEDIA_INFO_BUFFERING_START:MediaPlayer.MEDIA_INFO_BUFFERING_END,0);break;
 case org.videolan.libvlc.MediaPlayer.Event.Playing:setKeepScreenOn(!commercialMode);playbackState="Playing";current.setAudioDelay(audioDelayMs*1000L);if(autoLive)android.util.Log.i("LiveFix","VLC delay ms="+current.getAudioDelay()/1000L+" repair="+stereoActive);if(!notified){notified=true;if(prepared!=null)prepared.onPrepared(null);if(engine==current&&fallbackPosition>0&&current.isSeekable()){current.setTime(fallbackPosition);fallbackPosition=0;}if(commercialMode)clock.post(renderedPictureTick);}break;
 case org.videolan.libvlc.MediaPlayer.Event.Vout:if(e.getVoutCount()>0&&firstFrameAt==0)firstFrameAt=SystemClock.elapsedRealtime();break;
 case org.videolan.libvlc.MediaPlayer.Event.Paused:setKeepScreenOn(false);playbackState="Paused";break;
 case org.videolan.libvlc.MediaPlayer.Event.EndReached:if(autoLive&&!returnedNative&&!notified){clock.post(()->{if(engine==current)backup(stereoActive,"No playback");});break;}setKeepScreenOn(false);playbackState="Ended";if(completion!=null)completion.onCompletion(null);break;
 case org.videolan.libvlc.MediaPlayer.Event.EncounteredError:if(autoLive&&notified&&firstFrameAt>0){if(error!=null)clock.post(()->{if(engine==current)error.onError(null,MediaPlayer.MEDIA_ERROR_UNKNOWN,0);});break;}if(autoLive&&!returnedNative){clock.post(()->{if(engine==current)backup(stereoActive,"VLC error");});break;}setKeepScreenOn(false);playbackState="Playback error";if(error!=null)error.onError(null,MediaPlayer.MEDIA_ERROR_UNKNOWN,0);break;}});
 Uri playbackUri=uri;if(stereoActive)try{audioRepair=new TsAudioRepair(uri.toString());playbackUri=Uri.parse(audioRepair.url());}catch(Exception ignored){}Media media=new Media(lib,playbackUri);channelKey=decoderKey(uri.toString());audioDelayMs=commercialMode?0:getContext().getSharedPreferences("vlc-auto-health",0).getInt("audioDelay."+channelKey,0);boolean software=!commercialMode&&(getContext().getSharedPreferences("vlc-playback",0).getBoolean("testSoftware",false)||getContext().getSharedPreferences("vlc-channel-decoders",0).getBoolean(channelKey,false));software=trialForceSoftware||(!trialForceHardware&&(learnedSoftware||software));softwareActive=software;cacheMs=trialCache>0?trialCache:learnedCache>0?learnedCache:getContext().getSharedPreferences("vlc-auto-health",0).getInt("cache."+channelKey,1500);cacheMs=Math.max(1500,Math.min(autoLive?4500:3000,cacheMs));media.setHWDecoderEnabled(!software,false);media.addOption(software?":codec=avcodec,all":":codec=mediacodec_jni,all");media.addOption(":network-caching="+cacheMs);if(autoLive){android.util.Log.i("LiveFix","Live cache ms="+cacheMs);media.addOption(":live-caching="+cacheMs);media.addOption(":audio-language="+("en".equals(requestedLanguage)?"en,eng":requestedLanguage));media.addOption(":sub-language=none");}else{media.addOption(":live-caching="+cacheMs);media.addOption(":audio-language="+requestedLanguage);media.addOption(":http-user-agent=PiTV/0.4");}engine.setMedia(media);source=media;started=true;engine.play();if(autoLive){clock.postDelayed(healthTick,5000);clock.postDelayed(()->{if(engine==current&&source!=null){IMedia.Stats stats=source.getStats();android.util.Log.i("OnTvPlayback","Video output "+nativeWidth+"x"+nativeHeight+" frames="+(stats==null?-1:stats.displayedPictures)+" audio="+(stats==null?-1:stats.playedAbuffers));}},7000);}}
 void monitorPlayback(){if(!autoLive||manuallyPaused||engine==null||playbackState.equals("Stopped")){progress.reset();healthPrevious=null;return;}if(getContext() instanceof IptvActivity&&((IptvActivity)getContext()).demo)return;resize();if(!isShown()||getWindowVisibility()!=VISIBLE){progress.reset();healthPrevious=null;return;}long now=SystemClock.elapsedRealtime();if(now-openedAt<10000)return;boolean network=currentAddress!=null&&("http".equals(currentAddress.getScheme())||"https".equals(currentAddress.getScheme()));if(!network)return;if(!notified){if(now-openedAt>20000&&!returnedNative){backup(stereoActive,"Startup timeout");return;}if(now-openedAt>30000&&!policy.attempted&&!policy.retryCooldown){policy.retryCooldown=true;policy.status="Retrying startup once";applyHealthAction(PlaybackHealthPolicy.Action.RETRY);}return;}IMedia.Stats stats=sample();if(stats==null)return;long cpu=android.os.Process.getElapsedCpuTime();if(healthPrevious==null){healthPrevious=stats;healthStamp=now;cpuStamp=cpu;previousBuffers=bufferEvents;return;}double cores=(cpu-cpuStamp)/(double)Math.max(1,now-healthStamp);int lostAudio=Math.max(0,stats.lostAbuffers-healthPrevious.lostAbuffers);int shown=Math.max(0,stats.displayedPictures-healthPrevious.displayedPictures),lost=Math.max(0,stats.lostPictures-healthPrevious.lostPictures),audio=Math.max(0,stats.playedAbuffers-healthPrevious.playedAbuffers),rebuffers=Math.max(0,bufferEvents-previousBuffers),corrupt=Math.max(0,stats.demuxCorrupted-healthPrevious.demuxCorrupted);boolean video=engine.getVideoTracksCount()>0,sound=engine.getAudioTracksCount()>0&&engine.getAudioTrack()>=0;long interval=now-healthStamp;healthPrevious=stats;healthStamp=now;cpuStamp=cpu;previousBuffers=bufferEvents;policy.audioFallbackActive=stereoActive;PlaybackHealthPolicy.Action action=policy.evaluate(softwareActive,network,video,sound,shown,lost,audio,lostAudio,rebuffers,corrupt,cores,inBuffer);verifyFix(interval,video,sound,shown,lost,audio,lostAudio,rebuffers,corrupt,cores);
  if(!returnedNative){
   boolean noSound=!muted&&shown>=30&&(audio==0||lostAudio>audio);
   quietWindows=noSound?quietWindows+1:0;
   badPicture=shown==0||lost>shown?badPicture+1:0;
   emptyPicture=shown==0?emptyPicture+1:0;
   if(action==PlaybackHealthPolicy.Action.NONE&&policy.expand(network,video,muted,cacheMs,emptyPicture,policy.bufferingWindows)){
    action=PlaybackHealthPolicy.Action.BUFFER;
   }
   if(action==PlaybackHealthPolicy.Action.BUFFER){applyHealthAction(action);return;}
   if(quietWindows>=3&&!stereoActive&&!policy.audioAttempted){
    policy.audioAttempted=true;policy.trial="audio";policy.trialWindows=policy.healthyWindows=policy.hotWindows=0;
    applyHealthAction(PlaybackHealthPolicy.Action.AUDIO);return;
   }
   if(quietWindows>=3||badPicture>=3){backup(stereoActive,"Audio or video stopped");return;}
  }
  applyHealthAction(action);}
 void applyHealthAction(PlaybackHealthPolicy.Action action){if(action==PlaybackHealthPolicy.Action.NONE)return;getContext().getSharedPreferences("vlc-auto-health",0).edit().putString("lastRecovery",policy.status+" · "+action+" · "+outputLayout.describe()+" · "+health()).putLong("lastRecoveryAt",System.currentTimeMillis()).apply();
 if(action==PlaybackHealthPolicy.Action.SAVE_AUDIO){return;}
 if(action==PlaybackHealthPolicy.Action.SAVE_SOFTWARE){return;}
 if(action==PlaybackHealthPolicy.Action.SAVE_BUFFER){bufferAddedRepair=false;return;}
 if(autoLive&&!muted&&!manualCompatibility){forgetFix();fallbackTune=true;}
 if(action==PlaybackHealthPolicy.Action.SOFTWARE||action==PlaybackHealthPolicy.Action.BUFFER||action==PlaybackHealthPolicy.Action.RETRY)getContext().getSharedPreferences("vlc-auto-health",0).edit().putLong((action==PlaybackHealthPolicy.Action.SOFTWARE?"videoAttempt.":action==PlaybackHealthPolicy.Action.BUFFER?"bufferAttempt.":"attempt.")+channelKey,System.currentTimeMillis()).apply();
 if(action==PlaybackHealthPolicy.Action.AUDIO){trialStereo=true;previousCache=cacheMs;getContext().getSharedPreferences("vlc-auto-health",0).edit().putLong("audioAttempt2."+channelKey,System.currentTimeMillis()).apply();}
 else if(action==PlaybackHealthPolicy.Action.SOFTWARE){trialForceSoftware=true;trialForceHardware=false;previousCache=cacheMs;}
 else if(action==PlaybackHealthPolicy.Action.BUFFER){if(cacheMs>=4500){policy.trial="";policy.status="Buffer already at compatibility limit";return;}previousCache=cacheMs;trialCache=cacheMs<3000?3000:4500;
 bufferAddedRepair=false;
 String path=currentAddress==null?null:currentAddress.getPath();
 if(emptyPicture>=2&&!stereoActive&&path!=null&&path.endsWith(".ts")){
  trialStereo=bufferAddedRepair=true;
 }
 }
 else if(action==PlaybackHealthPolicy.Action.ROLLBACK){if(bufferAddedRepair||policy.audioAttempted)trialStereo=false;bufferAddedRepair=false;if(trialForceSoftware){trialForceSoftware=false;trialForceHardware=true;}trialCache=previousCache;}
 final Uri address=currentAddress;if(address==null)return;if(onAdjustment!=null)onAdjustment.run();Toast.makeText(getContext(),action==PlaybackHealthPolicy.Action.ROLLBACK?"Playback adjustment reverted":action==PlaybackHealthPolicy.Action.AUDIO?"Trying stereo audio and timing repair":action==PlaybackHealthPolicy.Action.SOFTWARE?"Trying software compatibility for this channel":action==PlaybackHealthPolicy.Action.BUFFER?"Trying a larger buffer for this channel":"Retrying stalled channel once",Toast.LENGTH_SHORT).show();stopPlayback();clock.postDelayed(()->{if(isAttachedToWindow()&&address.equals(currentAddress))openMedia(address,lastHeaders);},750);
 }
 void adjustAudioDelay(int change,boolean reset){
  if(autoLive&&nativePlayer!=null&&repairedNative&&fixKey!=null){
   audioDelayMs=reset?0:Math.max(-3000,Math.min(3000,audioDelayMs+change));
   fixes().edit().putInt("sync."+fixKey,audioDelayMs).apply();
   return;
  }
  audioDelayMs=reset?0:Math.max(-30000,Math.min(30000,audioDelayMs+change));getContext().getSharedPreferences("vlc-auto-health",0).edit().putInt("audioDelay."+channelKey,audioDelayMs).apply();if(nativePlayer!=null&&audioDelayMs!=0)useVlc("Manual audio synchronization");if(autoLive&&fixKey!=null)fixes().edit().putInt("sync."+fixKey,audioDelayMs).apply();
  if(engine!=null){engine.setAudioDelay(audioDelayMs*1000L);android.util.Log.i("LiveFix","VLC delay ms="+engine.getAudioDelay()/1000L);}}
 void audioSync(Activity a){NativePlayback owner=nativePlayer;int originalDelay=audioDelayMs;LinearLayout panel=new LinearLayout(a);panel.setOrientation(1);panel.setPadding(28,12,28,12);TextView value=TvStyle.text(a,"",16);Runnable update=()->value.setText("Audio delay: "+audioDelayMs+" ms\nPositive values make sound play later. Saved for this channel.");update.run();panel.addView(value);Button later=TvStyle.button(a,"Sound is early · delay +250 ms",()->{adjustAudioDelay(250,false);update.run();}),earlier=TvStyle.button(a,"Sound is late · advance −250 ms",()->{adjustAudioDelay(-250,false);update.run();}),reset=TvStyle.button(a,"Reset audio delay",()->{adjustAudioDelay(0,true);update.run();});panel.addView(later);panel.addView(earlier);panel.addView(TvStyle.button(a,"Delay sound +1 second",()->{adjustAudioDelay(1000,false);update.run();}));panel.addView(TvStyle.button(a,"Advance sound −1 second",()->{adjustAudioDelay(-1000,false);update.run();}));if(autoLive&&(engine!=null||repairedNative)){
   panel.addView(TvStyle.button(a,"Delay sound +50 ms",()->{adjustAudioDelay(50,false);update.run();}));
   panel.addView(TvStyle.button(a,"Advance sound −50 ms",()->{adjustAudioDelay(-50,false);update.run();}));
  }
  panel.addView(reset);AlertDialog dialog=new TvMenu(a).setTitle("Audio synchronization").setView(panel).setNegativeButton("Close",null).create();dialog.setOnDismissListener(d->{
   if(owner!=null&&owner==nativePlayer&&autoLive&&repairedNative&&audioDelayMs!=originalDelay){
    if(onAdjustment!=null)onAdjustment.run();
    startNative(currentAddress,true);
   }
  });
  dialog.show();later.requestFocus();}
 void configureFonts(){try{java.io.File dir=new java.io.File(getContext().getFilesDir(),"vlc-fonts"),cache=new java.io.File(getContext().getCacheDir(),"vlc-font-cache");dir.mkdirs();cache.mkdirs();java.io.File font=new java.io.File(dir,"Roboto.ttf");if(!font.isFile()){java.io.File[] available=new java.io.File("/system/fonts").listFiles((d,n)->n.startsWith("Roboto")&&n.endsWith(".ttf"));if(available!=null&&available.length>0)java.nio.file.Files.copy(available[0].toPath(),font.toPath());}java.io.File config=new java.io.File(getContext().getFilesDir(),"vlc-fonts.conf");String xml="<?xml version=\"1.0\"?><!DOCTYPE fontconfig SYSTEM \"fonts.dtd\"><fontconfig><dir>"+dir.getAbsolutePath()+"</dir><cachedir>"+cache.getAbsolutePath()+"</cachedir></fontconfig>";java.nio.file.Files.write(config.toPath(),xml.getBytes(java.nio.charset.StandardCharsets.UTF_8));android.system.Os.setenv("FONTCONFIG_FILE",config.getAbsolutePath(),true);}catch(Exception ignored){}}
 void resize(){if((engine==null&&nativePlayer==null)||getWidth()<=0||getHeight()<=0)return;if(engine!=null)engine.getVLCVout().setWindowSize(getWidth(),getHeight());int[] fit=VideoOutputLayout.fit(getWidth(),getHeight(),nativeWidth,nativeHeight,sarNum,sarDen);VideoOutputLayout.size(surface,fit[0],fit[1]);VideoOutputLayout.size(subtitles,fit[0],fit[1]);}
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();outputLayout.start();}
 @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);post(this::resize);}
 void start(){manuallyPaused=false;if(nativePlayer!=null)nativePlayer.player.play();if(engine!=null&&!engine.isPlaying())engine.play();}void pause(){manuallyPaused=true;if(nativePlayer!=null)nativePlayer.player.pause();if(engine!=null)engine.pause();}boolean isPlaying(){if(nativePlayer!=null)return nativePlayer.player.isPlaying();return engine!=null&&engine.isPlaying();}
 int getCurrentPosition(){if(nativePlayer!=null)return (int)Math.min(Integer.MAX_VALUE,nativePlayer.position());return engine==null?0:(int)Math.max(0,Math.min(Integer.MAX_VALUE,engine.getTime()));}int getDuration(){if(nativePlayer!=null)return (int)Math.min(Integer.MAX_VALUE,nativePlayer.length());return engine==null?0:(int)Math.max(0,Math.min(Integer.MAX_VALUE,engine.getLength()));}void seekTo(int position){if(nativePlayer!=null)nativePlayer.seek(position);if(engine!=null&&engine.isSeekable())engine.setTime(position);}
 void setVolume(boolean value){if(value!=muted)progress.reset();muted=value;if(nativePlayer!=null)nativePlayer.player.setVolume(value?0:1);if(engine!=null)engine.setVolume(value?0:100);}
 void stopPlayback(){if(nativePlayer!=null){nativePlayer.release();nativePlayer=null;}setKeepScreenOn(false);if(audioRepair!=null){audioRepair.close();audioRepair=null;}started=false;clock.removeCallbacksAndMessages(null);org.videolan.libvlc.MediaPlayer old=engine;engine=null;if(old!=null){old.setEventListener(null);old.stop();if(old.getVLCVout().areViewsAttached())old.getVLCVout().detachViews();old.release();}if(source!=null){source.release();source=null;}if(lib!=null){lib.release();lib=null;}playbackState="Stopped";}
 @Override protected void onDetachedFromWindow(){outputLayout.stop();stopPlayback();super.onDetachedFromWindow();}
 void language(String language){requestedLanguage=language.equals("all")?"en":language;}
 String technical(){if(nativePlayer!=null)return nativePlayer.technical();StringBuilder b=new StringBuilder("LibVLC · "+playbackState+" · "+(softwareActive?"Software compatibility":"Hardware preferred"));if(source==null)return b.toString();try{for(int i=0;i<source.getTrackCount();i++){IMedia.Track t=source.getTrack(i);if(t instanceof IMedia.VideoTrack){IMedia.VideoTrack v=(IMedia.VideoTrack)t;if(engine!=null&&engine.getCurrentVideoTrack()!=null)v=engine.getCurrentVideoTrack();b.append("\nVideo: ").append(v.codec).append(" · ").append((v.width>0?v.width:nativeWidth)>0&&(v.height>0?v.height:nativeHeight)>0?((v.width>0?v.width:nativeWidth)+" × "+(v.height>0?v.height:nativeHeight)):"resolution unavailable");if(v.frameRateDen>0)b.append(String.format(Locale.ROOT," · %.2f fps",v.frameRateNum/(double)v.frameRateDen));if(v.bitrate>0)b.append(String.format(Locale.ROOT," · %.2f Mb/s declared",v.bitrate/1e6));}else if(t instanceof IMedia.AudioTrack&&engine!=null&&t.id==engine.getAudioTrack()){IMedia.AudioTrack a=(IMedia.AudioTrack)t;b.append("\nAudio: ").append(a.codec).append(" · ").append(a.channels>0?a.channels+" ch":"channel count unavailable").append(" · ").append(a.rate>0?(a.rate/1000.0)+" kHz":"sample rate unavailable").append(" · ").append(a.language==null?"und":a.language);if(a.bitrate>0)b.append(" · ").append(a.bitrate/1000).append(" kb/s declared");}}}catch(Exception ignored){}return b.toString();}
 IMedia.Stats sample(){if(source==null)return null;try{IMedia.Stats s=source.getStats();if(s==null)return null;long bytes=Integer.toUnsignedLong(s.readBytes),now=SystemClock.elapsedRealtime();String kind="Input";if(Integer.toUnsignedLong(s.demuxReadBytes)>bytes){bytes=Integer.toUnsignedLong(s.demuxReadBytes);kind="Demux";}if(!kind.equals(rateKind)){lastBytes=-1;rateKnown=false;rateKind=kind;}if(lastBytes>=0&&now-lastSample>=800){double measured=Math.max(0,bytes-lastBytes)*8.0/(now-lastSample)/1000;receiveMbps=!rateKnown?measured:receiveMbps*.65+measured*.35;rateKnown=bytes>0;lastBytes=bytes;lastSample=now;}else if(lastBytes<0){lastBytes=bytes;lastSample=now;}return s;}catch(Exception e){return null;}}
 String health(){if(nativePlayer!=null)return nativePlayer.health();IMedia.Stats s=sample();if(s==null)return "Statistics not yet available";return String.format(Locale.ROOT,"%s · Buffer %.0f%% · Video lost %d / shown %d\nAudio played %d · lost %d · Corrupt %d · Discontinuities %d",rateKnown?String.format(Locale.ROOT,"%s %.2f Mb/s",rateKind,receiveMbps):"Input rate unavailable",buffering,s.lostPictures,s.displayedPictures,s.playedAbuffers,s.lostAbuffers,s.demuxCorrupted,s.demuxDiscontinuity);}
 String diagnostics(){if(nativePlayer!=null)return nativePlayer.details()+(repairedNative?"\nTiming repair · audio delay "+audioDelayMs+" ms"+(remembered?" · verified":" · checking"):"")+"\n"+playbackState+" · "+outputLayout.describe();StringBuilder b=new StringBuilder(technical()).append("\n\n").append(outputLayout.describe()).append("\nSurface ").append(surface.getWidth()).append(" × ").append(surface.getHeight()).append(" · valid ").append(surface.getHolder().getSurface().isValid()).append("\n").append(health());IMedia.Stats s=sample();if(s!=null)b.append(String.format(Locale.ROOT,"\nRead %.2f MiB · Demux %.2f MiB\nDecoded video %d · audio %d · audio buffers played %d",Integer.toUnsignedLong(s.readBytes)/1048576.0,Integer.toUnsignedLong(s.demuxReadBytes)/1048576.0,s.decodedVideo,s.decodedAudio,s.playedAbuffers));b.append("\nBuffering events: ").append(bufferEvents).append(" (includes initial fill)").append("\nNetwork cache target: ").append(cacheMs).append(" ms").append("\nAutomatic monitor: ").append(autoLive?policy.status:"Not a live channel").append("\nAudio synchronization: ").append(audioDelayMs).append(" ms (positive delays sound)").append("\nAudio recovery: ").append(stereoActive?"Stereo PCM · MPEG-TS timing repair":"Normal output").append(audioRepair==null?"":" · "+audioRepair.adjusted+" audio timestamps repaired").append("\nPassthrough: off · Android PCM output");if(firstFrameAt>0)b.append("\nVideo output start: ").append(firstFrameAt-openedAt).append(" ms");b.append("\nVideo output: Android native surfaces · OpenGL texture output disabled");if(source!=null)try{for(int i=0;i<source.getTrackCount();i++){IMedia.Track t=source.getTrack(i);b.append("\n\nTrack ").append(t.id).append(": ").append(t.codec).append(" · profile ").append(t.profile<0?"unavailable":String.valueOf(t.profile)).append(" · level ").append(t.level<0?"unavailable":String.valueOf(t.level));if(t.description!=null&&!t.description.isEmpty())b.append("\n").append(safe(t.description));if(t instanceof IMedia.VideoTrack){IMedia.VideoTrack v=(IMedia.VideoTrack)t;if(engine!=null&&engine.getCurrentVideoTrack()!=null)v=engine.getCurrentVideoTrack();b.append("\nPixel aspect ").append(v.sarNum).append(':').append(v.sarDen).append(" · orientation ").append(v.orientation).append(" · projection ").append(v.projection);}}
 int[] keys={IMedia.Meta.NowPlaying,IMedia.Meta.Publisher,IMedia.Meta.Genre,IMedia.Meta.EncodedBy};String[] names={"Now playing","Publisher","Genre","Encoded by"};for(int i=0;i<keys.length;i++){String value=source.getMeta(keys[i]);if(value!=null&&!value.isEmpty())b.append("\n").append(names[i]).append(": ").append(safe(value));}}catch(Exception ignored){}return b.toString();}
 void rememberSoftware(boolean software){if(autoLive)forgetFix();if(!channelKey.isEmpty())getContext().getSharedPreferences("vlc-channel-decoders",0).edit().putBoolean(channelKey,software).apply();}
 static String decoderKey(String url){try{Uri u=Uri.parse(url);String value=u.buildUpon().clearQuery().fragment(null).build().toString().replaceFirst("\\.(m3u8|ts)$", "");byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();for(byte item:hash)b.append(String.format(Locale.ROOT,"%02x",item&255));return b.toString();}catch(Exception e){return "unknown";}}
 static String safe(String text){return text.replaceAll("https?://[^\\s]+","[address hidden]");}
 void tracks(Activity a){if(nativePlayer!=null){nativeTracks(a);return;}if(engine==null)return;ArrayList<String> names=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();org.videolan.libvlc.MediaPlayer.TrackDescription[] audio=engine.getAudioTracks(),subs=engine.getSpuTracks();if(audio!=null)for(org.videolan.libvlc.MediaPlayer.TrackDescription t:audio){names.add("Audio · "+t.name+(engine.getAudioTrack()==t.id?" ✓":""));final int id=t.id;actions.add(()->{if(engine!=null)engine.setAudioTrack(id);});}if(subs!=null)for(org.videolan.libvlc.MediaPlayer.TrackDescription t:subs){names.add("Subtitles · "+t.name+(engine.getSpuTrack()==t.id?" ✓":""));final int id=t.id;actions.add(()->{if(engine!=null)engine.setSpuTrack(id);});}new TvMenu(a).setTitle("Audio and subtitles").setItems(names.toArray(new String[0]),(d,i)->actions.get(i).run()).setNegativeButton("Close",null).show();}
}
