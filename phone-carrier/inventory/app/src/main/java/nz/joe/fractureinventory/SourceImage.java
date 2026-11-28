package nz.joe.fractureinventory;
import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** One bounded local image-source decoder shared by sizing and spark review. */
final class SourceImage {
    final Bitmap bitmap;final String sha256;
    SourceImage(Bitmap image,String hash){bitmap=image;sha256=hash;}
    static SourceImage read(Context context,Uri uri)throws Exception{byte[] raw=null;try(InputStream input=context.getContentResolver().openInputStream(uri);ByteArrayOutputStream bytes=new ByteArrayOutputStream()){if(input==null)throw new IOException("Source unavailable");byte[] block=new byte[65536];try{int n;while((n=input.read(block))!=-1){if(bytes.size()+n>16*1024*1024)throw new IOException("Source image exceeds 16 MB");bytes.write(block,0,n);}}finally{Arrays.fill(block,(byte)0);}raw=bytes.toByteArray();StringBuilder hash=new StringBuilder();for(byte value:MessageDigest.getInstance("SHA-256").digest(raw))hash.append(String.format(Locale.ROOT,"%02x",value&255));BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,bounds);if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IOException("Unsupported image");BitmapFactory.Options options=new BitmapFactory.Options();int sample=1;while(Math.max(bounds.outWidth,bounds.outHeight)/sample>1600)sample*=2;options.inSampleSize=sample;Bitmap image=BitmapFactory.decodeByteArray(raw,0,raw.length,options);if(image==null)throw new IOException("Decode failed");return new SourceImage(image,hash.toString());}finally{if(raw!=null)Arrays.fill(raw,(byte)0);}}
}
