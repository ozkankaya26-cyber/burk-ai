package com.burk.local;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.speech.RecognizerIntent;
import android.speech.tts.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class Main extends Activity {
  static final int DARK=0xff16312b, MUTED=0xff536760, GREEN=0xff00876c, LINE=0xffdce8e2;
  final Handler ui=new Handler(Looper.getMainLooper());
  final ExecutorService files=Executors.newSingleThreadExecutor();
  final ExecutorService webWorker=Executors.newSingleThreadExecutor();
  java.util.concurrent.Future<?> webTask;
  boolean activeWeb;
  Flux.Result latestImage,pendingSave;
  ImageView latestPreview;
  static final int SAVE_IMAGE=106;
  static final String FLUX_FIELD="flux";
  static final String FLUX_DASH="https://dash.cloudflare.com/?to=%2F%3Aaccount%2Fai%2Fworkers-ai";
  final ArrayDeque<String[]> history=new ArrayDeque<>();
  LinearLayout bubbles; ScrollView scroll; View landing; EditText draft;
  TextView status,send,voice,setup,modelName,current,attachmentLabel; Eyes eyes;
  LinearLayout attachmentBar;
  Uri selection; boolean selectedVideo,mediaDecode,activeMedia,activeVideo;
  String[] prepared;
  File mediaDir;
  Messenger remote;
  final Messenger replies=new Messenger(new Handler(Looper.getMainLooper(), this::receive));
  boolean bound,download,stopped,voiceOn=true,ttsReady,voiceNotice,dead,currentSpoken;
  int counter, active, spokenAt, speechCounter;
  long lastProgress;
  String question="",visible="";
  TextToSpeech tts;
  final Runnable watchdog=this::watchdog;
  final ServiceConnection connection=new ServiceConnection(){
    public void onServiceConnected(ComponentName n,IBinder b){remote=new Messenger(b);if(active!=0&&!activeWeb)kick();}
    public void onServiceDisconnected(ComponentName n){lost();}
    public void onBindingDied(ComponentName n){lost();}
    public void onNullBinding(ComponentName n){lost();}
  };
  @Override public void onCreate(Bundle b){
    super.onCreate(b);
    voiceOn=getPreferences(0).getBoolean("voice",true);
    mediaDir=new File(getCacheDir(),"media");
    File[] stale=mediaDir.listFiles((dir,name)->name.matches("m[0-9]+_[0-2]\\.jpg"));
    if(stale!=null)files.execute(()->{for(File file:stale)file.delete();});
    build();
    tts=new TextToSpeech(this,code->ui.post(()->initVoice(code)));
  }
  int d(float x){return Math.round(getResources().getDisplayMetrics().density*x);}
  GradientDrawable plate(int c,int r){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(d(r));return g;}
  LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
  LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
  TextView label(String s,int sp,int color){
    TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setTextColor(color);v.setGravity(Gravity.CENTER_VERTICAL);return v;
  }
  TextView control(String s,String desc,Runnable r){
    TextView v=label(s,15,DARK);v.setGravity(Gravity.CENTER);v.setMinHeight(d(48));v.setMinWidth(d(48));
    v.setPadding(d(8),0,d(8),0);v.setContentDescription(desc);v.setOnClickListener(w->r.run());
    v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22318a72),null,plate(0xffffffff,18)));
    return v;
  }
  void line(LinearLayout l){View v=new View(this);v.setBackgroundColor(LINE);l.addView(v,new LinearLayout.LayoutParams(-1,d(1)));}
  void build(){
    LinearLayout root=column();root.setBackgroundColor(0xfff7fcfa);setContentView(root);
    LinearLayout top=row();top.setPadding(d(15),d(5),d(8),d(5));
    LinearLayout identity=column();
    TextView title=label("Burk AI",23,DARK);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
    modelName=label("Gemma 3 1B  ·  Cihazda",12,MUTED);
    identity.addView(title);identity.addView(modelName);
    top.addView(identity,new LinearLayout.LayoutParams(0,-2,1));
    voice=control(voiceOn?"Ses açık":"Ses kapalı","Yanıt sesini aç veya kapat",this::toggleVoice);
    top.addView(voice);
    top.addView(control("＋","Yeni sohbet",this::newChat));
    top.addView(control("⋮","Ayarlar",this::settings));
    root.addView(top);line(root);
    LinearLayout banner=row();banner.setGravity(Gravity.CENTER);banner.setPadding(d(12),d(6),d(12),d(6));
    eyes=new Eyes(this);banner.addView(eyes,new LinearLayout.LayoutParams(d(104),d(71)));
    status=label("",13,DARK);status.setPadding(d(11),d(5),d(11),d(5));
    status.setBackground(plate(0xffe4f3eb,12));banner.addView(status,new LinearLayout.LayoutParams(-2,-2));
    root.addView(banner);
    FrameLayout frame=new FrameLayout(this);frame.addView(new Backdrop(this),new FrameLayout.LayoutParams(-1,-1));
    LinearLayout welcome=column();welcome.setGravity(Gravity.CENTER);welcome.setPadding(d(25),d(12),d(25),d(16));landing=welcome;
    TextView h=label("Aklında ne var?",25,DARK);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);h.setGravity(Gravity.CENTER);
    welcome.addView(h,new LinearLayout.LayoutParams(-1,-2));
    TextView sub=label("Sor, webde araştır veya fotoğraf ya da video ekle.",14,MUTED);sub.setGravity(Gravity.CENTER);sub.setPadding(0,d(9),0,d(16));
    welcome.addView(sub,new LinearLayout.LayoutParams(-1,-2));
    LinearLayout cards=column();cards.setBackground(plate(0xfff1f6f3,19));cards.setClipToOutline(true);
    for(String prompt:new String[]{"Kısa, nazik bir teşekkür notu yaz.","Yağmur nasıl oluşur?","Hafta sonu için üç etkinlik öner."}){
      if(cards.getChildCount()>0)line(cards);
      TextView c=control(prompt,prompt,()->{draft.setText(prompt);draft.setSelection(draft.length());draft.requestFocus();});
      c.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);c.setPadding(d(14),d(5),d(12),d(5));cards.addView(c,new LinearLayout.LayoutParams(-1,-2));
    }
    welcome.addView(cards,new LinearLayout.LayoutParams(-1,-2));
    setup=control("Modeli indir","Gemma modelini indir",()->offerModel(false));setup.setTextColor(GREEN);
    welcome.addView(setup);
    TextView local=label("İndirme tamamlandıktan sonra sohbet çevrimdışı çalışır.",12,MUTED);
    local.setGravity(Gravity.CENTER);local.setPadding(0,d(8),0,0);welcome.addView(local);
    ScrollView intro=new ScrollView(this);intro.setFillViewport(true);intro.addView(welcome,new ScrollView.LayoutParams(-1,-1));landing=intro;frame.addView(intro,new FrameLayout.LayoutParams(-1,-1));
    scroll=new ScrollView(this);scroll.setFillViewport(true);bubbles=column();bubbles.setPadding(d(15),d(12),d(15),d(18));
    scroll.addView(bubbles,new ScrollView.LayoutParams(-1,-2));scroll.setVisibility(View.GONE);
    frame.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
    root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));line(root);
    attachmentBar=row();attachmentBar.setPadding(d(12),0,d(8),0);
    attachmentLabel=label("",13,DARK);attachmentBar.addView(attachmentLabel,new LinearLayout.LayoutParams(0,-2,1));
    attachmentBar.addView(control("×","Eki kaldır",()->{selection=null;renderAttachment();}));
    attachmentBar.setVisibility(View.GONE);root.addView(attachmentBar);
    LinearLayout composer=row();composer.setPadding(d(5),d(5),d(9),d(5));
    composer.addView(control("+","Fotoğraf veya video ekle",this::pickMedia));
    TextView mic=control("🎙","Türkçe dikteyi aç",this::dictate);composer.addView(mic);
    draft=new EditText(this);draft.setSingleLine(false);draft.setMaxLines(4);draft.setTextSize(16);draft.setTextColor(DARK);draft.setHintTextColor(MUTED);
    draft.setHint("Burk’a bir şey sor…");draft.setBackground(plate(0xffeff5f1,18));draft.setPadding(d(12),d(10),d(12),d(10));draft.setImeOptions(EditorInfo.IME_ACTION_SEND);
    draft.setOnEditorActionListener((v,id,event)->{if(id==EditorInfo.IME_ACTION_SEND){submit();return true;}return false;});
    composer.addView(draft,new LinearLayout.LayoutParams(0,-2,1));
    send=control("➤","Mesajı gönder",()->{if(active==0)submit();else stop();});send.setTextColor(-1);send.setTextSize(22);
    send.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66ffffff),plate(GREEN,25),null));
    LinearLayout.LayoutParams s=new LinearLayout.LayoutParams(d(49),d(49));s.leftMargin=d(8);composer.addView(send,s);
    root.addView(composer);
    TextView research=control("⌕  Webde araştır","Webde araştır",()->startWeb(draft.getText().toString().trim()));
    research.setTextColor(GREEN);
    LinearLayout actions=row();
    actions.addView(research,new LinearLayout.LayoutParams(0,d(48),1));
    TextView youtube=control("▶  YouTube","YouTube araması",()->openYouTube(draft.getText().toString().trim()));
    youtube.setTextColor(0xffb52630);actions.addView(youtube,new LinearLayout.LayoutParams(0,d(48),1));
    TextView image=control("Görsel üret","FLUX ile görsel üret",()->startFlux(draft.getText().toString().trim()));
    image.setTextColor(0xff374cb0);actions.addView(image,new LinearLayout.LayoutParams(0,d(48),1));
    root.addView(actions,new LinearLayout.LayoutParams(-1,d(48)));
    root.setFocusableInTouchMode(true);root.requestFocus();idle();
  }
  void setStatus(String s,boolean busy){status.setText(s);eyes.busy=busy;eyes.invalidate();}
  void idle(){setup.setVisibility(!download&&!ModelFile.ready(this)?View.VISIBLE:View.GONE);
    setStatus(download?"Model indiriliyor":ModelFile.ready(this)?"Hazır":"Model henüz indirilmedi",download);
    send.setText("➤");send.setContentDescription("Mesajı gönder");}
  void settings(){
    String[] opts={"Yazı modeli / indirme","Fotoğraf ve video modeli / indirme","Türkçe ses ayarları","Çevrimdışı ses testi","Gemma kullanım koşulları","Web araştırması / Tavily anahtarı","Görsel üretimi / Cloudflare"};
    new AlertDialog.Builder(this).setTitle("Burk ayarları").setItems(opts,(a,i)->{
      if(i==0){if(!ModelFile.ready(this))offerModel(false);else new AlertDialog.Builder(this).setTitle("Gemma 3 1B")
        .setMessage("Model cihazda hazır. Gemma küçük bir modeldir ve bazen yanlış cevap verebilir. Yeniden indirmek yaklaşık 806 MB veri kullanır.").setPositiveButton("Yeniden indir",(x,y)->offerModel(true)).setNegativeButton("Kapat",null).show();}
      if(i==1){if(ModelFile.visionReady(this))new AlertDialog.Builder(this).setTitle("Görsel model hazır").setMessage("Fotoğrafları ve videodan en fazla üç kareyi cihazda inceler. Video sesi incelenmez.").setPositiveButton("Kapat",null).show();else offerVision();}
      if(i==2)voiceSettings();
      if(i==3){if(ttsReady){tts.stop();tts.speak("Merhaba, ben Burk.",TextToSpeech.QUEUE_FLUSH,null,"test");}else missingVoice();}
      if(i==4)link("https://ai.google.dev/gemma/terms");
      if(i==5)webSettings();
      if(i==6)fluxSettings();
    }).setNegativeButton("Kapat",null).show();
  }
  void webSettings(){
    EditText key=new EditText(this);
    key.setSingleLine(true);key.setHint(WebKey.configured(this)?"Yeni anahtar (kayıtlı anahtar gizli)":"Tavily API anahtarı");
    key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
    if(Build.VERSION.SDK_INT>=26)key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    LinearLayout box=column();box.setPadding(d(21),0,d(21),0);box.addView(key);
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Web araştırması")
      .setMessage("Tavily anahtarı genel webi açar. Anahtar yoksa yalnızca Crossref akademik dizini aranır. Sadece gönderdiğin araştırma ifadesi sağlayıcıya iletilir.")
      .setView(box).setNeutralButton("Tavily hesabını aç",(a,b)->link("https://app.tavily.com/"))
      .setNegativeButton(WebKey.configured(this)?"Anahtarı kaldır":"Kapat",WebKey.configured(this)?(a,b)->{
        new AlertDialog.Builder(this).setMessage("Tavily anahtarı cihazdan kaldırılsın mı?").setNegativeButton("Vazgeç",null)
          .setPositiveButton("Kaldır",(x,y)->saveWebKey("")).show();
      }:null)
      .setPositiveButton("Kaydet",null).create();
    dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
      String value=key.getText().toString().trim();
      if(!value.matches("tvly-[A-Za-z0-9_-]{10,200}")){key.setError("Tavily’den aldığın API anahtarını gir.");return;}
      key.setText("");dialog.dismiss();saveWebKey(value);
    }));
    dialog.show();
  }
  void saveWebKey(String value){
    webWorker.execute(()->{
      try{WebKey.put(this,value);ui.post(()->{if(!dead)toast(value.isEmpty()?"Anahtar kaldırıldı.":"Anahtar bu cihazda kaydedildi.");});}
      catch(Exception e){ui.post(()->{if(!dead)toast("Anahtar güvenli olarak kaydedilemedi.");});}
    });
  }
  void startWeb(String q){
    if(active!=0){toast("Önce mevcut yanıtı durdur veya bitmesini bekle.");return;}
    if(selection!=null){toast("Web araştırması yalnızca yazdığın konuyu arar. Önce eki kaldır.");return;}
    if(q.length()<3||q.length()>300){toast("Araştırma konusunu 3–300 karakterle yaz.");return;}
    if(!getPreferences(0).getBoolean("web_query_notice",false)){
      new AlertDialog.Builder(this).setTitle("İnternette araştır")
        .setMessage("Bu özellik yalnızca yazdığın araştırma konusunu Tavily’ye veya Crossref’e gönderir. Sohbet geçmişin ve eklerin gönderilmez.")
        .setNegativeButton("Vazgeç",null).setPositiveButton("Ara",(a,b)->{
          getPreferences(0).edit().putBoolean("web_query_notice",true).apply();startWeb(q);
        }).show();return;
    }
    if(tts!=null)tts.stop();
    question=q;visible="";spokenAt=0;currentSpoken=false;voiceNotice=false;stopped=false;
    active=++counter;activeWeb=true;activeMedia=false;mediaDecode=false;int id=active;
    draft.setText("");((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(draft.getWindowToken(),0);
    landing.setVisibility(View.GONE);scroll.setVisibility(View.VISIBLE);
    bubble(q,true);current=bubble("Kaynaklar aranıyor…",false);bottom();send.setText("■");send.setContentDescription("Araştırmayı durdur");
    setStatus("Webde araştırıyor",true);
    webTask=webWorker.submit(()->{
      try{
        String key=WebKey.get(this);
        WebSearch.Report report=WebSearch.run(q,key);
        ui.post(()->{if(!dead&&id==active&&activeWeb)showWeb(report);});
      }catch(Exception e){
        String message=e instanceof java.io.IOException?e.getMessage():null;
        ui.post(()->{if(!dead&&id==active&&activeWeb)finishWeb(message==null?"Araştırma tamamlanamadı. İnterneti ve Web araştırması ayarını kontrol et.":message);});
      }
    });
  }
  void finishWeb(String message){
    if(current!=null)current.setText(message);active=0;activeWeb=false;webTask=null;bottom();idle();
  }
  void showWeb(WebSearch.Report r){
    String title=r.academic?"Akademik dizin · Crossref":"Web araştırması · Tavily";
    String note=r.note.isEmpty()?"":"\n"+r.note;
    String hint=r.academic?"\nGenel web için Ayarlar → Web araştırması bölümünden Tavily anahtarı ekleyebilirsin.":"";
    if(r.hits.isEmpty()){finishWeb(title+note+"\nKonuyla yeterince eşleşen bir sonuç bulamadım. Tam adı tırnak içine almayı veya il/ilçe eklemeyi dene."+hint);return;}
    Set<String> hosts=new HashSet<>();for(WebSearch.Hit hit:r.hits)hosts.add(hit.host);
    finishWeb(title+note+"\n"+r.hits.size()+" ilgili sonuç bulundu."+
      (hosts.size()<2?" Bağımsız ikinci bir kaynak bulunamadı.":"")+
      " Aşağıda kaynaklardan alınan bölümler var; bunlar doğrulanmış iddialar değildir."+hint);
    int i=0;
    for(WebSearch.Hit h:r.hits){
      bubble("["+(++i)+"] "+h.title+(h.snippet.isEmpty()?"":"\n\n"+h.snippet),false);
      TextView source=control("Kaynağı aç · "+h.host,"Kaynağı aç: "+h.title,()->link(h.url));source.setTextColor(GREEN);
      bubbles.addView(source,new LinearLayout.LayoutParams(-1,-2));
    }
    bottom();
  }
  void launchYouTube(String url){
    Intent view=new Intent(Intent.ACTION_VIEW,Uri.parse(url));view.setPackage(YouTube.APP);
    try{startActivity(view);}catch(ActivityNotFoundException|SecurityException e){link(url);}
  }
  void openYouTube(String raw){
    if(active!=0){toast("Önce mevcut yanıtı durdur veya bitmesini bekle.");return;}
    if(raw.length()>300){toast("Bir şarkı veya kanal adı yaz (en fazla 300 karakter).");return;}
    if(selection!=null){toast("YouTube araması ek dosyaları kullanmaz. Önce eki kaldır.");return;}
    YouTube.Command cmd=YouTube.parse(raw);
    String fallback=YouTube.fallback(cmd);
    if(cmd.q.isEmpty()||!fallback.startsWith(YouTube.HOME+"results?")){
      if(!raw.isEmpty())draft.setText("");launchYouTube(fallback);return;
    }
    if(!WebKey.configured(this)||!getPreferences(0).getBoolean("web_query_notice",false)){
      draft.setText("");launchYouTube(fallback);return;
    }
    if(tts!=null)tts.stop();
    question=raw;active=++counter;activeWeb=true;activeMedia=false;mediaDecode=false;stopped=false;int id=active;
    draft.setText("");((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(draft.getWindowToken(),0);
    landing.setVisibility(View.GONE);scroll.setVisibility(View.VISIBLE);
    bubble(raw,true);current=bubble("YouTube’da aranıyor…",false);bottom();
    send.setText("■");send.setContentDescription("YouTube aramasını durdur");setStatus("YouTube’da arıyor",true);
    webTask=webWorker.submit(()->{
      String match="";
      try{match=YouTube.lookup(cmd,WebKey.get(this));}catch(Exception e){/* Show real YouTube results instead. */}
      final String direct=match;
      ui.post(()->{if(dead||id!=active||!activeWeb)return;
        finishWeb(direct.isEmpty()?"Net bir eşleşme seçemedim. YouTube arama sonuçları açılıyor.":"Eşleşen YouTube bağlantısı açılıyor.");
        launchYouTube(direct.isEmpty()?fallback:direct);
      });
    });
  }
  void fluxSettings(){
    boolean configured=WebKey.configured(this,FLUX_FIELD);
    EditText account=new EditText(this);account.setSingleLine(true);account.setHint("Cloudflare Account ID");
    account.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    EditText token=new EditText(this);token.setSingleLine(true);token.setHint("Workers AI API anahtarı");
    token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
    if(Build.VERSION.SDK_INT>=26){account.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);token.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);}
    LinearLayout box=column();box.setPadding(d(21),0,d(21),0);box.addView(account);box.addView(token);
    AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Görsel üretimi · FLUX")
      .setMessage((configured?"Bağlantı bilgileri kayıtlı. ":"")+"Cloudflare Workers Free hesabında Workers AI → Use REST API bölümündeki Account ID ve API anahtarını gir. Ücretli plana geçme.")
      .setView(box).setNeutralButton("Cloudflare’ı aç",(x,y)->link(FLUX_DASH))
      .setNegativeButton(configured?"Bağlantıyı kaldır":"Kapat",configured?(x,y)->new AlertDialog.Builder(this)
        .setMessage("Cloudflare bağlantı bilgileri telefondan silinsin mi?").setNegativeButton("Vazgeç",null)
        .setPositiveButton("Sil",(d,b)->saveFluxCredential("")).show():null).setPositiveButton("Kaydet",null).create();
    dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w->{
      String a=account.getText().toString().trim(),k=token.getText().toString().trim();
      if(!Flux.accountOK(a)){account.setError("32 karakterli Account ID’yi gir.");return;}
      if(!Flux.tokenOK(k)){token.setError("Cloudflare’ın Workers AI API anahtarını gir.");return;}
      token.setText("");dialog.dismiss();saveFluxCredential(a+":"+k);
    }));
    dialog.show();

  }
  void saveFluxCredential(String pair){
    webWorker.execute(()->{
      try{WebKey.put(this,FLUX_FIELD,pair);ui.post(()->{if(!dead)toast(pair.isEmpty()?"Bağlantı bilgileri silindi.":"Bağlantı bilgileri bu telefonda saklandı.");});}
      catch(Exception e){ui.post(()->{if(!dead)toast("Bağlantı bilgileri güvenli olarak kaydedilemedi.");});}
    });
  }
  void startFlux(String raw){
    if(active!=0){toast("Önce mevcut işlemin bitmesini bekle veya durdur.");return;}
    if(selection!=null){toast("FLUX burada yalnızca yazıdan görsel üretir. Önce eki kaldır.");return;}
    if(!WebKey.configured(this,FLUX_FIELD)){fluxSettings();return;}
    String prompt=Flux.prompt(raw);
    if(prompt.isEmpty()||prompt.length()>1000){toast("Ne çizmesini istediğini 1–1000 karakterle yaz.");return;}
    if(!getPreferences(0).getBoolean("flux_consent",false)){
      new AlertDialog.Builder(this).setTitle("Tarif Cloudflare’a gönderilecek")
        .setMessage("Yalnızca yazdığın görsel tarifi gönderilir; ekler ve sohbet geçmişi gönderilmez. Workers Free kullan.")
        .setNegativeButton("Vazgeç",null).setPositiveButton("Görsel üret",(x,y)->{
         getPreferences(0).edit().putBoolean("flux_consent",true).apply();startFlux(raw);
        }).show();return;
    }
    if(tts!=null)tts.stop();
    question=raw;active=++counter;activeWeb=true;activeMedia=false;mediaDecode=false;stopped=false;int id=active;
    draft.setText("");((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(draft.getWindowToken(),0);
    landing.setVisibility(View.GONE);scroll.setVisibility(View.VISIBLE);bubble(prompt,true);
    current=bubble("FLUX görseli üretiyor…",false);bottom();
    send.setText("■");send.setContentDescription("Görsel üretimini durdur");setStatus("Görsel üretiyor",true);
    webTask=webWorker.submit(()->{
      try{
        String[] pair=WebKey.get(this,FLUX_FIELD).split(":",2);
        if(pair.length!=2)throw new IllegalStateException();
        Flux.Result result=Flux.generate(pair[0],pair[1],prompt);
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(result.data,0,result.data.length,opts);
        if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>8192||opts.outHeight>8192)
          throw new java.io.IOException("Cloudflare’dan gelen görsel okunamadı.");
        opts.inJustDecodeBounds=false;opts.inSampleSize=1;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1024)opts.inSampleSize*=2;
        Bitmap bitmap=BitmapFactory.decodeByteArray(result.data,0,result.data.length,opts);
        if(bitmap==null)throw new java.io.IOException("Cloudflare’dan gelen görsel okunamadı.");
        ui.post(()->{if(!dead&&id==active&&activeWeb)showFlux(result,bitmap);else bitmap.recycle();});
      }catch(Exception e){
        String msg;
        if(e instanceof java.net.SocketTimeoutException)msg="Cloudflare zamanında yanıt vermedi. Tekrar dene.";
        else if(e instanceof java.net.UnknownHostException||e instanceof javax.net.ssl.SSLException)msg="Cloudflare’a bağlanamadım. İnterneti kontrol et.";
        else if(e instanceof java.io.IOException && e.getMessage()!=null && e.getMessage().matches("^(?:Cloudflare|Görsel|Önce|Yanıt).*"))
          msg=e.getMessage();
        else msg="Görsel üretilemedi. İnterneti ve Cloudflare ayarlarını kontrol et.";
        ui.post(()->{if(!dead&&id==active&&activeWeb)finishWeb(msg);});
      }
    });
  }
  void showFlux(Flux.Result result,Bitmap bitmap){
    finishWeb("FLUX ile üretildi.");
    if(latestPreview!=null)bubbles.removeView(latestPreview);
    latestImage=result;
    ImageView preview=new ImageView(this);preview.setImageBitmap(bitmap);preview.setAdjustViewBounds(true);
    preview.setContentDescription("FLUX ile üretilen görsel. Kaydetmek için dokun.");
    preview.setOnClickListener(v->saveFluxImage());
    latestPreview=preview;bubbles.addView(preview,new LinearLayout.LayoutParams(-1,-2));
    TextView save=control("Görseli kaydet","Oluşturulan son görseli kaydet",this::saveFluxImage);
    for(int i=bubbles.getChildCount()-1;i>=0;i--){
      View v=bubbles.getChildAt(i);
      if("lastFluxSave".equals(v.getTag()))bubbles.removeViewAt(i);
    }
    save.setTag("lastFluxSave");bubbles.addView(save,new LinearLayout.LayoutParams(-1,-2));bottom();
  }
  void saveFluxImage(){
    if(latestImage==null)return;
    pendingSave=latestImage;Intent out=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
      .setType(latestImage.mime).putExtra(Intent.EXTRA_TITLE,"Burk_FLUX_"+System.currentTimeMillis()+(latestImage.mime.equals("image/png")?".png":".jpg"));
    try{startActivityForResult(out,SAVE_IMAGE);}catch(ActivityNotFoundException e){pendingSave=null;toast("Dosya kaydetme ekranı açılamadı.");}
  }
  void link(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(ActivityNotFoundException e){toast("Bağlantıyı açacak tarayıcı bulunamadı.");}}
  void offerModel(boolean replace){
    if(download||active!=0){toast("Önce mevcut işlemin bitmesini bekle.");return;}
    if(ModelFile.ready(this)&&!replace)return;
    new AlertDialog.Builder(this).setTitle("Gemma 3 1B’yi indir")
      .setMessage("Bir defaya mahsus yaklaşık 806 MB indirilecek. Wi‑Fi önerilir. Model indirildikten sonra yazılı sohbet internet olmadan çalışır. İndirerek Gemma kullanım koşullarını kabul edersin.")
      .setNeutralButton("Koşulları aç",(a,b)->link("https://ai.google.dev/gemma/terms"))
      .setNegativeButton("Vazgeç",null).setPositiveButton("İndir",(a,b)->download()).show();
  }
  void offerVision(){
    if(download||active!=0||ModelFile.visionReady(this))return;
    new AlertDialog.Builder(this).setTitle("Görsel modeli indir")
      .setMessage("Fotoğraf ve videodan seçilen kareler için bir defaya mahsus yaklaşık 546 MB. Wi‑Fi önerilir. İndirme tamamlanınca ekler cihazında işlenir; videonun sesi incelenmez.")
      .setNegativeButton("Vazgeç",null).setPositiveButton("İndir",(a,b)->download(true)).show();
  }
  void download(){ download(false); }
  void download(boolean vision){
    if(active!=0||download)return;
    disconnect();download=true;setup.setVisibility(View.GONE);setStatus("İndiriliyor · %0",true);
    files.execute(()->{
      String err=null;
      try{
        ModelFile.Progress progress=p->ui.post(()->{if(!dead)setStatus("İndiriliyor · %"+p,true);});
        if(vision)ModelFile.installVision(this,progress);else ModelFile.install(this,progress);
      }
      catch(Exception e){err=e instanceof java.net.SocketTimeoutException?"Bağlantı zaman aşımına uğradı.":(e.getLocalizedMessage()==null?"İndirme tamamlanamadı.":e.getLocalizedMessage());}
      final String e=err;
      ui.post(()->{if(dead)return;download=false;idle();if(e==null)toast(vision?"Görsel model hazır. Eki gönderebilirsin.":"Model hazır. Sorunu gönderebilirsin.");else new AlertDialog.Builder(this).setTitle("İndirme tamamlanamadı").setMessage(e).setPositiveButton("Kapat",null).show();});
    });
  }
  void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
  void pickMedia(){
    if(active!=0){toast("Önce mevcut yanıtı durdur veya bitmesini bekle.");return;}
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
      .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"}).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    try{startActivityForResult(i,107);}catch(ActivityNotFoundException e){toast("Dosya seçici açılamadı.");}
  }
  void renderAttachment(){
    attachmentBar.setVisibility(selection==null?View.GONE:View.VISIBLE);
    if(selection!=null)attachmentLabel.setText(selectedVideo?"Video eklendi · en fazla 3 kare":"Fotoğraf eklendi");
  }
  void dictate(){
    Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      .putExtra(RecognizerIntent.EXTRA_LANGUAGE,"tr-TR").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true).putExtra(RecognizerIntent.EXTRA_PROMPT,"Konuşman bitince metin Burk’a yazılır.");
    try{startActivityForResult(i,105);}catch(ActivityNotFoundException e){toast("Telefonda sesle yazma hizmeti yok. Klavyeyle yazabilirsin.");}
  }
  @Override protected void onActivityResult(int req,int res,Intent data){
    super.onActivityResult(req,res,data);
    if(req==SAVE_IMAGE){
      Flux.Result result=pendingSave;pendingSave=null;
      if(res==RESULT_OK&&data!=null&&data.getData()!=null&&result!=null){
        Uri target=data.getData();files.execute(()->{
          try(java.io.OutputStream out=getContentResolver().openOutputStream(target,"w")){
            if(out==null)throw new java.io.IOException();out.write(result.data);
            ui.post(()->{if(!dead)toast("Görsel kaydedildi.");});
          }catch(Exception e){ui.post(()->{if(!dead)toast("Görsel kaydedilemedi.");});}
        });
      }
      return;
    }
    if(req==107&&res==RESULT_OK&&data!=null&&data.getData()!=null){
      Uri candidate=data.getData();
      String type=getContentResolver().getType(candidate);
      if(type!=null&&(type.startsWith("image/")||type.startsWith("video/"))){
        selection=candidate;selectedVideo=type.startsWith("video/");renderAttachment();
      }else toast("Bir fotoğraf veya video dosyası seç.");
    }
    if(req==105&&res==RESULT_OK&&data!=null){
      ArrayList<String> a=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if(a!=null&&!a.isEmpty()){String prefix=draft.getText().toString().trim();draft.setText(prefix.isEmpty()?a.get(0):prefix+" "+a.get(0));draft.setSelection(draft.length());}
    }
  }
  void newChat(){
    if(bubbles.getChildCount()==0&&draft.length()==0&&selection==null)return;
    new AlertDialog.Builder(this).setTitle("Yeni sohbet?")
      .setMessage("Bu ekrandaki sohbet temizlenir.")
      .setNegativeButton("Vazgeç",null).setPositiveButton("Yeni sohbet",(a,b)->{
        if(active!=0){stop();disconnect();if(active!=0)MediaInput.cleanup(mediaDir,active);active=0;ui.removeCallbacks(watchdog);}
        if(tts!=null)tts.stop();latestImage=null;latestPreview=null;history.clear();bubbles.removeAllViews();current=null;visible="";draft.setText("");selection=null;renderAttachment();
        landing.setVisibility(View.VISIBLE);scroll.setVisibility(View.GONE);idle();
      }).show();
  }
  TextView bubble(String text,boolean user){
    TextView v=label(text,16,DARK);v.setGravity(Gravity.START);v.setTextIsSelectable(true);v.setPadding(d(14),d(11),d(14),d(11));
    v.setBackground(plate(user?0xffd5f0e4:0xfff5faf7,17));
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.gravity=user?Gravity.END:Gravity.START;
    p.topMargin=d(8);if(user)p.leftMargin=d(26);else p.rightMargin=d(26);
    bubbles.addView(v,p);return v;
  }
  void bottom(){scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
  void submit(){
    if(active!=0)return;
    Uri media=selection; boolean video=selectedVideo;
    String q=draft.getText().toString().trim();
    if(q.isEmpty()&&media==null){toast("Önce bir soru yaz veya ek seç.");return;}
    if(media==null&&Flux.intent(q)){startFlux(q);return;}
    if(media==null&&YouTube.looksLike(q)){openYouTube(q);return;}
    if(media==null&&WebSearch.requested(q)){startWeb(q);return;}
    if(q.isEmpty())q=video?"Bu videodan seçilen karelerde ne görüyorsun?":"Bu fotoğrafta ne görüyorsun?";
    String identity=media==null?Identity.answer(q):null;
    if(identity!=null){
      if(tts!=null)tts.stop();
      question=q;visible="";spokenAt=0;currentSpoken=false;voiceNotice=false;stopped=false;activeMedia=false;
      draft.setText("");
      ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(draft.getWindowToken(),0);
      landing.setVisibility(View.GONE);scroll.setVisibility(View.VISIBLE);
      bubble(q,true);current=bubble("",false);complete(identity,true);return;
    }
    if(download){toast("Model indirmesi bitince gönderebilirsin.");return;}
    if(media!=null&&!ModelFile.visionReady(this)){offerVision();return;}
    if(media==null&&!ModelFile.ready(this)){offerModel(false);return;}
    if(q.codePointCount(0,q.length())>600){toast("Tek mesaj en fazla 600 karakter.");return;}
    if(tts!=null)tts.stop();
    question=q;visible="";spokenAt=0;currentSpoken=false;voiceNotice=false;stopped=false;active=++counter;
    activeMedia=media!=null;activeVideo=video;prepared=null;mediaDecode=activeMedia;
    lastProgress=SystemClock.elapsedRealtime();draft.setText("");selection=null;renderAttachment();
    ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(draft.getWindowToken(),0);
    landing.setVisibility(View.GONE);scroll.setVisibility(View.VISIBLE);
    bubble((media==null?"":video?"Video · örnek kareler\n":"Fotoğraf\n")+q,true);current=bubble("Hazırlanıyor…",false);bottom();
    String exact=media==null?LocalMath.answer(q):null;
    if(exact!=null){complete(exact,true);return;}
    send.setText("■");send.setContentDescription("Yanıtı durdur");setStatus(activeMedia?"Ek hazırlanıyor":"Model hazırlanıyor",true);
    ui.removeCallbacks(watchdog);ui.postDelayed(watchdog,5000);
    if(activeMedia){
      int id=active;
      files.execute(()->{
        String[] paths=null;
        try{paths=MediaInput.make(this,media,video,id,mediaDir);}catch(Exception e){android.util.Log.w("Burk","Media decode failed",e);}
        final String[] result=paths;
        ui.post(()->{
          if(dead||id!=active){MediaInput.cleanup(mediaDir,id);return;}
          mediaDecode=false;
          if(result==null){complete("Ek açılamadı. Cihaza kaydedilmiş başka bir dosya dene.",false);return;}
          prepared=result;lastProgress=SystemClock.elapsedRealtime();connectForReply();
        });
      });
    }else connectForReply();
  }
  void connectForReply(){
    if(remote!=null){kick();return;}
    try{
      bound=bindService(new Intent(this,ModelService.class),connection,BIND_AUTO_CREATE);
      if(!bound)complete("Model hizmeti açılamadı.",false);
    }catch(RuntimeException e){complete("Model hizmeti açılamadı.",false);}
  }

  static String safe(String s){return s.replace("<","‹").replace(">","›");}
  static String shortText(String s,int max){return s.codePointCount(0,s.length())<=max?s:s.substring(0,s.offsetByCodePoints(0,max));}
  String prompt(){
    StringBuilder p=new StringBuilder();
    boolean first=true;
    for(String[] turn:history){
      p.append("<start_of_turn>user\n");
      if(first){p.append("Sen Burk adlı bir Türkçe asistansın. Kısa, açık ve doğru cevap ver. Emin değilsen bilmiyorum de.\n\n");first=false;}
      p.append(safe(shortText(turn[0],160))).append("<end_of_turn>\n<start_of_turn>model\n").append(safe(shortText(turn[1],200))).append("<end_of_turn>\n");
    }
    p.append("<start_of_turn>user\n");
    if(first)p.append("Sen Burk adlı bir Türkçe asistansın. Kısa, açık ve doğru cevap ver. Emin değilsen bilmiyorum de.\n\n");
    p.append(safe(question)).append("<end_of_turn>\n<start_of_turn>model\n");
    return p.toString();
  }
  void kick(){Message m=Message.obtain(null,ModelService.START,active,0);
    m.replyTo=replies;Bundle b=new Bundle();
    if(activeMedia && prepared!=null){
      b.putStringArray("media",prepared);
      b.putString("prompt",MediaPrompt.build(safe(question),activeVideo));
    }else b.putString("prompt",prompt());
    m.setData(b);post(m);}
  void post(Message m){try{if(remote!=null)remote.send(m);}catch(RemoteException e){lost();}}
  void lost(){disconnect();if(active!=0&&!activeWeb)complete("Model beklenmedik şekilde durdu. Tekrar deneyebilirsin.",false);}
  void disconnect(){remote=null;if(bound){bound=false;try{unbindService(connection);}catch(IllegalArgumentException ignored){}}}
  void stop(){
    if(active==0||stopped)return;
    if(activeWeb){if(webTask!=null)webTask.cancel(true);finishWeb("Araştırma durduruldu.");return;}
    stopped=true;lastProgress=SystemClock.elapsedRealtime();setStatus("Durduruluyor",true);
    if(tts!=null)tts.stop();
    if(mediaDecode){complete("",true);return;}
    if(remote!=null)post(Message.obtain(null,ModelService.STOP,active,0));else{disconnect();complete("",true);}
  }
  private boolean receive(Message m){
    if(active==0||m.arg1!=active)return true;
    String s=m.getData().getString("text","");
    if(!stopped)lastProgress=SystemClock.elapsedRealtime();
    if(m.what==ModelService.PHASE){if(!stopped)setStatus(s,true);}
    if(m.what==ModelService.CHUNK&&!stopped){visible=s;current.setText(s);setStatus("Burk yazıyor",true);speakAvailable(false);bottom();}
    if(m.what==ModelService.DONE)complete(s,true);
    if(m.what==ModelService.ERROR)complete(s,false);
    return true;
  }
  void watchdog(){
    if(active==0)return;
    long idleMs=SystemClock.elapsedRealtime()-lastProgress;
    if(idleMs>(stopped?12_000:120_000)){
      if(remote!=null){try{remote.send(Message.obtain(null,ModelService.FORCE_STOP,active,0));}catch(RemoteException ignored){}}
      disconnect();complete(stopped?"":"Model ilerleme göstermedi. Tekrar deneyebilirsin.",stopped);
    }else ui.postDelayed(watchdog,5000);
  }
  void complete(String text,boolean ok){
    boolean cancel=stopped;ui.removeCallbacks(watchdog);
    if(activeMedia&&active!=0)MediaInput.cleanup(mediaDir,active);
    active=0;stopped=false;prepared=null;mediaDecode=false;
    if(cancel){if(current!=null)current.setText(visible.isEmpty()?"Durduruldu.":visible+"\n\nDurduruldu.");}
    else if(ok&&!text.trim().isEmpty()){
      visible=text;current.setText(text);speakAvailable(true);
      history.addLast(new String[]{question,text});
      while(history.size()>3)history.removeFirst();
    }else if(current!=null){current.setText(text.isEmpty()?"Model bu soruya yanıt üretemedi.":text);}
    bottom();idle();
  }
  void initVoice(int code){
    if(dead||tts==null||code!=TextToSpeech.SUCCESS)return;
    Set<Voice> all=tts.getVoices();
    if(all!=null)for(Voice v:all)
      if(v.getLocale().getLanguage().equals("tr")&&!v.isNetworkConnectionRequired()&&(v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))) {
        ttsReady=tts.setVoice(v)==TextToSpeech.SUCCESS;if(ttsReady)break;
      }
    if(ttsReady)tts.setSpeechRate(1.02f);
  }
  void toggleVoice(){
    voiceOn=!voiceOn;getPreferences(0).edit().putBoolean("voice",voiceOn).apply();
    voice.setText(voiceOn?"Ses açık":"Ses kapalı");if(!voiceOn&&tts!=null)tts.stop();
    if(voiceOn&&!ttsReady)missingVoice();
  }
  void missingVoice(){
    new AlertDialog.Builder(this).setTitle("Çevrimdışı Türkçe ses")
      .setMessage("Telefonunda yüklü bir Türkçe ses bulamadım. Telefonun metin okuma ayarlarından Türkçe ses verisini indir; sonra Burk’u tekrar aç. Yazılı cevap çalışmaya devam eder.")
      .setNegativeButton("Kapat",null).setPositiveButton("Ses ayarları",(a,b)->voiceSettings()).show();
  }
  void voiceSettings(){
    try{startActivity(new Intent("com.android.settings.TTS_SETTINGS"));}
    catch(ActivityNotFoundException e){toast("Ayarlar’da ‘Metin okuma çıkışı’ bölümünü aç.");}
  }
  void speakAvailable(boolean done){
    if(!voiceOn||!ttsReady){if(done&&voiceOn&&!voiceNotice){voiceNotice=true;toast("Türkçe ses yok. Burk menüsünden ses ayarını aç.");}return;}
    if(spokenAt>visible.length())return;
    int end=done?visible.length():spokenAt;
    if(!done)for(int i=spokenAt+8;i+1<visible.length();i++){char c=visible.charAt(i);if((c=='.'||c=='!'||c=='?'||c=='\n')&&Character.isWhitespace(visible.charAt(i+1)))end=i+1;}
    if(end>spokenAt){
      String part=visible.substring(spokenAt,end).replace("*","").replace("#","").trim();
      spokenAt=end;
      if(!part.isEmpty()){
        int result=tts.speak(part,currentSpoken?TextToSpeech.QUEUE_ADD:TextToSpeech.QUEUE_FLUSH,null,"burk-"+(++speechCounter));
        currentSpoken=true;if(result==TextToSpeech.ERROR&&!voiceNotice){voiceNotice=true;toast("Ses başlatılamadı. Yazılı yanıt ekranda.");}
      }
    }
  }
  @Override protected void onDestroy(){
    dead=true;
    if(webTask!=null)webTask.cancel(true);webWorker.shutdownNow();
    if(active!=0&&!activeWeb&&remote!=null)post(Message.obtain(null,ModelService.STOP,active,0));
    ui.removeCallbacks(watchdog);disconnect();files.shutdown();
    if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();
  }
  static final class Eyes extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path cloud=new Path();
    final Shader fill=new RadialGradient(-15,-19,60,
      new int[]{0xfff5faff,0xffdbebff,0xffb5d1f3,0xff96b8e3},
      new float[]{0f,.38f,.81f,1f},Shader.TileMode.CLAMP);
    final Shader glow=new RadialGradient(-18,-21,25,0xa6ffffff,0x00ffffff,Shader.TileMode.CLAMP);
    final long born=SystemClock.uptimeMillis();
    boolean busy;
    Eyes(Context c){
      super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
      cloud.moveTo(-14,-33);
      cloud.cubicTo(-6,-39,8,-38,15,-31);
      cloud.cubicTo(21,-27,22,-29,29,-27);
      cloud.cubicTo(38,-24,41,-15,39,-6);
      cloud.cubicTo(38,1,44,5,40,15);
      cloud.cubicTo(36,24,30,23,26,28);
      cloud.cubicTo(20,37,10,39,2,35);
      cloud.cubicTo(-4,32,-8,29,-14,31);
      cloud.cubicTo(-24,35,-34,27,-36,17);
      cloud.cubicTo(-39,11,-35,7,-39,0);
      cloud.cubicTo(-44,-11,-39,-23,-29,-27);
      cloud.cubicTo(-22,-30,-20,-29,-14,-33);
      cloud.close();
    }
    @Override protected void onDraw(Canvas c){
      float w=getWidth(),h=getHeight(),s=Math.min(w/102f,h/103f);
      double t=(SystemClock.uptimeMillis()-born)/1000.0;
      float bob=(float)Math.sin(t*1.8)*2f;
      float sideways=(float)Math.sin(t*Math.PI*2/4.8)*14f;
      c.save();c.translate(w/2,h/2);c.scale(s,s);
      p.setColor(0x218094b8);c.drawOval(sideways-27,35,sideways+27,43,p);
      c.translate(sideways,-4+bob);
      p.setShader(fill);c.drawPath(cloud,p);p.setShader(glow);c.drawPath(cloud,p);p.setShader(null);
      float phase=(float)(t%4.1);
      float open=phase<.20f?.18f+.82f*(float)Math.abs(Math.cos(Math.PI*phase/.20)):1f;
      float gaze=(float)Math.sin(t*(busy?3.2:1.5))*1.8f;
      p.setColor(0xff15161c);
      c.drawOval(-15+gaze,-9-3.9f*open,-7+gaze,-9+3.9f*open,p);
      c.drawOval(3+gaze,-9-3.9f*open,11+gaze,-9+3.9f*open,p);
      c.restore();if(isShown())postInvalidateDelayed(34);
    }
  }
  class Backdrop extends View {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    Backdrop(Context c){super(c);}
    @Override protected void onDraw(Canvas c){
      c.drawColor(0xfffcfefd);
      p.setShader(new RadialGradient(0,getHeight()*0.20f,Math.max(1,getWidth()*0.70f),0xffd8eee7,0x00ffffff,Shader.TileMode.CLAMP));
      c.drawRect(0,0,getWidth(),getHeight(),p);p.setShader(null);p.setColor(0x36566960);
      int step=Math.max(1,d(25));for(int x=step/2;x<getWidth();x+=step)for(int y=step/2;y<getHeight();y+=step)c.drawCircle(x,y,d(1),p);
    }
  }
}
