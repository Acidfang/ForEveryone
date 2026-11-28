package nz.joe.fractureinventory;
import android.graphics.Rect;
import android.media.Image;
import androidx.camera.core.*;
import java.nio.ByteBuffer;

/** Borrowed ARCore camera image bound to the existing camera-input contract. */
@android.annotation.SuppressLint("RestrictedApi") // Required types in CameraX's public ImageInfo interface.
@androidx.annotation.OptIn(markerClass=androidx.camera.core.ExperimentalGetImage.class)
final class ArCameraInput implements ImageProxy {
    private final Image image;private Rect crop;
    ArCameraInput(Image input){image=input;crop=new Rect(input.getCropRect());}
    public void close(){image.close();}
    public Rect getCropRect(){return new Rect(crop);}
    public void setCropRect(Rect value){crop=value==null?new Rect(0,0,getWidth(),getHeight()):new Rect(value);}
    public int getFormat(){return image.getFormat();}public int getWidth(){return image.getWidth();}public int getHeight(){return image.getHeight();}
    public Image getImage(){return image;}
    public PlaneProxy[] getPlanes(){Image.Plane[] planes=image.getPlanes();PlaneProxy[] result=new PlaneProxy[planes.length];for(int i=0;i<planes.length;i++){Image.Plane plane=planes[i];result[i]=new PlaneProxy(){public int getRowStride(){return plane.getRowStride();}public int getPixelStride(){return plane.getPixelStride();}public ByteBuffer getBuffer(){return plane.getBuffer().duplicate();}};}return result;}
    public ImageInfo getImageInfo(){return new ImageInfo(){public androidx.camera.core.impl.TagBundle getTagBundle(){return androidx.camera.core.impl.TagBundle.emptyBundle();}public long getTimestamp(){return image.getTimestamp();}public int getRotationDegrees(){return 0;}public void populateExifData(androidx.camera.core.impl.utils.ExifData.Builder builder){throw new UnsupportedOperationException("Exif output is not bound for an AR camera input");}};}
}
