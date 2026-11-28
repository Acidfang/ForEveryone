package nz.joe.fractureinventory;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.webkit.*;
import android.view.MotionEvent;
import org.json.*;

/** Android external display binding for the packaged canonical GPU function. */
@SuppressLint("SetJavaScriptEnabled")
final class FrontierDots extends WebView {
    private double metresPerPixel=Double.NaN;private String metricSource;private String metricUnits="m";private float[] colours;void colours(float[] values){colours=values;}void metric(double scale,String source,String units){metric(scale,source);metricUnits=units;}void metric(double scale,String source){metresPerPixel=scale;metricSource=source;}
    private boolean ready,evaluating;private JSONObject pendingFrame;private JSONObject returned=new JSONObject();
    FrontierDots(Context context){super(context);setBackgroundColor(Color.TRANSPARENT);getSettings().setJavaScriptEnabled(true);getSettings().setAllowFileAccess(false);getSettings().setAllowContentAccess(false);getSettings().setBlockNetworkLoads(true);addJavascriptInterface(new Object(){@JavascriptInterface public void returned(String value){post(()->{try{returned=new JSONObject(value);boolean before=ready;if("READY".equals(returned.optString("status"))||"DRAWN".equals(returned.optString("status")))ready=true;if(!before&&ready&&pendingFrame!=null){JSONObject next=pendingFrame;pendingFrame=null;submit(next);}}catch(JSONException ignored){}});}},"AndroidDots");loadUrl("file:///android_asset/frontier-camera.html");setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    JSONObject inspect(){return returned;}
    boolean isDrawing(){return "DRAWN".equals(returned.optString("status"));}
    void accept(float[] vectors,int width,int height,long timestamp,int epoch){acceptGraph(vectors,width,height,timestamp,epoch,Integer.MAX_VALUE,new JSONArray(),"CameraWireframe.Extractor/native-Y-buffer");}
    void acceptGraph(float[] vectors,int width,int height,long timestamp,int epoch,int pointStart,JSONArray ids,String source){acceptGraph(vectors,width,height,timestamp,epoch,pointStart,ids,source,null);}
    void acceptGraph(float[] vectors,int width,int height,long timestamp,int epoch,int pointStart,JSONArray ids,String source,float[] opacity){acceptGraph(vectors,width,height,timestamp,epoch,pointStart,ids,source,opacity,null);}
    void acceptGraph(float[] vectors,int width,int height,long timestamp,int epoch,int pointStart,JSONArray ids,String source,float[] opacity,JSONArray primitiveIds){if(width<1||height<1)return;try{java.nio.ByteBuffer packed=java.nio.ByteBuffer.allocate(vectors.length*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);for(float value:vectors)packed.putFloat(value);JSONObject frame=new JSONObject().put("owner","camera-analysis/"+epoch).put("source",source).put("pointStart",pointStart).put("pointIds",ids).put("moment",Long.toString(timestamp)).put("width",width).put("height",height).put("packedVectors",android.util.Base64.encodeToString(packed.array(),android.util.Base64.NO_WRAP));if(Double.isFinite(metresPerPixel)&&metresPerPixel>0)frame.put("metresPerPixel",metresPerPixel).put("metricSource",metricSource);if(colours!=null){java.nio.ByteBuffer rgb=java.nio.ByteBuffer.allocate(colours.length*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);for(float value:colours)rgb.putFloat(value);frame.put("colours",android.util.Base64.encodeToString(rgb.array(),android.util.Base64.NO_WRAP));}frame.put("metricUnits",metricUnits);if(primitiveIds!=null)frame.put("primitiveIds",primitiveIds);if(opacity!=null){java.nio.ByteBuffer alpha=java.nio.ByteBuffer.allocate(opacity.length*4).order(java.nio.ByteOrder.LITTLE_ENDIAN);for(float value:opacity)alpha.putFloat(value);frame.put("opacity",android.util.Base64.encodeToString(alpha.array(),android.util.Base64.NO_WRAP));}submit(frame);}catch(JSONException ignored){}}
    private void submit(JSONObject frame){if(!ready||evaluating){pendingFrame=frame;return;}evaluating=true;evaluateJavascript("acceptCameraVectors("+frame+")",ignored->{evaluating=false;JSONObject next=pendingFrame;pendingFrame=null;if(next!=null)submit(next);});}
    void clear(){pendingFrame=null;evaluateJavascript("if(G){G.gl.clear(G.gl.COLOR_BUFFER_BIT);G.current=null;}cancelAnimationFrame(animation);",null);}
    @Override public boolean onTouchEvent(MotionEvent event){return false;}
}
