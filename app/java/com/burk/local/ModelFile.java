package com.burk.local;
import android.content.Context;
import android.os.StatFs;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;

final class ModelFile {
  static final long SIZE=806058240;
  static final String SHA="8ccc5cd1f1b3602548715ae25a66ed73fd5dc68a210412eea643eb20eb75a135";
  static final String URL="https://huggingface.co/ggml-org/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_K_M.gguf";
  static File path(Context c) {return new File(c.getFilesDir(),"gemma3-q4.gguf");}
  static boolean ready(Context c) {return path(c).length()==SIZE;}
  static final String BASE="https://huggingface.co/ggml-org/SmolVLM2-500M-Video-Instruct-GGUF/resolve/main/";
  static final String VISION_NAME="SmolVLM2-500M-Video-Instruct-Q8_0.gguf";
  static final String PROJECTOR_NAME="mmproj-"+VISION_NAME;
  static final long VISION_SIZE=436808704, PROJ_SIZE=108785184;
  static File vision(Context c){return new File(c.getFilesDir(),"smolvlm.gguf");}
  static File projector(Context c){return new File(c.getFilesDir(),"smolvlm-proj.gguf");}
  static boolean visionReady(Context c){return vision(c).length()==VISION_SIZE && projector(c).length()==PROJ_SIZE;}
  interface Progress {void value(int pct);}
  static void install(Context c, Progress p) throws Exception {
    transfer(c,path(c),URL,SHA,SIZE,p);
  }
  static void installVision(Context c, Progress p) throws Exception {
    final long total=VISION_SIZE+PROJ_SIZE;
    if(vision(c).length()!=VISION_SIZE)transfer(c,vision(c),BASE+VISION_NAME,"6f67b8036b2469fcd71728702720c6b51aebd759b78137a8120733b4d66438bc",VISION_SIZE,
      pct->p.value((int)(pct*VISION_SIZE/total)));
    if(projector(c).length()!=PROJ_SIZE)transfer(c,projector(c),BASE+PROJECTOR_NAME,"921dc7e259f308e5b027111fa185efcbf33db13f6e35749ddf7f5cdb60ef520b",PROJ_SIZE,
      pct->p.value((int)((100*VISION_SIZE+pct*PROJ_SIZE)/total)));
  }
  static void transfer(Context c, File out, String url, String expected, long size, Progress p) throws Exception {
    File tmp=new File(c.getFilesDir(),out.getName()+".part");
    if(tmp.exists()&&!tmp.delete()) throw new IOException("Önceki indirme temizlenemedi.");
    if(new StatFs(c.getFilesDir().getPath()).getAvailableBytes()<size+24_000_000L)throw new IOException("Model için yeterli boş alan yok.");
    HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
    conn.setConnectTimeout(25000);conn.setReadTimeout(35000);
    conn.setRequestProperty("Accept-Encoding","identity");
    MessageDigest sha=MessageDigest.getInstance("SHA-256");
    boolean installed=false;
    try {
      if(conn.getResponseCode()!=200)throw new IOException("Model sunucusuna ulaşılamadı.");
      long count=0;int last=-1;
      try(InputStream src=new BufferedInputStream(conn.getInputStream());FileOutputStream dst=new FileOutputStream(tmp)){
        byte[] buf=new byte[1024*1024];int n;
        while((n=src.read(buf))!=-1){
          count+=n;if(count>size)throw new IOException("Beklenmeyen model boyutu.");
          dst.write(buf,0,n);sha.update(buf,0,n);
          int percent=(int)(count*100/size);if(percent!=last){last=percent;p.value(percent);}
        }
        dst.getFD().sync();
      }
      StringBuilder digest=new StringBuilder(64);
      for(byte x:sha.digest()){int b=x&255;digest.append(Character.forDigit(b>>>4,16)).append(Character.forDigit(b&15,16));}
      if(count!=size || !expected.contentEquals(digest))throw new IOException("Model doğrulanamadı. Yeniden indir.");
      if(!tmp.renameTo(out))throw new IOException("Model kaydedilemedi.");
      installed=true;
    } finally {conn.disconnect();if(!installed&&tmp.exists())tmp.delete();}
  }
}
