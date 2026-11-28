package nz.joe.fractureinventory;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public final class ReferenceMeasureActivity extends ComponentActivity {
    private ImageMeasure view;private EditText known;private TextView status;private Bitmap image;private String identity,source;private boolean alive=true;private final ExecutorService worker=Executors.newSingleThreadExecutor();
    @Override public void onCreate(Bundle state){super.onCreate(state);source=getIntent().getStringExtra("uri");LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(20,30,20,20);root.setBackgroundColor(Color.rgb(7,14,23));setContentView(root);root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(20,30+insets.getSystemWindowInsetTop(),20,20+insets.getSystemWindowInsetBottom());return insets;});
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setText("Loading reference image locally…");root.addView(status);known=new EditText(this);known.setTextColor(Color.WHITE);known.setHintTextColor(Color.LTGRAY);known.setHint("Known reference length in mm");known.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);if(state!=null)known.setText(state.getString("known",""));root.addView(known);
        view=new ImageMeasure();if(state!=null)view.points=state.getFloatArray("points");root.addView(view,new LinearLayout.LayoutParams(-1,0,1));Button clear=new Button(this);clear.setText("Clear endpoints");clear.setOnClickListener(v->{view.points=null;view.invalidate();instructions();});root.addView(clear);Button use=new Button(this);use.setText("Use this reference-size estimate");use.setOnClickListener(v->accept());root.addView(use);
        worker.execute(()->{try{SourceImage input=SourceImage.read(this,Uri.parse(source));identity=input.sha256;Bitmap decoded=input.bitmap;runOnUiThread(()->{if(!alive){decoded.recycle();return;}image=decoded;view.invalidate();instructions();});}catch(Exception e){runOnUiThread(()->{if(alive)status.setText("Could not read this image. Choose a smaller JPG or PNG reference.");});}});

    }
    private void instructions(){int count=view.points==null?0:view.points.length/2;status.setText(count<2?"Tap two endpoints of the known-size reference.":count<4?"Now tap two endpoints of the part to size.":"Four endpoints selected. Enter the known reference length. Estimate assumes both spans are in the same plane; perspective can distort it.");}
    private void accept(){try{if(image==null||view.points==null||view.points.length!=8)throw new IllegalArgumentException("Select all four endpoints first.");double length=Double.parseDouble(known.getText().toString());float[] p=view.points;double rp=Math.hypot(p[2]-p[0],p[3]-p[1]),tp=Math.hypot(p[6]-p[4],p[7]-p[5]);double mm=ReferenceSizing.estimateMm(length,rp,tp);JSONArray endpoints=new JSONArray();for(float point:p)endpoints.put(point);JSONObject result=new JSONObject().put("state","ESTIMATED_FROM_KNOWN_REFERENCE").put("unit","mm").put("estimatedLength",mm).put("knownReferenceMm",length).put("referencePixels",rp).put("partPixels",tp).put("sourceUri",source).put("sourceSha256",identity).put("decodedWidth",image.getWidth()).put("decodedHeight",image.getHeight()).put("endpoints",endpoints).put("operation","knownReferenceMm * partPixels / referencePixels").put("boundary","User-selected spans; same-plane and perspective assumptions remain unverified. Not a certified measurement.");setResult(Activity.RESULT_OK,new Intent().putExtra("size",result.toString()));finish();}catch(Exception e){Toast.makeText(this,e.getMessage()==null?"Reference estimate unavailable":e.getMessage(),Toast.LENGTH_LONG).show();}}
    @Override protected void onSaveInstanceState(Bundle out){out.putString("known",known.getText().toString());out.putFloatArray("points",view.points);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){alive=false;worker.shutdown();if(image!=null)image.recycle();super.onDestroy();}
    private final class ImageMeasure extends View {
        float[] points;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final RectF bounds=new RectF();private float scale;
        ImageMeasure(){super(ReferenceMeasureActivity.this);setContentDescription("Reference image: select reference endpoints, then part endpoints");}
        @Override protected void onDraw(Canvas c){super.onDraw(c);if(image==null)return;scale=Math.min((float)getWidth()/image.getWidth(),(float)getHeight()/image.getHeight());float w=image.getWidth()*scale,h=image.getHeight()*scale;bounds.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);c.drawBitmap(image,null,bounds,paint);if(points==null)return;paint.setStrokeWidth(4);paint.setTextSize(28);for(int i=0;i<points.length;i+=2){paint.setColor(i<4?Color.CYAN:Color.rgb(255,190,100));float x=bounds.left+points[i]*scale,y=bounds.top+points[i+1]*scale;c.drawCircle(x,y,8,paint);c.drawText(Integer.toString(i/2+1),x+10,y-10,paint);if(i%4==2)c.drawLine(bounds.left+points[i-2]*scale,bounds.top+points[i-1]*scale,x,y,paint);}}
        @Override public boolean onTouchEvent(MotionEvent event){if(event.getAction()!=MotionEvent.ACTION_UP)return true;if(image==null||scale<=0||!bounds.contains(event.getX(),event.getY()))return true;int old=points==null?0:points.length;if(old==8)old=0;float[] next=new float[old+2];if(old>0)System.arraycopy(points,0,next,0,old);next[old]=(event.getX()-bounds.left)/scale;next[old+1]=(event.getY()-bounds.top)/scale;points=next;performClick();invalidate();instructions();return true;}
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
