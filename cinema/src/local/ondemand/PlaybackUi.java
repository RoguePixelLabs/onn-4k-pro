package local.ondemand;
import android.graphics.drawable.GradientDrawable;import android.view.*;import android.widget.*;import android.os.*;
/** Visible startup feedback and a remote-friendly transport bar; never owns a decoder. */
final class PlaybackUi {
 final MainActivity a;final VodPlayer player;final FrameLayout frame;final LinearLayout controls,loading;final TextView state,elapsed,remaining,loadingTitle,loadingNote;final ProgressBar spinner;final SeekBar timeline;final Button play;final Handler clock=new Handler();boolean closed;int lastShown;long lastPictureAt=SystemClock.elapsedRealtime();
 PlaybackUi(MainActivity app,VodPlayer p,FrameLayout root){a=app;player=p;frame=root;
  loading=new LinearLayout(a);loading.setOrientation(1);loading.setGravity(Gravity.CENTER);loading.setPadding(a.dp(24),a.dp(18),a.dp(24),a.dp(18));loading.setBackground(a.shape(0xc6101821,0x326a7784,24));loading.setClickable(false);loading.setFocusable(false);spinner=new ProgressBar(a);loading.addView(spinner,new LinearLayout.LayoutParams(a.dp(38),a.dp(38)));loadingTitle=a.text("Loading video…",22);loadingTitle.setGravity(Gravity.CENTER);loadingTitle.setPadding(0,a.dp(10),0,a.dp(4));loading.addView(loadingTitle);loadingNote=a.text("Connecting to the stream",14);loadingNote.setGravity(Gravity.CENTER);loadingNote.setTextColor(0xffdae2eb);loading.addView(loadingNote);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(a.dp(420),-2,Gravity.CENTER);root.addView(loading,lp);
  controls=new LinearLayout(a);controls.setOrientation(1);controls.setPadding(a.dp(38),a.dp(54),a.dp(38),a.dp(24));controls.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x0002060a,0xae030609,0xee020509}));TextView title=a.text(a.videoName,24);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));title.setShadowLayer(5,0,2,0x99000000);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);controls.addView(title);state=a.text("Loading…",13);state.setPadding(0,a.dp(2),0,a.dp(3));state.setTextColor(0xffdae2eb);controls.addView(state);
  LinearLayout progress=new LinearLayout(a);progress.setGravity(Gravity.CENTER_VERTICAL);elapsed=a.text("0:00",12);elapsed.setGravity(Gravity.CENTER);progress.addView(elapsed,new LinearLayout.LayoutParams(a.dp(58),a.dp(26)));timeline=new SeekBar(a);timeline.setId(View.generateViewId());timeline.setTag("playback:timeline");timeline.setContentDescription("Playback position. Left or right skips 10 seconds.");timeline.setMax(1000);timeline.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffffffff));timeline.setThumbTintList(android.content.res.ColorStateList.valueOf(0xffffffff));timeline.setOnFocusChangeListener((v,f)->v.setBackground(a.shape(f?0x33ffffff:0x00000000,f?0xffedf0ff:0,8)));timeline.setOnKeyListener((v,k,e)->{if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT){if(e.getAction()==0)player.seek(k==KeyEvent.KEYCODE_DPAD_LEFT?-10000:10000);a.keepControls();return true;}return false;});timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){boolean dragging;public void onProgressChanged(SeekBar b,int value,boolean user){if(user&&dragging&&player.activeEngine()){long length=player.duration();elapsed.setText(time(length*value/1000));}}public void onStartTrackingTouch(SeekBar b){dragging=true;a.keepControls();}public void onStopTrackingTouch(SeekBar b){if(player.activeEngine()&&player.seekable()){long target=player.duration()*b.getProgress()/1000;player.seekTo(Math.max(0,target));player.lastSeek=SystemClock.elapsedRealtime();player.previous=null;}dragging=false;a.keepControls();}});progress.addView(timeline,new LinearLayout.LayoutParams(0,a.dp(26),1));remaining=a.text("--:--",12);remaining.setGravity(Gravity.CENTER);progress.addView(remaining,new LinearLayout.LayoutParams(a.dp(70),a.dp(26)));controls.addView(progress);
  LinearLayout transport=new LinearLayout(a);transport.setGravity(Gravity.CENTER);transport.setPadding(0,a.dp(7),0,0);transport.setClipChildren(false);transport.setClipToPadding(false);Button back=button("−10", "Back 10 seconds",()->player.seek(-10000));play=button("Ⅱ", "Pause",()->{if(player.ended&&player.activeEngine()){player.replay();}else player.toggle();refresh();a.keepControls();});Button forward=button("+10","Forward 10 seconds",()->player.seek(10000));Button tracks=button("Audio & CC","Audio and subtitles",()->player.trackMenu(a));Button sources=button("Sources","Choose another source",a::returnToSources);Button more=button("•••","More playback options",()->new CinemaMenu(a).overlay().setTitle("Playback options").setItems(new String[]{"Playback details","Choose another source"},(d,n)->{if(n==1)a.returnToSources();else new CinemaMenu(a).overlay().setTitle("Playback details").setMessage(player.diagnostics()).setPositiveButton("Close",null).show();}).setNegativeButton("Close",null).show());
  final org.json.JSONObject series="series".equals(a.type)?a.selected:null;
  final org.json.JSONObject episode=series==null?null:EpisodeInfo.next(series,player.id);
  Button skip=episode==null?null:button("Next episode","Next episode",()->AutoNext.advanceNow(a,player,series,episode));
  java.util.ArrayList<Button> row=new java.util.ArrayList<>();
  row.add(back);row.add(play);row.add(forward);
  if(skip!=null)row.add(skip);
  {
   row.add(button("Vol −","Volume down",()->adjust(-1)));
   row.add(button("Vol +","Volume up",()->adjust(1)));
   row.add(button("Mute","Mute or unmute",()->adjust(0)));
  }
  row.add(tracks);row.add(sources);row.add(more);
  Button[] buttons=row.toArray(new Button[0]);
  for(Button b:buttons){LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(b==play?a.dp(46):b==skip?a.dp(112):b==tracks?a.dp(108):b==sources?a.dp(82):a.dp(54),a.dp(38));bp.setMargins(a.dp(4),0,a.dp(4),0);transport.addView(b,bp);}controls.addView(transport);for(int i=0;i<buttons.length;i++){final int index=i;buttons[i].setOnKeyListener((v,k,e)->{View next=k==KeyEvent.KEYCODE_DPAD_LEFT?buttons[Math.max(0,index-1)]:k==KeyEvent.KEYCODE_DPAD_RIGHT?buttons[Math.min(buttons.length-1,index+1)]:k==KeyEvent.KEYCODE_DPAD_UP?timeline:k==KeyEvent.KEYCODE_DPAD_DOWN?v:null;if(next==null)return false;if(e.getAction()==0)next.requestFocus();return true;});}timeline.setNextFocusDownId(play.getId());timeline.setNextFocusUpId(timeline.getId());FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);root.addView(controls,cp);a.playbackControls=controls;a.playbackFirst=play;play.requestFocus();refresh();clock.postDelayed(update,250);
 }
 void adjust(int direction){
  if(closed||a.player!=player)return;
  player.changeVolume(direction);
  if(controls.getVisibility()!=View.VISIBLE){controls.setVisibility(View.VISIBLE);play.requestFocus();}
  refresh();a.keepControls();
 }
 Button button(String label,String description,Runnable action){Button b=a.button(label,()->{action.run();a.keepControls();});b.setContentDescription(description);b.setTextSize(0,a.dp(description.equals("Pause")?20:13));b.setPadding(a.dp(3),0,a.dp(3),0);
 b.setGravity(Gravity.CENTER);b.setSingleLine(true);b.setLetterSpacing(0);
 b.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
 b.setBackground(a.shape(0x66495660,0,23));
 b.setOnFocusChangeListener((v,f)->{
  b.setBackground(a.shape(f?0xffffffff:0x66495660,0,23));
  b.setTextColor(f?0xff070d14:0xffffffff);
  float scale=f?1.08f:1f;
  b.animate().scaleX(scale).scaleY(scale).setDuration(145).start();
 });b.setTag("playback:"+description);return b;}
 static String time(long ms){long seconds=Math.max(0,ms)/1000;return seconds>=3600?String.format(java.util.Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60):String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);}
 void refresh(){if(closed||player.closed)return;long position=!player.activeEngine()?0:Math.max(0,player.position()),length=!player.activeEngine()?0:player.duration();int shown=player.shown();long now=SystemClock.elapsedRealtime();if(shown!=lastShown){lastShown=shown;lastPictureAt=now;}boolean failed=player.state.startsWith("Source failed"),waiting=!player.paused&&!player.ended&&!failed&&(shown==0||player.state.equals("Buffering")||now-lastPictureAt>8000);loading.setVisibility(waiting||failed||player.ended?View.VISIBLE:View.GONE);spinner.setVisibility(waiting?View.VISIBLE:View.GONE);{loadingTitle.setText(failed?"Unable to play this stream":player.ended?"Finished":shown>0?"Buffering…":"Loading video…");loadingNote.setText(failed?"Choose Sources to try another stream":player.ended?(EpisodeInfo.next(a.selected==null?new org.json.JSONObject():a.selected,player.id)!=null?"Select Next episode to choose a source":"Press Back to return"):player.openedAt>0&&now-player.openedAt>15000?"Still waiting · you can choose another source":shown>0?"Waiting for more video":"Connecting and preparing the video");}String status=failed?"Playback failed":player.ended?"Finished":player.paused?"Paused":waiting?"Loading…":"Playing";
  status+=player.volume==0?"  ·  Muted":"  ·  Volume "+player.volume+"%";
  state.setText(status);play.setText(player.paused||player.ended?"▶":"Ⅱ");play.setContentDescription(player.paused?"Play":"Pause");elapsed.setText(time(position));remaining.setText(length>0?"−"+time(length-position):"--:--");timeline.setEnabled(length>0&&player.activeEngine()&&player.seekable());if(!timeline.isPressed())timeline.setProgress(length>0?(int)Math.min(1000,position*1000/length):0);if(player.paused||failed||player.ended){if(controls.getVisibility()!=View.VISIBLE){controls.setVisibility(View.VISIBLE);play.requestFocus();}}}
 final Runnable update=new Runnable(){public void run(){if(closed)return;refresh();clock.postDelayed(this,250);}};
 void close(){closed=true;clock.removeCallbacksAndMessages(null);}
}



