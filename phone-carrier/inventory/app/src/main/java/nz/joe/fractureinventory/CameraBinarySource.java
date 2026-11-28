package nz.joe.fractureinventory;

import androidx.camera.core.ImageProxy;
import org.json.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;

/** One actual model-input source, shared by its detected forms. No recording loop or upload. */
final class CameraBinarySource {
    final byte[] bytes;final JSONObject metadata;final String identity;
    private CameraBinarySource(byte[] raw,JSONObject description,String id){bytes=raw;metadata=description;identity=id;}
    static CameraBinarySource retain(ImageProxy image){return retain(image,null);}
    static CameraBinarySource retain(ImageProxy image,JSONObject camera){try{int size=0;for(ImageProxy.PlaneProxy plane:image.getPlanes())size+=plane.getBuffer().remaining();if(size>4*1024*1024)throw new IllegalArgumentException("Camera source exceeds bounded frame carrier");byte[] bytes=new byte[size];JSONArray planes=new JSONArray();int offset=0;for(ImageProxy.PlaneProxy plane:image.getPlanes()){ByteBuffer buffer=plane.getBuffer().duplicate();int length=buffer.remaining();buffer.get(bytes,offset,length);planes.put(new JSONObject().put("offset",offset).put("length",length).put("rowStride",plane.getRowStride()).put("pixelStride",plane.getPixelStride()));offset+=length;}android.graphics.Rect crop=image.getCropRect();JSONObject metadata=new JSONObject().put("camera",camera==null?JSONObject.NULL:camera).put("format",image.getFormat()).put("width",image.getWidth()).put("height",image.getHeight()).put("rotationDegrees",image.getImageInfo().getRotationDegrees()).put("timestampNs",image.getImageInfo().getTimestamp()).put("crop",new JSONArray(new int[]{crop.left,crop.top,crop.right,crop.bottom})).put("planes",planes).put("coverage","ONE_ACTUAL_ANALYZED_FRAME_NOT_CONTINUOUS_RECORDING");MessageDigest digest=MessageDigest.getInstance("SHA-256");digest.update(metadata.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));digest.update(bytes);StringBuilder identity=new StringBuilder();for(byte b:digest.digest())identity.append(String.format(java.util.Locale.ROOT,"%02x",b&255));metadata.put("sha256",identity.toString());return new CameraBinarySource(bytes,metadata,identity.toString());}catch(Exception e){throw new IllegalStateException("Exact camera binary source could not be retained",e);}}
    String address(){return "inventory.db#camera_sources/"+identity;}
}
