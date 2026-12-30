package local.pitv;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Game streaming shortcuts. */
final class GamingShelf extends FrameLayout {
 interface Items {
  Drawable artwork(int index,boolean cover);
  void select(int index);
  void launch(int index);
 }
 private final Items items;
 private final String[] names,genres,notes;

 private final FrameLayout[] tiles;
 private final ImageView previous,wall;
 private final TextView title,genre,description,play,counter;
 private final float scale;
 private int current=-1;
 private int px(float v){return Math.round(scale*v);}
 private <T extends View> T place(T v,int x,int y,int w,int h){
  LayoutParams lp=new LayoutParams(px(w),px(h));lp.leftMargin=px(x);lp.topMargin=px(y);addView(v,lp);return v;
 }
 private GradientDrawable round(int color,int r,int stroke){
  GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(px(r));
  if(stroke!=0)bg.setStroke(px(2.5f),stroke);return bg;
 }
 private TextView text(String s,int x,int y,int w,int h,int size,boolean bold){
  TextView v=place(new TextView(getContext()),x,y,w,h);
  v.setText(s);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size));v.setTextColor(-1);
  v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));
  v.setGravity(Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);v.setMaxLines(1);
  v.setEllipsize(android.text.TextUtils.TruncateAt.END);v.setShadowLayer(px(3),0,1,0x78000000);
  return v;
 }
 private ImageView background(){
  ImageView image=place(new ImageView(getContext()),0,0,960,540);
  image.setScaleType(ImageView.ScaleType.CENTER_CROP);return image;
 }
 private void shade(GradientDrawable.Orientation dir,int y,int h,int... colors){
  place(new View(getContext()),0,y,960,h).setBackground(new GradientDrawable(dir,colors));
 }
 private void focusable(View v){
  v.setId(View.generateViewId());v.setFocusable(true);v.setFocusableInTouchMode(true);
 }
 GamingShelf(Activity a,float density,int initial,String[] labels,String[] categories,String[] summaries,Items source){
  super(a);scale=density;items=source;names=labels;genres=categories;notes=summaries;
  setBackgroundColor(0xff04070b);previous=background();wall=background();
  shade(GradientDrawable.Orientation.LEFT_RIGHT,0,540,0xf203060b,0xae03060b,0x1203060b,0);
  shade(GradientDrawable.Orientation.TOP_BOTTOM,0,100,0xa004070a,0);
  shade(GradientDrawable.Orientation.TOP_BOTTOM,214,326,0,0x9503060a,0xf604070b,0xff04070b,0xff04070b);
  ImageView icon=place(new ImageView(a),39,14,31,29);
  icon.setImageDrawable(new HomeScreen.AppIcon(3));
  text("Gaming",77,12,132,35,21,true);
  text(" /    Game Streaming",158,12,300,36,16,false).setTextColor(0xffe2e5ef);
  counter=text("",796,16,124,27,14,true);counter.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  genre=text("",42,100,440,22,11,true);genre.setLetterSpacing(.2f);
  title=text("",39,124,490,66,46,true);
  title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));title.setLetterSpacing(-.035f);
  title.setAutoSizeTextTypeUniformWithConfiguration(px(29),px(46),2,TypedValue.COMPLEX_UNIT_PX);
  description=text("",43,192,372,47,16,false);description.setMaxLines(2);description.setGravity(Gravity.TOP);
  description.setTextColor(0xffe6eaf1);description.setLineSpacing(px(2),1);
  play=text("",42,253,144,40,16,true);focusable(play);
  play.setGravity(Gravity.CENTER);play.setShadowLayer(0,0,0,0);play.setBackground(round(0x55bac8d4,22,0));
  play.setOnFocusChangeListener((v,f)->{
   play.setTextColor(f?0xff080c12:-1);play.setBackground(round(f?-1:0x55bac8d4,22,0));
   lift(v,f);
  });
  play.setOnClickListener(v->items.launch(current));
  text("PC shortcuts",33,320,500,32,20,true);
  int w=116,h=142,step=130;
  tiles=new FrameLayout[labels.length];
  for(int i=0;i<labels.length;i++){
   int n=i,x=32+i*step;
   FrameLayout tile=tiles[i]=place(new FrameLayout(a),x,362,w,h);
   tile.setBackground(round(0xff182233,12,0));tile.setClipToOutline(true);
   ImageView cover=new ImageView(a);cover.setImageDrawable(items.artwork(i,true));
   cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
   tile.addView(cover,new LayoutParams(-1,-1));
   if(i==6){
    tile.setBackground(round(0xff343c48,12,0));
    cover.setTranslationY(-px(18));
    TextView name=new TextView(a);
    name.setText(labels[i].toUpperCase(java.util.Locale.ROOT));name.setTextColor(Color.WHITE);
    name.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
    name.setLetterSpacing(.09f);name.setTextSize(0,px(15));name.setGravity(Gravity.CENTER);
    LayoutParams lp=new LayoutParams(-1,px(26),Gravity.BOTTOM);lp.bottomMargin=px(24);
    tile.addView(name,lp);
   }

   tile.setContentDescription(labels[i]);
   focusable(tile);
   tile.setOnClickListener(v->items.launch(n));
   tile.setOnFocusChangeListener((v,f)->{
    tile.setForeground(f?round(0,12,-1):null);lift(v,f);
    if(f)select(n);
   });
  }
  for(int i=0;i<notes.length;i++){
   tiles[i].setNextFocusUpId(play.getId());tiles[i].setNextFocusDownId(tiles[i].getId());
   tiles[i].setNextFocusLeftId(tiles[Math.max(0,i-1)].getId());
   tiles[i].setNextFocusRightId(tiles[Math.min(notes.length-1,i+1)].getId());
  }
  play.setNextFocusUpId(play.getId());
  play.setOnKeyListener((v,k,e)->{
   if(k!=KeyEvent.KEYCODE_DPAD_RIGHT&&k!=KeyEvent.KEYCODE_DPAD_LEFT)return false;
   if(e.getAction()==KeyEvent.ACTION_DOWN)tiles[Math.max(0,Math.min(notes.length-1,current+(k==22?1:-1)))].requestFocus();
   return true;
  });
  int first=Math.max(0,Math.min(notes.length-1,initial));select(first);
  tiles[first].requestFocus();
 }
 private void lift(View v,boolean focus){
  if(!TvStyle.motion(getContext()))return;
  float zoom=focus?1.048f:1;
  v.animate().scaleX(zoom).scaleY(zoom).translationY(focus?-px(2):0).translationZ(focus?px(5):0)
   .setInterpolator(new android.view.animation.DecelerateInterpolator()).setDuration(170).start();
 }
 private void select(int i){
  if(i==current)return;
  items.select(i);title.setText(names[i]);genre.setText(genres[i]);description.setText(notes[i]);
  counter.setTranslationX( (i==1||i==2)?-px(86):0);
  counter.setText((i+1)+"   /   "+notes.length);
  play.setText(i<3?"\u25b6   Play":"Open");
  play.setNextFocusDownId(tiles[i].getId());
  wall.animate().cancel();previous.setImageDrawable(wall.getDrawable());
  wall.setImageDrawable(items.artwork(i,false));
  if(current>=0&&TvStyle.motion(getContext())){wall.setAlpha(0f);wall.animate().alpha(1).setDuration(265).start();}
  current=i;
 }
}


