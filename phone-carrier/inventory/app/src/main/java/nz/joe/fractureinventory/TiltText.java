package nz.joe.fractureinventory;

import android.content.Context;
import android.graphics.Canvas;
import android.text.Layout;
import android.text.StaticLayout;
import android.widget.TextView;

/** Turns text inside its unchanged, accessible native control bounds. */
@android.annotation.SuppressLint("AppCompatCustomView") // Uses the app's native Material theme; no AppCompat activity.
class TiltText extends TextView {
    private int turn;
    TiltText(Context context){super(context);}
    void angle(int value){if(turn!=value){turn=value;invalidate();}}
    static void drawText(TextView view,Canvas canvas,int angle){
        if(view.getWidth()==0||view.getHeight()==0)return;
        int width=Math.max(1,(angle%180==0?view.getWidth():view.getHeight())-view.getPaddingLeft()-view.getPaddingRight());
        view.getPaint().setColor(view.getCurrentTextColor());
        StaticLayout layout=StaticLayout.Builder.obtain(view.getText(),0,view.length(),view.getPaint(),width).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
        canvas.save();canvas.translate(view.getWidth()/2f,view.getHeight()/2f);canvas.rotate(angle);canvas.translate(-width/2f,-layout.getHeight()/2f);layout.draw(canvas);canvas.restore();
    }
    @Override protected void onDraw(Canvas canvas){if(turn==0)super.onDraw(canvas);else drawText(this,canvas,turn);}
}

@android.annotation.SuppressLint("AppCompatCustomView") // Native button keeps the existing activity/theme contract.
class TiltButton extends android.widget.Button {
    private int turn;
    TiltButton(Context context){super(context);setAllCaps(false);}
    void angle(int value){if(turn!=value){turn=value;invalidate();}}
    @Override protected void onDraw(Canvas canvas){if(turn==0)super.onDraw(canvas);else TiltText.drawText(this,canvas,turn);}
}
