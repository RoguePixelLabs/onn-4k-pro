package local.pitv;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.Intent;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Local TV artwork and shortcuts. Artemis owns pairing, credentials and streaming. */
public final class StreamShelfActivity extends Activity {
    private static final String CLIENT = "com.limelight.noir";
    private static final String[] ITEMS = {"Game 1","Game 2","Game 3","Steam Big Picture","Virtual Desktop","Desktop","Artemis"};
    private static final String[] LABELS = {"SHORTCUT 1","SHORTCUT 2","SHORTCUT 3","GAME LIBRARY","VIRTUAL DISPLAY","PC DISPLAY","STREAMING CLIENT"};
    private static final String[] NOTES = {"Open the first game on your PC.","Open the second game on your PC.","Open the third game on your PC.","Browse your Steam games with a controller.","Stream a separate Windows screen.","Stream your main Windows screen.","Open the full library and streaming settings."};
    private int choice;
    private int res(String name){return getResources().getIdentifier(name,"drawable",getPackageName());}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xff04070b);setContentView(root);
        choice=state==null?getPreferences(0).getInt("choice",0):state.getInt("choice");
        root.post(()->{
            if(isFinishing()||isDestroyed())return;
            float scale=Math.min(root.getWidth()/960f,root.getHeight()/540f);
            GamingShelf shelf=new GamingShelf(this,scale,choice,ITEMS,LABELS,NOTES,new GamingShelf.Items(){
                public android.graphics.drawable.Drawable artwork(int i,boolean cover){
                    int card=res("title_card_"+i);
                    if(card==0)return placeholder(i,cover);
                    if(cover)return getDrawable(card);
                    if(i==3 || i==6)return brandBackground(i);
                    int wall=res("title_wall_"+i);
                    if(wall==0)return placeholder(i,false);
                    if(i<3)return getDrawable(wall);
                    BitmapFactory.Options opts=new BitmapFactory.Options();
                    opts.inSampleSize=2;
                    return new BitmapDrawable(getResources(),BitmapFactory.decodeResource(getResources(),wall,opts));
                }
                public void select(int i){choice=i;}
                public void launch(int i){open(i);}
            });
            root.addView(shelf,new FrameLayout.LayoutParams(Math.round(scale*960),Math.round(scale*540),Gravity.CENTER));
        });
    }
    private Drawable placeholder(int i,boolean cover){
        int[] colors={0xff2b59a3,0xff985239,0xff207a72,0xff235480,0xff634997,0xff176787,0xff984576};
        Bitmap tile=Bitmap.createBitmap(512,320,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(tile);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0,0,512,320,colors[i],0xff0b1323,Shader.TileMode.CLAMP));
        canvas.drawRect(0,0,512,320,p);
        if(cover){
            p.setShader(null);p.setColor(Color.WHITE);p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(40);
            canvas.drawText(ITEMS[i],256,174,p);
        }
        return new BitmapDrawable(getResources(),tile);
    }
    private Drawable brandBackground(int index){
        Bitmap icon=BitmapFactory.decodeResource(getResources(),res("title_card_"+index));
        return new Drawable(){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas c){
                Rect b=getBounds();
                float w=b.width(),h=b.height();
                if(index==3){
                    // Extend the Steam cover's edge colors across the widescreen panel.
                    BitmapShader shader=new BitmapShader(icon,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    Matrix matrix=new Matrix();
                    float scale=h*1.18f/icon.getHeight();
                    matrix.setScale(scale,scale);
                    matrix.postTranslate(b.left+w*.74f-icon.getWidth()*scale/2,b.top-h*.09f);
                    shader.setLocalMatrix(matrix);
                    paint.setShader(shader);
                    c.drawRect(b,paint);
                }else{
                    float x=b.left+w*.74f,y=b.top+h*.36f,r=h*.48f;
                    paint.setShader(new RadialGradient(x,y,w*.6f,0xff657185,0xff111723,Shader.TileMode.CLAMP));
                    c.drawRect(b,paint);
                    paint.setShader(null);
                    c.drawBitmap(icon,null,new RectF(x-r,y-r,x+r,y+r),paint);
                }
            }
            @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
            @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
    }
    private void open(int id){
        try{
            String pc=getSharedPreferences("game",0).getString("host","");
            if(id<ITEMS.length-1 && !pc.isEmpty()){
                Intent shortcut=new Intent(Intent.ACTION_MAIN)
                    .setClassName(CLIENT,"com.limelight.ShortcutTrampoline")
                    .putExtra("Name",pc).putExtra("AppName",ITEMS[id]);
                startActivity(shortcut);return;
            }
            Intent all=getPackageManager().getLeanbackLaunchIntentForPackage(CLIENT);
            if(all==null)all=getPackageManager().getLaunchIntentForPackage(CLIENT);
            if(all!=null){all.setFlags(0);startActivity(all);return;}
        }catch(android.content.ActivityNotFoundException | SecurityException ignored){}
        Toast.makeText(this,"Artemis unavailable. Check the installed app.",Toast.LENGTH_LONG).show();
    }
    @Override protected void onSaveInstanceState(Bundle b){b.putInt("choice",choice);super.onSaveInstanceState(b);}
    @Override protected void onPause(){
        
        getPreferences(0).edit().putInt("choice",choice).apply();
        super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();
        RemoteButtonsService.reportVisibleApp(getPackageName());


    }
}

