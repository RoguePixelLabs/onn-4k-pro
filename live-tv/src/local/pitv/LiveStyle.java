package local.pitv;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class LiveStyle {
 static final int BASE=0xff060a10, INK=0xfff7f9fc, SUB=0xffb4c1d1, DARK=0xff0a1018,
  TILE=0xff192330, CURRENT=0xff243345, SELECTED=0xff364d67, LIVE=0xffff5265;
 static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL);
 static GradientDrawable background(){
  return new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff19293b,0xff0b131e,BASE});
 }
 static GradientDrawable surface(View v,int fill,int radius,int edge){
  GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(TvStyle.dp(v.getContext(),radius));
  if(edge!=0)d.setStroke(Math.max(1,TvStyle.dp(v.getContext(),1)),edge);
  return d;
 }
 static void control(TextView v,boolean focused){
  v.setTextColor(focused?DARK:INK);
  v.setBackground(surface(v,focused?Color.WHITE:0x7045576b,20,focused?0:0x19ffffff));
 }
 static void button(TextView v){
  v.setTypeface(MEDIUM);v.setBackgroundTintList(null);control(v,false);
  v.setOnFocusChangeListener((view,f)->control(v,f));
 }
 static void heading(TextView v){
  v.setLetterSpacing(-.025f);
  int s=TvStyle.dp(v.getContext(),8);
  GradientDrawable dot=new GradientDrawable();dot.setShape(GradientDrawable.OVAL);
  dot.setColor(LIVE);dot.setBounds(0,0,s,s);
  v.setCompoundDrawables(dot,null,null,null);v.setCompoundDrawablePadding(TvStyle.dp(v.getContext(),7));
 }
 static void glass(View v){
  GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xf21e2a39,0xf50b111a});
  bg.setCornerRadius(TvStyle.dp(v.getContext(),15));bg.setStroke(1,0x42ffffff);v.setBackground(bg);
 }
}