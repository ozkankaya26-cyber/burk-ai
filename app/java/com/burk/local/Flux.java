package com.burk.local;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
final class Flux {
  static final String MODEL="@cf/black-forest-labs/flux-1-schnell";
  static final int LIMIT=8*1024*1024;
  static final Pattern HEAD=Pattern.compile("(?iu)^\\s*(?:bana\\s+)?(?:(?:bir\\s+)?(?:görsel|resim)(?:i)?(?:\\s+(?:üret|oluştur|çiz))(?:\\s*[:;,.-]\\s*|\\s+|$))");
  static final Pattern TAIL=Pattern.compile("(?iu)\\s+(?:bir\\s+)?(?:görsel|resim)(?:i|ini)?(?:\\s+(?:üret|oluştur|çiz))(?=[.!? ]*$)[.!? ]*$");
  static boolean intent(String s){return HEAD.matcher(s).find()||TAIL.matcher(s).find();}
  static String prompt(String s){return TAIL.matcher(HEAD.matcher(s).replaceFirst("")).replaceFirst("").trim();}
  static boolean accountOK(String s){return s.matches("[a-fA-F0-9]{32}");}
  static boolean tokenOK(String s){return s.matches("[a-zA-Z0-9_-]{25,160}");}
  static JSONObject payload(String prompt)throws JSONException{return new JSONObject().put("prompt",prompt).put("steps",4);}
  static final class Result {
    final byte[] data; final String mime;
    Result(byte[] d,String m){data=d;mime=m;}
  }
  static Result parse(byte[] data)throws Exception {
    if(data.length==0||data.length>LIMIT)throw new IOException("Görsel yanıtı boş veya çok büyük.");
    if(data[0]!= (byte)0xff && data[0]!=(byte)0x89){
      JSONObject response=new JSONObject(new String(data,StandardCharsets.UTF_8));
      if(response.has("success")&&!response.optBoolean("success"))throw new IOException("Cloudflare görsel üretemedi.");
      JSONObject result=response.optJSONObject("result");
      String base=(result==null?response:result).optString("image");
      if(base.isEmpty()||base.length()>LIMIT)throw new IOException("Cloudflare bir görsel döndürmedi.");
      data=Base64.getDecoder().decode(base);
    }
    if(data.length>=4&&data[0]==(byte)0xff&&data[1]==(byte)0xd8&&data[2]==(byte)0xff)return new Result(data,"image/jpeg");
    if(data.length>=8&&data[0]==(byte)0x89&&data[1]==0x50&&data[2]==0x4e&&data[3]==0x47&&data[4]==13&&data[5]==10&&data[6]==26&&data[7]==10)return new Result(data,"image/png");
    throw new IOException("Yanıt tanınan bir görsel değil.");
  }
  static String error(int status){
    if(status==401||status==403)return "Cloudflare yetki vermedi. Account ID ve Workers AI anahtarını kontrol et.";
    if(status==429||status==402)return "Cloudflare kota veya plan sınırına ulaştı. Ücretli plana geçmek gerekmez; kotanın yenilenmesini bekle.";
    if(status==400||status==422)return "Cloudflare tarifi işleyemedi. Daha kısa veya farklı bir tarif dene.";
    return "Cloudflare şu anda görsel üretemedi (HTTP "+status+").";
  }
  static Result generate(String account,String token,String prompt)throws Exception{
    if(!accountOK(account)||!tokenOK(token))throw new IOException("Önce Cloudflare bağlantısını ayarla.");
    if(prompt.isEmpty()||prompt.length()>1000)throw new IOException("Görsel tarifini 1–1000 karakterle yaz.");
    HttpsURLConnection c=(HttpsURLConnection)new URL("https://api.cloudflare.com/client/v4/accounts/"+account+"/ai/run/"+MODEL).openConnection();
    try{
      c.setRequestMethod("POST");c.setInstanceFollowRedirects(false);c.setConnectTimeout(8_000);c.setReadTimeout(45_000);
      c.setDoOutput(true);c.setRequestProperty("Authorization","Bearer "+token);
      c.setRequestProperty("Content-Type","application/json; charset=utf-8");
      c.setRequestProperty("Accept","application/json, image/jpeg, image/png");
      byte[] request=payload(prompt).toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(request.length);
      try(OutputStream out=c.getOutputStream()){out.write(request);}
      int status=c.getResponseCode();if(status!=200)throw new IOException(error(status));
      try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
        byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1){
          if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
          if(out.size()+n>LIMIT)throw new IOException("Cloudflare görsel yanıtı çok büyük.");
          out.write(b,0,n);
        }
        return parse(out.toByteArray());
      }
    }finally{c.disconnect();}
  }
}
