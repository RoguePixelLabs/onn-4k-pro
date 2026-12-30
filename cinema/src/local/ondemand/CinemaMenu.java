package local.ondemand;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

/** Shared D-pad sheet. The title and action bar stay outside the clipped scrolling region. */
final class CinemaMenu extends Dialog {
 final Activity host;
 final LinearLayout panel,body,footer;
 final TextView title;
 final ScrollView scroll;
 final ArrayList<View> rows=new ArrayList<>();
 View preferred,custom;
 boolean side;
 int width=446;
 int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
 GradientDrawable surface(int color,int radius){
  GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;
 }
 LinearLayout column(){LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);return l;}
 TextView label(CharSequence text,int size){
  TextView v=new TextView(host);v.setText(text);v.setTextColor(Color.WHITE);v.setTextSize(0,dp(size));
  v.setGravity(Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);return v;
 }
 CinemaMenu(Activity a){
  super(a,android.R.style.Theme_Material_Dialog_NoActionBar);
  host=a;requestWindowFeature(Window.FEATURE_NO_TITLE);
  Window win=getWindow();win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  win.addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_DIM_BEHIND);
  win.setDimAmount(.53f);
  panel=column();panel.setPadding(dp(20),dp(19),dp(20),dp(16));
  GradientDrawable shell=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xfa202e39,0xfa131c26,0xfa10151d});
  shell.setCornerRadius(dp(25));shell.setStroke(1,0x44ffffff);panel.setBackground(shell);panel.setClipToOutline(true);
  title=label("",22);title.setTypeface(Typeface.create("sans-serif-medium",0));title.setMaxLines(2);
  title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(8),0,dp(8),dp(14));
  title.setVisibility(View.GONE);panel.addView(title);
  scroll=new ScrollView(a){
   @Override protected void onMeasure(int w,int h){
    int cap=Math.min(dp(315),Math.round(host.getResources().getDisplayMetrics().heightPixels*.59f));
    super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.min(cap,MeasureSpec.getSize(h)),MeasureSpec.AT_MOST));
   }
  };
  scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);scroll.setVerticalScrollBarEnabled(false);
  scroll.setBackground(surface(0xff161f29,16));scroll.setClipToOutline(true);scroll.setClipChildren(true);
  body=column();body.setPadding(dp(5),dp(5),dp(5),dp(5));body.setClipToPadding(false);
  scroll.addView(body);panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
  footer=new LinearLayout(a);footer.setGravity(Gravity.CENTER);footer.setVisibility(View.GONE);
  footer.setPadding(0,dp(12),0,0);panel.addView(footer);
  setContentView(panel);
 }
 CinemaMenu setTitle(String value){title.setText(value);title.setVisibility(View.VISIBLE);return this;}
 CinemaMenu setMessage(CharSequence message){
  TextView text=label(message,15);text.setTextColor(0xffe0e7ee);text.setLineSpacing(dp(3),1);
  text.setPadding(dp(12),dp(9),dp(12),dp(12));body.addView(text);return this;
 }
 CinemaMenu setView(View view){
  if(view instanceof ScrollView){
   ScrollView wrapper=(ScrollView)view;view=wrapper.getChildAt(0);wrapper.removeView(view);width=535;
  }
  custom=view;styleInputs(view);body.addView(view,new LinearLayout.LayoutParams(-1,-2));return this;
 }
 void styleInputs(View view){
  if(view instanceof ViewGroup){
   ViewGroup group=(ViewGroup)view;
   for(int n=0;n<group.getChildCount();n++)styleInputs(group.getChildAt(n));
  }
  if(view instanceof EditText||view instanceof CheckBox){
   TextView text=(TextView)view;text.setTextSize(0,dp(14));text.setTextColor(-1);text.setHintTextColor(0xffa9b6c5);
   text.setMinHeight(dp(45));text.setPadding(dp(10),dp(6),dp(10),dp(6));
   text.setBackground(surface(0xff263340,12));
   text.setOnFocusChangeListener((v,f)->{
    GradientDrawable g=surface(f?0xff344657:0xff263340,12);
    if(f)g.setStroke(dp(2),-1);v.setBackground(g);
   });
   if(text instanceof CheckBox)((CheckBox)text).setButtonTintList(android.content.res.ColorStateList.valueOf(-1));
  }
 }
 CinemaMenu overlay(){side=true;width=393;getWindow().setDimAmount(.24f);return this;}
 CinemaMenu section(String name){
  TextView h=label(name.toUpperCase(java.util.Locale.ROOT),11);h.setLetterSpacing(.14f);h.setTextColor(0xffb1c5d7);
  h.setPadding(dp(12),dp(11),0,dp(7));body.addView(h);return this;
 }
 static void focusStyle(Activity a,TextView b,int radius){
  float density=a.getResources().getDisplayMetrics().density;
  b.setFocusable(true);b.setFocusableInTouchMode(true);b.setClickable(true);b.setId(View.generateViewId());
  b.setTypeface(Typeface.create("sans-serif-medium",0));
  b.setOnFocusChangeListener((v,f)->{
   GradientDrawable g=new GradientDrawable();g.setCornerRadius(radius*density);
   g.setColor(f?Color.WHITE:0xff263340);v.setBackground(g);
   b.setTextColor(f?0xff07111c:0xfff5f8ff);
   float scale=f?1.016f:1;v.animate().scaleX(scale).scaleY(scale).setDuration(135).start();
  });
  b.getOnFocusChangeListener().onFocusChange(b,false);
 }
 TextView row(String name,boolean selected,Runnable action){
  TextView b=label((selected?"✓   ":"")+name,15);b.setMaxLines(2);b.setEllipsize(android.text.TextUtils.TruncateAt.END);
  b.setPadding(dp(15),dp(6),dp(15),dp(6));b.setMinimumHeight(dp(43));b.setSelected(selected);
  focusStyle(host,b,13);b.setOnClickListener(v->action.run());
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(3);lp.bottomMargin=dp(3);
  body.addView(b,lp);rows.add(b);if(selected&&preferred==null)preferred=b;return b;
 }
 CinemaMenu setItems(CharSequence[] names,DialogInterface.OnClickListener click){return list(names,-1,click,false);}
 CinemaMenu setSingleChoiceItems(CharSequence[] names,int selected,DialogInterface.OnClickListener click){return list(names,selected,click,true);}
 CinemaMenu list(CharSequence[] names,int selected,DialogInterface.OnClickListener click,boolean single){

  for(int i=0;i<names.length;i++){
   final int k=i;
   row(String.valueOf(names[i]),i==selected,()->{if(!single)dismiss();click.onClick(this,k);});
  }
  return this;
 }
 CinemaMenu action(String name,int which,DialogInterface.OnClickListener click){
  TextView b=label(name,14);focusStyle(host,b,22);b.setGravity(Gravity.CENTER);b.setMaxLines(2);
  b.setOnClickListener(v->{dismiss();if(click!=null)click.onClick(this,which);});
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(42),1);lp.setMargins(dp(4),0,dp(4),0);
  footer.setVisibility(View.VISIBLE);footer.addView(b,lp);return this;
 }
 CinemaMenu setPositiveButton(String name,DialogInterface.OnClickListener click){return action(name,BUTTON_POSITIVE,click);}
 CinemaMenu setNeutralButton(String name,DialogInterface.OnClickListener click){width=538;return action(name,BUTTON_NEUTRAL,click);}
 CinemaMenu setNegativeButton(String name,DialogInterface.OnClickListener click){return action(name,BUTTON_NEGATIVE,click);}
 CinemaMenu lock(){setCancelable(false);return this;}
 @Override public void show(){
  if(host.isFinishing()||host.isDestroyed())return;
  Window win=getWindow();
  if(side){win.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);WindowManager.LayoutParams lp=win.getAttributes();lp.x=dp(24);win.setAttributes(lp);}
  super.show();
  win.setLayout(Math.min(dp(width),host.getResources().getDisplayMetrics().widthPixels-dp(40)),-2);
  win.getDecorView().setSystemUiVisibility(5894);
  if(preferred!=null)preferred.requestFocus();
  else if(!rows.isEmpty())rows.get(0).requestFocus();
  else if(custom!=null&&custom.hasFocusable())custom.requestFocus();
  else if(footer.getChildCount()>0)footer.getChildAt(footer.getChildCount()-1).requestFocus();
  panel.postDelayed(()->{
   if(isShowing())android.util.Log.d("CinemaLayout","Menu rows="+rows.size()+" height="+panel.getHeight()+" viewport="+scroll.getHeight()+" focus="+(getCurrentFocus()!=null));
  },450);
 }
}

