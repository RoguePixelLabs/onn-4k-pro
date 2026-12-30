package local.pitv;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Apply the TV palette without replacing Android list, keyboard or dialog behavior. */
final class TvMenu extends AlertDialog.Builder {
 TvMenu(Context context){super(context,android.R.style.Theme_Material_Dialog_Alert);}
 @Override public AlertDialog create(){
  AlertDialog dialog=super.create();
  Window window=dialog.getWindow();
  if(window!=null){
   View decor=window.getDecorView();
   window.setBackgroundDrawable(LiveStyle.surface(decor,0xfa101a26,18,0x38ffffff));
   window.setDimAmount(.55f);
   decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
    public void onViewDetachedFromWindow(View v){}
    public void onViewAttachedToWindow(View v){
     v.removeOnAttachStateChangeListener(this);
     v.post(()->{if(dialog.isShowing())style(dialog);});
    }
   });
  }
  return dialog;
 }
 private static void style(AlertDialog d){
  ListView list=d.getListView();
  if(list!=null){
   list.setDivider(new ColorDrawable(0x14ffffff));list.setDividerHeight(1);
   list.setSelector(LiveStyle.surface(list,LiveStyle.SELECTED,11,0xffe5f0ff));
   list.setVerticalScrollBarEnabled(false);
  }
  for(int id:new int[]{-1,-2,-3}){
   Button button=d.getButton(id);
   if(button==null||button.getVisibility()!=View.VISIBLE)continue;
   button.setAllCaps(false);button.setStateListAnimator(null);
   LiveStyle.button(button);LiveStyle.control(button,button.isFocused());
  }
  TextView message=d.findViewById(android.R.id.message);
  if(message!=null)message.setTextColor(0xffdce6f2);
 }
}
