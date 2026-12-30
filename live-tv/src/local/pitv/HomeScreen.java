package local.pitv;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.JSONObject;

/** Positions are in 960 x 540 TV design units. */
final class HomeScreen {
 final MainActivity app;
 final FrameLayout screen,video;
 final Button[] apps=new Button[4];
 final View logo,settings,weather;
 final ImageView art;
 final TextView kicker,meta;
 int last=0;
 int dp(int n){return app.dp(n);}
 <T extends View>T place(T v,int x,int y,int w,int h){
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(w),dp(h));
  lp.leftMargin=dp(x);lp.topMargin=dp(y);
  screen.addView(v,lp); identify(v);return v;
 }
 void identify(View v){v.setId(View.generateViewId());}
 TextView label(String value,int size,boolean bold,int x,int y,int w,int h){
  TextView t=new TextView(app);t.setText(value);t.setTextColor(Color.WHITE);
  t.setTextSize(0,dp(size));t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);
  t.setTypeface(Typeface.create("sans-serif",bold?1:0));t.setSingleLine();
  t.setShadowLayer(dp(3),0,1,0x66000000);
  return place(t,x,y,w,h);
 }
 GradientDrawable panel(int color,int border,int radius){
  GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),border);return d;
 }
 void focus(View v,Runnable action){
  v.setFocusable(true);v.setFocusableInTouchMode(true);v.setOnClickListener(b->action.run());
  v.setOnFocusChangeListener((b,f)->b.setBackground(panel(f?0x33ffffff:0,f?Color.WHITE:0,9)));
 }
 static final String[] DEFAULT_NAMES={"Cinema","Live TV","YouTube","Gaming"};
 static final int NAME_LIMIT=18;
 static String buttonName(Context context,int i){
  String text=context.getSharedPreferences("tv",0).getString("buttonName"+i,"").trim();
  return text.isEmpty()?DEFAULT_NAMES[i]:text;
 }
 static String displayName(Context c){
  String n=c.getSharedPreferences("tv",0).getString("homeName","").trim();
  return n.isEmpty()?"OnTV":n;
 }
 HomeScreen(MainActivity a){
  app=a;
  a.root=new LinearLayout(a);a.root.setBackgroundColor(0xff0b1524);a.setContentView(a.root);
  screen=new FrameLayout(a);screen.setClipChildren(false);a.root.addView(screen,new LinearLayout.LayoutParams(-1,-1));
  a.promo=new VlcVideoView(a);a.promo.commercialMode=true;a.promo.setVolume(!a.getPreferences(0).getBoolean("promoSound",true));
  a.promo.setFocusable(false);place(a.promo,0,0,960,540);
  art=place(new ImageView(a),0,0,960,540);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
  art.setImageResource(a.getResources().getIdentifier("orbital","drawable",a.getPackageName()));
  View shade=place(new View(a),0,0,450,540);
  shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0x78000000,0x42000000,0}));
  View fade=place(new View(a),0,362,960,178);
  fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0,0x29000000,0x70000000,0x99000000,0xb8000000}));
  View sky=place(new View(a),0,0,960,70);
  sky.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x60000000,0}));
  String name=displayName(a);
  Paint titlePaint=new Paint();titlePaint.setTypeface(Typeface.DEFAULT_BOLD);titlePaint.setTextSize(dp(20));
  int titleWidth=Math.max(72,Math.min(500,(int)Math.ceil(titlePaint.measureText(name)*20/dp(20))+24));
  TextView brand=label(name,20,true,25,8,titleWidth,36);
  brand.setEllipsize(android.text.TextUtils.TruncateAt.END);brand.setGravity(Gravity.CENTER);logo=brand;
  focus(logo,()->a.launch("ch.protonvpn.android"));logo.setContentDescription(name+" · Proton VPN");
  a.weatherTicker=new HomeInfoTicker(a,true);identify(a.weatherTicker);
  HomeWeatherSummary temp=new HomeWeatherSummary(a,()->a.weatherTicker.performClick());
  temp.setTextSize(0,dp(15));temp.setPadding(0,0,dp(6),0);temp.setGravity(Gravity.CENTER);
  temp.setBackgroundColor(0);weather=place(temp,727,9,84,34);
  place(new View(a),816,16,1,20).setBackgroundColor(0xccffffff);
  TextClock time=place(new TextClock(a),825,8,81,36);time.setFormat12Hour("h:mm a");time.setFormat24Hour("HH:mm");
  time.setTextColor(-1);time.setTextSize(0,dp(15));time.setGravity(Gravity.CENTER);
  ImageButton gear=place(new ImageButton(a),908,8,36,36);gear.setPadding(dp(7),dp(7),dp(7),dp(7));
  gear.setScaleType(ImageView.ScaleType.FIT_CENTER);gear.setImageDrawable(new SettingsIcon());gear.setBackgroundColor(0);
  gear.setContentDescription("Device settings · Hold OK for "+name+" settings");
  gear.setTag("home:settings");settings=gear;
  focus(gear,()->{
   try{a.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
   catch(ActivityNotFoundException|SecurityException unavailable){
    Toast.makeText(a,"Device settings unavailable",Toast.LENGTH_SHORT).show();
   }
  });
  gear.setOnLongClickListener(v->{a.settings();return true;});
  video=place(new FrameLayout(a),22,74,508,143);focus(video,a::skipPromo);video.setContentDescription("Trailer preview · OK for next clip");
  kicker=label("TRAILER PREVIEW",10,true,35,91,400,21);kicker.setLetterSpacing(.30f);
  a.promoTitle=label("ORBITAL",36,false,34,110,484,57);a.promoTitle.setTypeface(Typeface.create("sans-serif-light",0));
  a.promoTitle.setLetterSpacing(.24f);a.promoTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
  meta=label("",15,false,35,166,470,22);
  a.promoStatus=label("",13,false,35,188,478,24);a.promoStatus.setVisibility(View.GONE);

  int[][] colors={{0xff6686ff,0xff354fc9,0xff192978},{0xff31bbfa,0xff1482ed,0xff0948a8},{0xffff5358,0xffe52637,0xff9c0c1a},{0xffbc65ef,0xff883ace,0xff532188}};
  Runnable[] actions={()->a.launch("local.ondemand"),()->a.iptv("home"),()->a.launch("com.google.android.youtube.tv","com.google.android.youtube"),()->a.startActivity(new Intent(a,StreamShelfActivity.class))};
  for(int i=0;i<4;i++){
   final int k=i;Button b=place(new Button(a),112+i*188,450,172,56);apps[i]=b;
   b.setStateListAnimator(null);b.setBackgroundTintList(null);b.setPadding(dp(30),0,dp(24),0);b.setCompoundDrawablePadding(dp(8));b.setGravity(Gravity.CENTER);
   String title=buttonName(a,i);
   b.setAllCaps(false);b.setText(title);b.setTypeface(Typeface.DEFAULT_BOLD);
   b.setSingleLine();b.setEllipsize(android.text.TextUtils.TruncateAt.END);
   b.setLetterSpacing(0);b.setTextSize(0,dp(16));
   int inset=b.getPaint().measureText(title)>dp(74)?10:24;
   b.setPadding(dp(inset+4),0,dp(inset),0);
   int available=dp(172-35-8-2*inset-8);
   float natural=b.getPaint().measureText(title);
   if(natural>available)b.setTextSize(0,Math.max(dp(11),dp(16)*available/natural));
   b.setTextColor(-1);b.setLetterSpacing(0);b.setIncludeFontPadding(false);b.setFocusableInTouchMode(true);
   Drawable icon=new AppIcon(i);icon.setBounds(0,0,dp(35),dp(32));b.setCompoundDrawables(icon,null,null,null);
   GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors[i]);bg.setCornerRadius(dp(12));
   b.setBackground(bg);b.setElevation(dp(5));b.setOnClickListener(v->actions[k].run());
   b.setOnFocusChangeListener((v,f)->{if(f){last=k;video.setNextFocusDownId(v.getId());}
    bg.setStroke(dp(2),f?-1:0);lift(v,f);});
  }
  if(!a.getSharedPreferences("tv",0).getBoolean("promoEnabled",true)||!a.trailers.enabled()){kicker.setText(name.toUpperCase(Locale.ROOT));}wireFocus();if(a.active)a.weatherTicker.resume();
  apps[0].requestFocus();
 }

 void lift(View v,boolean up){
  if(!TvStyle.motion(app))return;
  float scale=up?1.055f:1f;
  v.animate().scaleX(scale).scaleY(scale).translationY(up?-dp(2):0).translationZ(up?dp(6):0)
   .setDuration(175).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
 }
 void wireFocus(){
  logo.setNextFocusRightId(weather.getId());logo.setNextFocusDownId(video.getId());
  weather.setNextFocusLeftId(logo.getId());weather.setNextFocusRightId(settings.getId());weather.setNextFocusDownId(apps[3].getId());
  settings.setNextFocusLeftId(weather.getId());settings.setNextFocusDownId(apps[3].getId());
  video.setNextFocusUpId(logo.getId());video.setNextFocusRightId(settings.getId());video.setNextFocusDownId(apps[last].getId());
  for(int i=0;i<4;i++){
   apps[i].setNextFocusUpId(i==3?settings.getId():video.getId());
   apps[i].setNextFocusLeftId(apps[Math.max(0,i-1)].getId());apps[i].setNextFocusRightId(apps[Math.min(3,i+1)].getId());
   apps[i].setOnKeyListener((v,k,e)->k==KeyEvent.KEYCODE_DPAD_DOWN);
  }
 }
 String title(String url){
  JSONObject item=app.trailers.entries.get(url);if(item==null)return "Classic commercials";
  String name=item.optString("title").replaceFirst("^['‘](.*?)['’] (?:.*)$","$1");
  return name.replaceFirst("(?i)\\s*[-–:]?\\s*(official )?(trailer|teaser).*","").trim();
 }
 void update(){
  if(app.clips.isEmpty())return;
  String url=app.clips.get(app.clip%app.clips.size());
  String name=title(url).toUpperCase(Locale.ROOT);
  kicker.setText(app.trailers.enabled()?"TRAILER PREVIEW":"RETRO REEL");
  app.promoTitle.setVisibility(View.VISIBLE);app.promoTitle.setLetterSpacing(name.length()>13?.06f:.22f);
  app.promoTitle.setTextSize(0,dp(name.length()>23?23:name.length()>13?29:36));app.promoTitle.setText(name);
  int sec=app.clipDuration(url)/1000;
  meta.setText((app.trailers.enabled()?"Movie trailer":"Classic TV")+(sec>0?"   •   "+sec/60+"m "+sec%60+"s":""));
 }
 static final class AppIcon extends Drawable {
  final int kind;final Paint p=new Paint(3);
  AppIcon(int k){kind=k;}
  public void draw(Canvas c){
   c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/60f,getBounds().height()/55f);
   p.setColor(-1);p.setStyle(Paint.Style.FILL);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(3);
   if(kind==0){
    c.drawRoundRect(5,25,55,52,5,5,p);c.save();c.rotate(-13,5,24);c.drawRoundRect(5,13,55,24,3,3,p);
    p.setColor(0xff506be4);for(int x=13;x<50;x+=12)c.drawLine(x,22,x+5,15,p);c.restore();
   }else if(kind==1){
    p.setStyle(Paint.Style.STROKE);c.drawRoundRect(4,13,56,45,7,7,p);c.drawLine(21,4,30,13,p);c.drawLine(39,4,30,13,p);c.drawLine(22,51,38,51,p);
    p.setStrokeWidth(2);for(int r:new int[]{8,13})for(int start:new int[]{-40,140})c.drawArc(30-r,29-r,30+r,29+r,start,80,false,p);
    c.drawCircle(30,28,1,p);c.drawLine(30,30,30,36,p);
   }else if(kind==2){
    c.drawRoundRect(3,10,57,47,11,11,p);p.setColor(0xffed2835);Path t=new Path();t.moveTo(25,20);t.lineTo(40,28);t.lineTo(25,37);t.close();c.drawPath(t,p);
   }else{
    Path t=new Path();t.moveTo(18,11);t.cubicTo(6,11,0,42,5,46);t.cubicTo(12,52,16,39,22,39);t.lineTo(38,39);t.cubicTo(44,39,48,52,55,46);t.cubicTo(60,42,54,11,42,11);t.close();c.drawPath(t,p);
    p.setColor(0xff902ed0);c.drawLine(13,25,23,25,p);c.drawLine(18,20,18,30,p);
    for(int d:new int[]{-5,5}){c.drawCircle(42+d,25,2,p);c.drawCircle(42,25+d,2,p);}
   }c.restore();
  }
  public void setAlpha(int a){}public void setColorFilter(ColorFilter f){}public int getOpacity(){return -3;}
 }

 static final class SettingsIcon extends Drawable {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  public void draw(Canvas c){c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);p.setColor(0xffedf0f8);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);Path gear=new Path();for(int i=0;i<32;i++){double angle=i*Math.PI/16-Math.PI/2;float r=i%4==0||i%4==3?10:8;float x=12+(float)Math.cos(angle)*r,y=12+(float)Math.sin(angle)*r;if(i==0)gear.moveTo(x,y);else gear.lineTo(x,y);}gear.close();c.drawPath(gear,p);c.drawCircle(12,12,3.3f,p);c.restore();}
  public void setAlpha(int alpha){p.setAlpha(alpha);}public void setColorFilter(ColorFilter f){p.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}






