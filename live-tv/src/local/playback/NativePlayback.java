package local.playback;

import android.os.Handler;
import android.os.SystemClock;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.util.Log;
import androidx.media3.common.*;
import androidx.media3.common.text.CueGroup;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.SubtitleView;
import java.util.*;

// One session per source. The host releases us before attaching VLC to the same surface.
public final class NativePlayback implements Player.Listener, AnalyticsListener {
 public interface Host {
  void state(String value);
  void size(int w,int h,int ratio);
  void picture();
  void progress();
  void fallback(String reason);
 }
 public final ExoPlayer player;
 private final Host host;
 private final Handler handler=new Handler(android.os.Looper.getMainLooper());
 private final SubtitleView captions;
 private final FrameLayout root;
 private boolean closed,failed,first;
 private long lastAdvance;
 private int lastShown;
 private String decoder="Waiting for video",audio="Waiting",format="";
 private final int timeout;
 public NativePlayback(FrameLayout view,SurfaceView surface,Host callbacks,String agent,
     String language,boolean subs,boolean trailer,int waitMs) {
  root=view;host=callbacks;timeout=waitMs;
  android.content.Context c=view.getContext();
  captions=new SubtitleView(c);
  captions.setFocusable(false);
  DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setUserAgent(agent)
    .setConnectTimeoutMs(9000).setReadTimeoutMs(12000);
  DefaultRenderersFactory render=new DefaultRenderersFactory(c).setEnableDecoderFallback(true);
  ExoPlayer.Builder builder=new ExoPlayer.Builder(c,render);
  if(!trailer)builder.setLoadControl(new DefaultLoadControl.Builder()
   .setBufferDurationsMs(12000,35000,2000,5500).build());
  player=builder
   .setMediaSourceFactory(new DefaultMediaSourceFactory(new DefaultDataSource.Factory(c,http))).build();
  try {
   TrackSelectionParameters.Builder tracks=player.getTrackSelectionParameters().buildUpon()
    .setPreferredAudioLanguage(language).setPreferredTextLanguage("en").setTrackTypeDisabled(C.TRACK_TYPE_TEXT,!subs);
   if(trailer)tracks.setMaxVideoSize(1920,1080).setForceHighestSupportedBitrate(true);
   player.setTrackSelectionParameters(tracks.build());
   player.setVideoSurfaceView(surface);
   player.addListener(this);player.addAnalyticsListener(this);
   view.addView(captions,new FrameLayout.LayoutParams(-1,-1));
  }catch(RuntimeException|LinkageError e){release();throw e;}
 }
 public void start(String url,long position,float volume,boolean paused,String external){
  MediaItem.Builder item=new MediaItem.Builder().setUri(url);
  if(external!=null&&!external.isEmpty()){
   String path=android.net.Uri.parse(external).getPath();
   String mime=path!=null&&path.endsWith(".vtt")?MimeTypes.TEXT_VTT:MimeTypes.APPLICATION_SUBRIP;
   item.setSubtitleConfigurations(Collections.singletonList(new MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(external)).setMimeType(mime).setLanguage("en").build()));
  }
  player.setVolume(volume);
  if(position>0)player.setMediaItem(item.build(),position);else player.setMediaItem(item.build());
  lastAdvance=SystemClock.elapsedRealtime();
  player.setPlayWhenReady(!paused);player.prepare();
  handler.postDelayed(this::tick,1000);
 }
 public void release(){
  if(closed)return;
  closed=true;handler.removeCallbacksAndMessages(null);
  player.removeListener(this);player.removeAnalyticsListener(this);
  player.release();root.removeView(captions);
 }
 private int jumps;
 private long windowStart;
 public boolean watchLiveTiming;
 @Override public void onAudioSinkError(EventTime time,Exception err){
  if(!watchLiveTiming||closed||failed||!(err instanceof androidx.media3.exoplayer.audio.AudioSink.UnexpectedDiscontinuityException))return;
  long now=SystemClock.elapsedRealtime();
  if(now-windowStart>5000){windowStart=now;jumps=0;}
  if(++jumps>=4)fail("Bad timestamps");
 }
 public void fail(String reason){
  if(closed||failed)return;
  failed=true;
  handler.post(()->{if(!closed){Log.w("OnnMedia","VLC fallback "+reason);host.fallback(reason);}});
 }
 @Override public void onPlayerError(PlaybackException e){fail(e.getErrorCodeName());}
 @Override public void onPlaybackStateChanged(int state){
  if(closed||failed)return;
  if(state==Player.STATE_ENDED){if(!first)fail("No video");else host.state("Ended");}
  else if(state==Player.STATE_BUFFERING)host.state("Buffering");
  else if(state==Player.STATE_READY){
   Tracks t=player.getCurrentTracks();
   if(t.containsType(C.TRACK_TYPE_VIDEO)&&!t.isTypeSelected(C.TRACK_TYPE_VIDEO)){fail("Unsupported video");return;}
   if(t.containsType(C.TRACK_TYPE_AUDIO)&&!t.isTypeSelected(C.TRACK_TYPE_AUDIO)){fail("Unsupported audio");return;}
   host.state(player.getPlayWhenReady()?"Playing":"Paused");
  }
 }
 @Override public void onPlayWhenReadyChanged(boolean ready,int reason){
  lastAdvance=SystemClock.elapsedRealtime();
  if(!closed&&!failed&&player.getPlaybackState()==Player.STATE_READY)host.state(ready?"Playing":"Paused");
 }
 @Override public void onCues(CueGroup group){if(!closed)captions.setCues(group.cues);}
 @Override public void onVideoSizeChanged(VideoSize v){
  if(!closed&&v.width>0)host.size(v.width,v.height,Math.round(1000*v.pixelWidthHeightRatio));
 }
 @Override public void onVideoDecoderInitialized(EventTime t,String name,long at,long duration){
  decoder=name;Log.i("OnnMedia","Video decoder "+name);
 }
 @Override public void onAudioDecoderInitialized(EventTime t,String name,long at,long duration){audio=name;}
 @Override public void onRenderedFirstFrame(){
  if(closed||failed||first)return;
  first=true;lastAdvance=SystemClock.elapsedRealtime();
  Log.i("OnnMedia","First frame "+decoder);
  host.picture();
 }
 public int shown(){DecoderCounters d=player.getVideoDecoderCounters();if(d==null)return 0;d.ensureUpdated();return d.renderedOutputBufferCount;}
 public int dropped(){DecoderCounters d=player.getVideoDecoderCounters();return d==null?0:d.droppedBufferCount;}
 public long length(){return Math.max(0,player.getDuration());}
 public long position(){return Math.max(0,player.getCurrentPosition());}
 public boolean seekable(){return player.isCurrentMediaItemSeekable();}
 public void seek(long ms){if(seekable()){lastAdvance=SystemClock.elapsedRealtime();player.seekTo(Math.max(0,ms));}}
 private void tick(){
  if(closed||failed||player.getPlaybackState()==Player.STATE_ENDED)return;
  int n=shown();long now=SystemClock.elapsedRealtime();
  if(!player.getPlayWhenReady()||n!=lastShown){lastAdvance=now;lastShown=n;}
  else if(now-lastAdvance>timeout){fail(first?"Picture stalled":"Startup timeout");return;}
  host.progress();
  if(!closed&&!failed)handler.postDelayed(this::tick,1000);
 }
 public String technical(){
  Format f=player.getVideoFormat();
  if(f!=null)format=f.sampleMimeType+" · "+f.width+" × "+f.height;
  return "Media3 · "+format+" · "+decoder;
 }
 public String health(){return "Shown "+shown()+" · dropped "+dropped()+" · buffer "+player.getTotalBufferedDuration()/1000+" s";}
 public String details(){return technical()+"\n"+health()+"\nAudio · "+audio+"\nPosition "+position()/1000+" s";}
 public static final class Choice {
  public String label,key,language;public boolean selected,forced;public Runnable select;
 }
 public List<Choice> choices(boolean audioTrack){
  List<Choice> list=new ArrayList<>();int kind=audioTrack?C.TRACK_TYPE_AUDIO:C.TRACK_TYPE_TEXT;
  if(closed)return list;
  if(!audioTrack){
   Choice off=new Choice();off.label="Off";off.key="off";
   off.selected=!player.getCurrentTracks().isTypeSelected(kind);
   off.select=()->{if(!closed)player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(kind).setTrackTypeDisabled(kind,true).build());};
   list.add(off);
  }
  int ordinal=0;
  for(Tracks.Group g:player.getCurrentTracks().getGroups())if(g.getType()==kind){
   for(int i=0;i<g.length;i++){
    if(!g.isTrackSupported(i))continue;
    Format f=g.getTrackFormat(i);Choice option=new Choice();
    option.language=f.language;
    option.forced=(f.selectionFlags&C.SELECTION_FLAG_FORCED)!=0;
    String lang=f.language==null?"":Locale.forLanguageTag(f.language).getDisplayLanguage(Locale.ENGLISH);
    String label=f.label==null?lang:f.label;
    option.label=(++ordinal)+" · "+(label.isEmpty()?(audioTrack?"Audio":"Subtitle"):label)
      +(option.forced?" · Forced":"")+(audioTrack&&f.channelCount>0?" · "+f.channelCount+" ch":"");
    option.key=ordinal+"|"+f.language+"|"+f.label;
    option.selected=g.isTrackSelected(i);
    TrackSelectionOverride pick=new TrackSelectionOverride(g.getMediaTrackGroup(),i);
    option.select=()->{if(!closed)player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(kind,false).setOverrideForType(pick).build());};
    list.add(option);
   }
  }
  return list;
 }
}
