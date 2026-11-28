package nz.joe.fractureinventory;
import android.app.Activity;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
/** One native navigation binding; capture ownership remains with the recording activity. */
final class AppNavigation {
 static final String[] MODES={"ITEM","ENVIRONMENT","PATH","CANDIDATES","MODELS","INVENTORY"};
 static int dp(Activity a,float value){return (int)(value*a.getResources().getDisplayMetrics().density+.5f);}
 static void go(Activity a,String mode){a.startActivity(new Intent(a,InventoryActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("navigation",mode));}
 static void next(Activity a,String mode,int direction){int at=-1;for(int i=0;i<MODES.length;i++)if(MODES[i].equals(mode))at=i;int next=at<0?(direction>0?0:MODES.length-1):Math.floorMod(at+direction,MODES.length);go(a,MODES[next]);}
 static GradientDrawable surface(int colour,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(colour);d.setCornerRadius(22);if(stroke!=0)d.setStroke(1,stroke);return d;}
 static TiltButton action(Activity a,String name,Runnable run){TiltButton button=new TiltButton(a);button.setText(name);button.setTextSize(12);button.setTextColor(0xffdcebf6);button.setMinHeight(dp(a,44));button.setMinimumHeight(dp(a,44));button.setPadding(dp(a,12),0,dp(a,12),0);button.setBackground(surface(0xff172431,0xff2b4354));button.setOnClickListener(v->run.run());return button;}
 static LinearLayout header(Activity a,String title){LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(a,14),dp(a,10),dp(a,14),dp(a,8));TiltText text=new TiltText(a);text.setText(title);text.setTextSize(20);text.setTextColor(0xffe2f0f8);row.addView(text,new LinearLayout.LayoutParams(0,dp(a,48),1));row.addView(action(a,"Main menu",()->go(a,"MENU")));return row;}
 static void fullscreen(Activity a){if(android.os.Build.VERSION.SDK_INT>=30){a.getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());a.getWindow().getInsetsController().setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}else a.getWindow().getDecorView().setSystemUiVisibility(5894);}
 static void rotate(View view,int angle){if(view instanceof TiltText)((TiltText)view).angle(angle);if(view instanceof TiltButton)((TiltButton)view).angle(angle);if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)rotate(((ViewGroup)view).getChildAt(i),angle);}
 static final class Swipe {float x,y;long start;boolean eligible;int direction(MotionEvent e,Activity a,boolean restrictModel){if(e.getActionMasked()==MotionEvent.ACTION_DOWN){x=e.getX();y=e.getY();start=e.getEventTime();int width=a.getWindow().getDecorView().getWidth();eligible=!restrictModel||x<dp(a,28)||x>width-dp(a,28)||y<dp(a,110);}if(e.getPointerCount()>1)eligible=false;if(e.getActionMasked()!=MotionEvent.ACTION_UP||!eligible)return 0;float dx=e.getX()-x,dy=e.getY()-y;if(e.getEventTime()-start>800||Math.abs(dx)<dp(a,85)||Math.abs(dx)<Math.abs(dy)*1.6)return 0;eligible=false;return dx<0?1:-1;}}
}
