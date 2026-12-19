package com.burk.local;

import android.content.Context;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.util.ArrayList;

final class MediaInput {
  static final int MAX_EDGE=448;
  static final long MAX_PIXELS=100_000_000L;
  private static Bitmap photo(Context c, Uri uri) throws IOException {
    if(Build.VERSION.SDK_INT>=28) {
      return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(dec,info,source)->{
        int w=info.getSize().getWidth(),h=info.getSize().getHeight();
        if((long)w*h>MAX_PIXELS)throw new IllegalArgumentException("Görsel boyutları çok büyük.");
        float scale=Math.min(1,MAX_EDGE/(float)Math.max(w,h));
        dec.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
        dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
      });
    }
    BitmapFactory.Options opts=new BitmapFactory.Options(); opts.inJustDecodeBounds=true;
    try(InputStream s=c.getContentResolver().openInputStream(uri)){if(s==null)throw new IOException("Fotoğraf açılamadı.");BitmapFactory.decodeStream(s,null,opts);}
    if(opts.outWidth<=0||opts.outHeight<=0||(long)opts.outWidth*opts.outHeight>MAX_PIXELS)throw new IOException("Görsel biçimi ya da boyutu desteklenmiyor.");
    int size=1;while(Math.max(opts.outWidth,opts.outHeight)/size>MAX_EDGE*2)size*=2;
    opts.inJustDecodeBounds=false;opts.inSampleSize=size;
    try(InputStream s=c.getContentResolver().openInputStream(uri)){
      if(s==null)throw new IOException("Fotoğraf açılamadı.");
      return BitmapFactory.decodeStream(s,null,opts);
    }
  }
  static String[] make(Context c, Uri uri, boolean video, int id, File dir) throws IOException {
    if(!"content".equals(uri.getScheme()))throw new IOException("Dosyayı Android dosya seçicisinden seç.");
    if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Geçici dizin açılamadı.");
    ArrayList<String> entries=new ArrayList<>();
    try{
      if(!video){ entries.add(copy(photo(c,uri),dir,id,0));return entries.toArray(new String[0]); }
      MediaMetadataRetriever m=new MediaMetadataRetriever();
      try{
        m.setDataSource(c,uri);
        long dur=Long.parseLong(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))*1000L;
        if(dur<=0)throw new IOException("Video süresi okunamadı.");
        if(Build.VERSION.SDK_INT<27){ entries.add(copy(m.getFrameAtTime(dur/2,MediaMetadataRetriever.OPTION_CLOSEST_SYNC),dir,id,0)); }
        else{
          int w=Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
          int h=Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
          String rotation=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
          if("90".equals(rotation)||"270".equals(rotation)){int z=w;w=h;h=z;}
          if(w<=0||h<=0||(long)w*h>MAX_PIXELS)throw new IOException("Video boyutları desteklenmiyor.");
          float scale=Math.min(1,MAX_EDGE/(float)Math.max(w,h));
          int sw=Math.max(1,Math.round(w*scale)),sh=Math.max(1,Math.round(h*scale));
          for(int j=0;j<3;j++){
            long t=dur*(2L*j+1)/6L;
            Bitmap b=m.getScaledFrameAtTime(t,MediaMetadataRetriever.OPTION_CLOSEST,sw,sh);
            if(b!=null)entries.add(copy(b,dir,id,j));
          }
        }
      } finally {m.release();}
      if(entries.isEmpty())throw new IOException("Videodan kare alınamadı.");
      return entries.toArray(new String[0]);
    }catch(IOException|RuntimeException e){ cleanup(dir,id);throw e; }
  }
  private static String copy(Bitmap source, File dir, int id, int n) throws IOException {
    if(source==null)throw new IOException("Görüntü okunamadı.");
    File dest=new File(dir,"m"+id+"_"+n+".jpg");
    Bitmap img=source;
    try{
      if(Math.max(img.getWidth(),img.getHeight())>MAX_EDGE){
        float f=MAX_EDGE/(float)Math.max(img.getWidth(),img.getHeight());
        img=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(source.getWidth()*f)),Math.max(1,Math.round(source.getHeight()*f)),true);
      }
      try(FileOutputStream out=new FileOutputStream(dest)){if(!img.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException("Görüntü hazırlanamadı.");}
      return dest.getAbsolutePath();
    }finally{if(img!=source)img.recycle();source.recycle();}
  }
  static void cleanup(File dir,int id){
    for(int n=0;n<3;n++)new File(dir,"m"+id+"_"+n+".jpg").delete();
  }
}
