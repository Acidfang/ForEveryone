package nz.joe.fractureinventory;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.MotionEvent;
import android.graphics.RectF;
import androidx.camera.core.ImageProxy;
import androidx.camera.view.transform.ImageProxyTransformFactory;
import androidx.camera.view.transform.OutputTransform;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Temporary 2D luminance-edge derivation. No object identity or depth is inferred. */
@androidx.annotation.OptIn(markerClass=androidx.camera.view.TransformExperimental.class)
final class CameraWireframe extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float[] lines=new float[0];
    private long lastDescription;
    private boolean gpuDrawing;void gpuDrawing(boolean value){gpuDrawing=value;}
    private int turn;private int changedPixels,changedBits,samples;private long lastDrawNs;private int drawnShapes,drawnSegments;
    private java.util.List<SceneObjects.Shape> objects=java.util.Collections.emptyList();
    interface Selection {void accept(SceneObjects.Shape shape);}
    interface Zoom {void scale(float value);}
    private android.view.ScaleGestureDetector zoom;private boolean pinched;
    void setZoom(Zoom callback){zoom=new android.view.ScaleGestureDetector(getContext(),new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(android.view.ScaleGestureDetector detector){callback.scale(detector.getScaleFactor());return true;}});}
    private Selection selection;private long objectsAt;private boolean held;
    void setSelection(Selection callback){selection=callback;setClickable(true);}
    void objects(java.util.List<SceneObjects.Shape> next){objects=next;objectsAt=android.os.SystemClock.elapsedRealtime();invalidate();}
    org.json.JSONObject inspect(){org.json.JSONObject state=new org.json.JSONObject();try{org.json.JSONArray forms=new org.json.JSONArray();for(SceneObjects.Shape shape:objects)forms.put(new org.json.JSONObject().put("id",shape.entityId).put("displayState",shape.displayState).put("locatedMatch",shape.locatedMatch).put("label",shape.label).put("confidence",shape.score).put("bounds",new org.json.JSONArray(new float[]{shape.rect.left,shape.rect.top,shape.rect.right,shape.rect.bottom})));state.put("width",getWidth()).put("height",getHeight()).put("lastDrawNs",lastDrawNs).put("drawnSegments",drawnSegments).put("drawnShapes",drawnShapes).put("textAngle",turn).put("luminanceSamples",samples).put("changedLuminanceBytes",changedPixels).put("changedLuminanceBits",changedBits).put("forms",forms);}catch(org.json.JSONException ignored){}return state;}
    void angle(int value){if(turn!=value){turn=value;invalidate();}}
    @Override public boolean onTouchEvent(MotionEvent event){if(zoom!=null)zoom.onTouchEvent(event);if(event.getActionMasked()==MotionEvent.ACTION_DOWN){held=false;pinched=false;}if(event.getPointerCount()>1)pinched=true;if(pinched)return true;if(event.getAction()==MotionEvent.ACTION_UP&&held)return true;if(android.os.SystemClock.elapsedRealtime()-objectsAt>1500)objects=java.util.Collections.emptyList();if(event.getAction()==MotionEvent.ACTION_UP){SceneObjects.Shape selected=null;for(SceneObjects.Shape shape:objects)if(shape.rect.contains(event.getX(),event.getY())&&(selected==null||shape.rect.width()*shape.rect.height()<selected.rect.width()*selected.rect.height()))selected=shape;if(selected!=null&&selection!=null){performClick();selection.accept(selected);return true;}}return super.onTouchEvent(event);}
    @Override public boolean performLongClick(){held=true;return super.performLongClick();}
    @Override public boolean performClick(){return super.performClick();}
    CameraWireframe(Context context){super(context);ink.setColor(0xff58ffd1);ink.setStrokeWidth(getResources().getDisplayMetrics().density);setClickable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
    static final class Edges {final float[] lines;final OutputTransform source;final long timestamp;final int changedPixels,changedBits,samples;Edges(float[] points,OutputTransform transform,long moment,int changed,int bits,int coverage){lines=points;source=transform;timestamp=moment;changedPixels=changed;changedBits=bits;samples=coverage;}}
    static final class Extractor {
        RetainedGeometry.Bounds lastBounds;private byte[] structuralGray=new byte[0];private boolean gradientsStale;private long structuralMoment,reusedBounds,rebuiltBounds;private RetainedGeometry.Photometric photometric;
        org.json.JSONObject inspect(){org.json.JSONObject out=new org.json.JSONObject();try{out.put("structuralSourceMomentNs",Long.toString(structuralMoment)).put("reusedBounds",reusedBounds).put("rebuiltBounds",rebuiltBounds).put("photometricEquivalent",photometric!=null&&photometric.equivalent).put("equivalenceMeaning","GLOBAL_AFFINE_LUMINANCE_EQUIVALENCE_AT_6_CODE_VALUES; ILLUMINATION_CAUSE_NOT_PROVEN");if(photometric!=null)out.put("gain",Double.isFinite(photometric.gain)?photometric.gain:org.json.JSONObject.NULL).put("bias",Double.isFinite(photometric.bias)?photometric.bias:org.json.JSONObject.NULL).put("maxResidual",Double.isFinite(photometric.maxResidual)?photometric.maxResidual:org.json.JSONObject.NULL);}catch(org.json.JSONException ignored){}return out;}
        private int width,height;private byte[] gray=new byte[0];private short[] gx=new short[0],gy=new short[0];private boolean[] dirty=new boolean[0];
        Edges derive(ImageProxy frame){
            int w=frame.getWidth(),h=frame.getHeight();boolean first=w!=width||h!=height;if(first){width=w;height=h;gray=new byte[w*h];gx=new short[w*h];gy=new short[w*h];dirty=new boolean[w*h];}
            Arrays.fill(dirty,first);ImageProxy.PlaneProxy plane=frame.getPlanes()[0];ByteBuffer y=plane.getBuffer().duplicate();int base=y.position(),stride=plane.getRowStride(),pixel=plane.getPixelStride(),changed=0,bits=0;photometric=first?null:RetainedGeometry.photometric(structuralGray,y,base,stride,pixel,w,h);boolean reuse=photometric!=null&&photometric.equivalent&&lastBounds!=null;
            // Consume every addressed luminance byte, respecting native row/pixel strides.
            // Retain one current grid; only changed samples invalidate their dependent gradients.
            for(int row=0;row<h;row++)for(int col=0;col<w;col++){int at=row*w+col;byte value=y.get(base+row*stride+col*pixel);int xor=(gray[at]^value)&255;if(first||xor!=0){changed++;bits+=Integer.bitCount(xor);gray[at]=value;if(col>0)dirty[at-1]=true;if(col<w-1)dirty[at+1]=true;if(row>0)dirty[at-w]=true;if(row<h-1)dirty[at+w]=true;}}
            if(!reuse&&gradientsStale)Arrays.fill(dirty,true);if(!reuse)for(int row=1;row<h-1;row++)for(int col=1;col<w-1;col++){int at=row*w+col;if(dirty[at]){gx[at]=(short)((gray[at+1]&255)-(gray[at-1]&255));gy[at]=(short)((gray[at+w]&255)-(gray[at-w]&255));}}
            RetainedGeometry.Bounds bounds=reuse?lastBounds:RetainedGeometry.adjacencyBounds(gx,gy,w,h);if(reuse){reusedBounds++;gradientsStale=true;}else{gradientsStale=false;rebuiltBounds++;structuralGray=gray.clone();structuralMoment=frame.getImageInfo().getTimestamp();}
            float[] points=bounds.coordinates.clone();int count=points.length;
            lastBounds=bounds;
            android.graphics.Rect crop=frame.getCropRect();for(int i=0;i<count;i+=2){points[i]-=crop.left;points[i+1]-=crop.top;}
            ImageProxyTransformFactory factory=new ImageProxyTransformFactory();factory.setUsingCropRect(true);factory.setUsingRotationDegrees(false);
            return new Edges(Arrays.copyOf(points,count),factory.getOutputTransform(frame),frame.getImageInfo().getTimestamp(),first?-1:changed,first?-1:bits,w*h);
        }
        void clear(){gray=new byte[0];gx=new short[0];gy=new short[0];dirty=new boolean[0];width=height=0;structuralGray=new byte[0];lastBounds=null;structuralMoment=0;}
    }
    void accept(float[] points,long moment,int changed,int bits,int coverage){changedPixels=changed;changedBits=bits;samples=coverage;lines=points;long now=android.os.SystemClock.elapsedRealtime();if(now-lastDescription>1000){setContentDescription("ALPHA 2D live wireframe: "+points.length/4+" observed edge segments; frame "+moment+" nanoseconds; depth unresolved");lastDescription=now;}invalidate();}
    void clear(){lines=new float[0];objects=java.util.Collections.emptyList();setContentDescription("Wireframe paused; no current camera frame");invalidate();}
    float[] colours(float[] points){float[] rgb=new float[points.length/4*3];boolean fresh=android.os.SystemClock.elapsedRealtime()-objectsAt<=1500;for(int i=0;i<points.length;i+=4){boolean matched=false;if(fresh)for(SceneObjects.Shape shape:objects)if(shape.locatedMatch&&shape.rect.contains(points[i],points[i+1])&&shape.rect.contains(points[i+2],points[i+3])){matched=true;break;}int at=i/4*3;rgb[at]=matched?.8f:.345f;rgb[at+1]=matched?.4f:1;rgb[at+2]=matched?1:.82f;}return rgb;}
    @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);if(android.os.SystemClock.elapsedRealtime()-objectsAt>1500)objects=java.util.Collections.emptyList();lastDrawNs=android.os.SystemClock.elapsedRealtimeNanos();drawnSegments=lines.length/4;drawnShapes=objects.size();ink.setStyle(Paint.Style.STROKE);if(!gpuDrawing)canvas.drawLines(lines,ink);ink.setStrokeWidth(2*getResources().getDisplayMetrics().density);if(!gpuDrawing)for(int i=0;i<lines.length;i+=4)if(lines[i]!=lines[i+2]||lines[i+1]!=lines[i+3])canvas.drawPoint((lines[i]+lines[i+2])*.5f,(lines[i+1]+lines[i+3])*.5f,ink);ink.setStrokeWidth(getResources().getDisplayMetrics().density);for(SceneObjects.Shape shape:objects){RectF rect=shape.rect;canvas.save();float x=Math.max(0,Math.min(getWidth(),rect.centerX())),y=Math.max(30,Math.min(getHeight()-30,rect.top+30));canvas.translate(x,y);canvas.rotate(turn);ink.setStyle(Paint.Style.FILL);ink.setTextSize(16*getResources().getDisplayMetrics().scaledDensity);ink.setTextAlign(Paint.Align.CENTER);ink.setColor(shape.locatedMatch?0xffcc66ff:shape.displayState.equals("CONFIRMED")?0xff7daeff:shape.displayState.equals("DETAIL_CHANGED_RECHECK")?0xffffb44d:0xff58ffd1);canvas.drawText(shape.shortId(),0,0,ink);ink.setColor(0xff58ffd1);ink.setStyle(Paint.Style.STROKE);canvas.restore();}}
}
