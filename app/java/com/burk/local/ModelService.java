package com.burk.local;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ModelService extends Service {
  static final int START=1, STOP=2, PHASE=3, CHUNK=4, DONE=5, ERROR=6, FORCE_STOP=7;
  final ExecutorService worker=Executors.newSingleThreadExecutor();
  long model; int active=0;
  final Handler handler=new Handler(Looper.getMainLooper());
  final Messenger binder=new Messenger(new Handler(Looper.getMainLooper(),this::receive));
  @Override public IBinder onBind(Intent i) { return binder.getBinder(); }

  private boolean receive(Message msg) {
    if(msg.what==FORCE_STOP) {
      android.os.Process.killProcess(android.os.Process.myPid()); return true;
    }
    if(msg.what==STOP) {
      if(active==msg.arg1) { try { NativeEngine.cancel(); } catch(LinkageError ignored){} }
      return true;
    }
    if(msg.what!=START) return false;
    int id=msg.arg1;
    Messenger recipient=msg.replyTo;
    if(recipient==null || id<=0) return true;
    if(active!=0) { send(recipient,ERROR,id,"Model başka bir yanıtı bitiriyor."); return true; }
    String prompt=msg.getData().getString("prompt","");
    if(prompt.isEmpty() || prompt.length()>6000) {send(recipient,ERROR,id,"Soru boş veya çok uzun.");return true;}
    String[] attachments=msg.getData().getStringArray("media");
    boolean media=attachments!=null && attachments.length>0;
    if(media && (attachments.length>3 || !ModelFile.visionReady(this))){
      send(recipient,ERROR,id,"Görsel modeli hazır değil.");return true;
    }
    if(media){
      File dir=new File(getCacheDir(),"media");
      for(int n=0;n<attachments.length;n++){
        boolean permitted=false;
        for(int k=0;k<3;k++)if(new File(dir,"m"+id+"_"+k+".jpg").getAbsolutePath().equals(attachments[n]))permitted=true;
        if(!permitted){send(recipient,ERROR,id,"Görüntü yolu geçersiz.");return true;}
      }
    }
    active=id;
    try { NativeEngine.resetCancel(); } catch(LinkageError e) {
      active=0; send(recipient,ERROR,id,"Model motoru bu cihazda açılamadı."); return true;
    }
    worker.execute(()->{
      int outcome=ERROR; String message="Model yanıt veremedi.";
      try {
        if(media && model!=0){ NativeEngine.close(model);model=0; }
        if(!media && model==0) {
          send(recipient,PHASE,id,"Model açılıyor");
          model=NativeEngine.open(ModelFile.path(this).getAbsolutePath());
        }
        if(media || model!=0) {
          send(recipient,PHASE,id,media?"Görüntü inceleniyor":"Yanıt hazırlanıyor");
          ByteArrayOutputStream full=new ByteArrayOutputStream();
          final long[] last={0};
          NativeEngine.Listener listener=bytes->{
            full.write(bytes,0,bytes.length);
            long now=SystemClock.elapsedRealtime();
            if(now-last[0]>=80) {
              last[0]=now;
              send(recipient,CHUNK,id,new String(full.toByteArray(),StandardCharsets.UTF_8).replace("\uFFFD",""));
            }
          };
          byte[] utf8=prompt.getBytes(StandardCharsets.UTF_8);
          int rc=media
            ?NativeEngine.vision(ModelFile.vision(this).getAbsolutePath(),ModelFile.projector(this).getAbsolutePath(),utf8,attachments,listener)
            :NativeEngine.generate(model,utf8,144,listener);
          if(rc==0 || rc==1) {
            outcome=DONE; message=new String(full.toByteArray(),StandardCharsets.UTF_8).replace("\uFFFD","").trim();
          } else if(rc==-3) message=media?"Görüntü modele sığmadı. Tek fotoğrafla dene.":"Mesaj uzun geldi. Yeni sohbet açıp daha kısa bir soru dene.";
          else if(media)message="Görüntü işlenemedi. Başka bir fotoğraf veya video dene.";
        } else message="Model açılamadı. Ayarlardan modeli yeniden indir.";
      } catch(RuntimeException|LinkageError e) { android.util.Log.e("Burk","Model failure",e); }
      finally { if(media)MediaInput.cleanup(new File(getCacheDir(),"media"),id); }
      int finalOutcome=outcome; String finalMessage=message;
      handler.post(()->{active=0;send(recipient,finalOutcome,id,finalMessage);});
    });
    return true;
  }
  private static void send(Messenger recipient,int kind,int id,String text) {
    Message m=Message.obtain(null,kind,id,0); Bundle b=new Bundle(); b.putString("text",text);m.setData(b);
    try {recipient.send(m);} catch(RemoteException ignored){}
  }
  @Override public void onDestroy() {
    try { NativeEngine.cancel(); } catch (LinkageError ignored) {}
    worker.execute(()->{if(model!=0){NativeEngine.close(model);model=0;}});
    worker.shutdown();super.onDestroy();
  }
}
