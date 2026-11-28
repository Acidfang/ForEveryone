package nz.joe.fractureinventory;
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import org.json.*;

/** Foreground device-location input. No background service or coordinate fabrication. */
final class MappingLocation implements LocationListener {
    private final Context context;private final LocationManager manager;private Location latest;private String state="NOT_STARTED";private boolean replay,replayMock;private long recordedCameraNs;interface Sink {void event(JSONObject observation);}private volatile Sink sink;void sink(Sink value){sink=value;}
    MappingLocation(Context owner){context=owner;manager=(LocationManager)owner.getSystemService(Context.LOCATION_SERVICE);}
    @android.annotation.SuppressLint("MissingPermission")
    void start(){if(replay)return;if(context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){state="PRECISE_LOCATION_PERMISSION_REQUIRED";return;}try{if(!manager.isProviderEnabled(LocationManager.GPS_PROVIDER)){state="GPS_PROVIDER_DISABLED";return;}manager.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000,0,this,Looper.getMainLooper());state="AWAITING_GNSS_FIX";}catch(Exception e){state=e.getClass().getSimpleName()+": "+e.getMessage();}}
    void stop(){manager.removeUpdates(this);state="STOPPED";}
    public synchronized void onLocationChanged(Location value){if(latest==null||value.getElapsedRealtimeNanos()>latest.getElapsedRealtimeNanos()){latest=new Location(value);state="FIX_RETURNED";Sink target=sink;if(target!=null)try{target.event(new JSONObject().put("kind","LOCATION").put("source",inspect()));}catch(JSONException ignored){}}}
    public void onProviderDisabled(String provider){state="PROVIDER_DISABLED";}public void onProviderEnabled(String provider){state="AWAITING_GNSS_FIX";}@Deprecated public void onStatusChanged(String provider,int status,Bundle extras){}
    void beginReplay(){stop();replay=true;latest=null;state="REPLAY_AWAITING_RECORDED_LOCATION";}
    void replayFrame(long camera){recordedCameraNs=camera;}
    long ageNs(long camera,long source){return replay?recordedCameraNs-source:camera-source;}
    synchronized void replayState(JSONObject source){if(!replay)return;state=source.optString("state","REPLAY_LOCATION_UNRESOLVED");replayMock=source.optBoolean("isMock",false);if(!source.has("latitude"))return;Location value=new Location(source.optString("provider","recorded"));value.setLatitude(source.optDouble("latitude"));value.setLongitude(source.optDouble("longitude"));value.setElapsedRealtimeNanos(source.optLong("elapsedRealtimeNs"));value.setTime(source.optLong("utcMilliseconds"));if(!source.isNull("horizontalAccuracyMetres"))value.setAccuracy((float)source.optDouble("horizontalAccuracyMetres"));if(!source.isNull("altitudeEllipsoidMetres"))value.setAltitude(source.optDouble("altitudeEllipsoidMetres"));latest=value;}
    boolean isMock(Location value){return replay?replayMock:value.isFromMockProvider();}
    synchronized Location fix(){return latest==null?null:new Location(latest);}
    synchronized JSONObject inspect(){JSONObject result=new JSONObject();try{result.put("state",state).put("inputMode",replay?"RECORDED_LOCATION_TRACK":"LIVE_GNSS");if(latest!=null){result.put("provider",latest.getProvider()).put("latitude",latest.getLatitude()).put("longitude",latest.getLongitude()).put("elapsedRealtimeNs",Long.toString(latest.getElapsedRealtimeNanos())).put("utcMilliseconds",latest.getTime()).put("ageNs",SystemClock.elapsedRealtimeNanos()-latest.getElapsedRealtimeNanos()).put("horizontalAccuracyMetres",latest.hasAccuracy()?latest.getAccuracy():JSONObject.NULL).put("altitudeEllipsoidMetres",latest.hasAltitude()?latest.getAltitude():JSONObject.NULL).put("isMock",isMock(latest));if(Build.VERSION.SDK_INT>=26)result.put("verticalAccuracyMetres",latest.hasVerticalAccuracy()?latest.getVerticalAccuracyMeters():JSONObject.NULL);}}catch(JSONException ignored){}return result;}
}
