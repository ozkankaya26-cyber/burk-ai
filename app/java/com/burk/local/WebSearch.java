package com.burk.local;

import android.text.Html;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;

final class WebSearch {
  private static final Locale TR = new Locale("tr","TR");
  private static final Pattern REQUEST = Pattern.compile("(?iu)\\b(?:internetten|internette|webden|webde|çevrimiçi)\\b|\\baraştır(?:ır|abilir|ma)?\\b|\\bbul(?:abilir|ur)?\\s+(?:bana|musun)\\b|\\b(?:bana bul|bul bana)\\b|\\bbul\\p{Punct}*$");
  private static final Set<String> STOP = new HashSet<>(Arrays.asList("alevi","alevilik","ocak","ocağı","ocağını","ocagini","ocagı","hakkında","hakkinda","web","araştır","araştırma","internetten","internette","webden","webde","bir","için","icin","bana","bunu","nedir","kimdir","olan","olarak","bilgi","bul","lütfen","lutfen","kaynak","kaynaklar","kaynakları","ver","mısın","misin","musun","ve","ile","mi","mı","mu","mü","yap","anlat","ayrıntılı","derin"));
  static boolean requested(String q){return REQUEST.matcher(q).find();}
  static String fold(String s){
    return Normalizer.normalize(s.toLowerCase(TR),Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('ı','i');
  }
  static String clean(String s,int limit){
    if(s==null)return "";
    s=Html.fromHtml(s.replaceAll("(?is)<(script|style)\\b[^>]*>.*?</\\1>"," "),Html.FROM_HTML_MODE_LEGACY).toString()
      .replaceAll("[\\p{Cc}\\p{Cf}\\p{Z}]+"," ").trim();
    return s.length()>limit?s.substring(0,limit)+"…":s;
  }
  static String plainQuery(String q){
    return q.trim().replaceFirst("(?iu)^(?:internette[n]?|webde[n]?)\\s+","")
      .replaceFirst("(?iu)\\s+(?:araştır(?:ır mısın|abilir misin)?|bul(?: bana|ur musun|abilir misin)?|hakkında bilgi ver)\\s*[.?!]*$","")
      .trim();
  }
  static final class Hit {
    final String title,url,snippet,host;
    Hit(String t,String u,String s,String h){title=t;url=u;snippet=s;host=h;}
  }
  static final class Report {
    final List<Hit> hits; final boolean academic; final String note;
    Report(List<Hit> h,boolean a,String n){hits=h;academic=a;note=n;}
  }
  static String safeUrl(String s){
    try{
      URI u=new URI(s.trim());
      if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||u.getPort()!=-1)return "";
      String h=u.getHost().toLowerCase(Locale.ROOT);
      if(!h.contains(".")||h.matches("[0-9.]+")||h.endsWith(".local")||h.endsWith(".localhost")||h.endsWith(".internal")||h.endsWith(".test"))return "";
      return u.toASCIIString();
    }catch(Exception e){return "";}
  }
  static void add(Map<String,Hit> out,String title,String url,String content){
    String safe=safeUrl(url),t=clean(title,180),s=clean(content,950);
    if(safe.isEmpty()||t.isEmpty())return;
    URI u=URI.create(safe);
    String host=u.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.","");
    String path=u.getPath()==null?"":u.getPath().replaceFirst("/$","");
    String id=host+path+(path.isEmpty()&&u.getQuery()!=null?"?"+u.getQuery():"");
    out.putIfAbsent(id,new Hit(t,safe,s,host));
  }
  static List<Hit> select(String q,Collection<Hit> all){
    boolean ocak=Pattern.compile("(?iu)alevi|oca[ğgıi]|ocak").matcher(q).find();
    LinkedHashSet<String> terms=new LinkedHashSet<>();
    for(String w:fold(q).split("[^\\p{L}\\p{N}]+"))if(w.length()>=3&&!STOP.contains(w))terms.add(w);
    String exact="";
    Matcher quoted=Pattern.compile("[\"“](.{2,100}?)[\"”]").matcher(q);if(quoted.find())exact=fold(quoted.group(1));
    ArrayList<Hit> strong=new ArrayList<>(); Map<Hit,Integer> scores=new HashMap<>();
    for(Hit h:all){
      String title=fold(h.title), hay=title+" "+fold(h.snippet);
      if(ocak&&!(hay.contains("alevi")||hay.contains("bekta")||hay.contains("kizilbas")||hay.contains("ocag")||hay.contains("ocak")))continue;
      if(!exact.isEmpty()&&!hay.contains(exact))continue;
      int found=0, points=0;
      for(String t:terms){
        String stem=t.replaceFirst("(larin|lerin|inin|unun|indan|inden|ini|unu|nin|nun)$","");
        if(stem.length()<4)stem=t;
        if(hay.contains(stem)){found++;points+=title.contains(stem)?3:1;}
      }
      if(!terms.isEmpty()&&found<(ocak&&terms.size()<=3?terms.size():Math.max(1,(terms.size()+1)/2)))continue;
      if(h.host.endsWith(".edu.tr")||h.host.endsWith(".gov.tr")||h.host.equals("dergipark.org.tr")||h.host.endsWith(".isam.org.tr"))points+=2;
      scores.put(h,points);strong.add(h);
    }
    strong.sort((a,b)->Integer.compare(scores.get(b),scores.get(a)));
    ArrayList<Hit> result=new ArrayList<>(); Map<String,Integer> hosts=new HashMap<>();
    for(Hit h:strong){int n=hosts.getOrDefault(h.host,0);if(n>=2)continue;result.add(h);hosts.put(h.host,n+1);if(result.size()==5)break;}
    return result;
  }
  static JSONObject request(String query,boolean secondary)throws JSONException{
    JSONObject p=new JSONObject().put("query",query).put("search_depth",secondary?"basic":"advanced")
      .put("max_results",8).put("include_answer",false).put("include_images",false).put("include_raw_content",false).put("auto_parameters",false);
    if(!secondary)p.put("chunks_per_source",3);
    return p;
  }
  static void parseTavily(JSONObject root,Map<String,Hit> out){
    JSONArray a=root.optJSONArray("results");if(a==null)return;
    for(int i=0;i<a.length();i++){JSONObject j=a.optJSONObject(i);if(j!=null)add(out,j.optString("title"),j.optString("url"),j.optString("content"));}
  }
  static void parseCrossref(JSONObject root,Map<String,Hit> out){
    JSONObject m=root.optJSONObject("message");JSONArray a=m==null?null:m.optJSONArray("items");if(a==null)return;
    for(int i=0;i<a.length();i++){
      JSONObject j=a.optJSONObject(i);if(j==null)continue;
      JSONArray titles=j.optJSONArray("title"); String title=titles==null?"":titles.optString(0);
      JSONArray journals=j.optJSONArray("container-title");String journal=journals==null?"":journals.optString(0);
      String snippet=j.optString("abstract");if(snippet.isEmpty())snippet=journal.isEmpty()?"Yayın özeti bu dizinde yok.":"Yayın: "+journal+". Özet bu dizinde yok.";
      add(out,title,j.optString("URL"),snippet);
    }
  }
  static JSONObject json(String url,String key,JSONObject query)throws Exception{
    HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
    try{
      c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(12000);c.setRequestProperty("Accept","application/json");
      c.setRequestProperty("User-Agent","BurkAI/1.3 (Android public research)");
      if(query!=null){
        c.setRequestMethod("POST");c.setDoOutput(true);
        c.setRequestProperty("Authorization","Bearer "+key);c.setRequestProperty("Content-Type","application/json; charset=utf-8");
        byte[] b=query.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(b.length);
        try(OutputStream out=c.getOutputStream()){out.write(b);}
      }
      int code=c.getResponseCode();if(code!=200)throw new IOException("HTTP "+code);
      try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
        byte[] b=new byte[8192];int n;
        while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();if(out.size()+n>1_000_000)throw new IOException("response too large");out.write(b,0,n);}
        return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
      }
    }finally{c.disconnect();}
  }
  static Report run(String query,String key)throws Exception{
    String q=plainQuery(query);if(q.length()<3)q=query.trim();
    final Map<String,Hit> hits=new LinkedHashMap<>();
    boolean academic=key.isEmpty();
    String note="";
    if(!academic){
      try{
        parseTavily(json("https://api.tavily.com/search",key,request(q,false)),hits);
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        String more=q+(Pattern.compile("(?iu)alevi|oca[ğgıi]|ocak").matcher(q).find()?" Alevilik ocak akademik makale tarih":" güvenilir kaynak özgün belge");
        try{parseTavily(json("https://api.tavily.com/search",key,request(more,true)),hits);}catch(Exception e){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();note="İkinci arama tamamlanamadı.";}
      }catch(Exception e){
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
        String err=e.getMessage()==null?"":e.getMessage();
        note=err.matches("HTTP (401|403|429|432|433)")?"Genel web araması anahtar veya kota nedeniyle açılamadı.":"Genel web araması tamamlanamadı.";
        academic=true;
      }
    }
    if(academic){
      if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
      try{parseCrossref(json("https://api.crossref.org/works?rows=12&query.bibliographic="+URLEncoder.encode(q,"UTF-8"),"",null),hits);}
      catch(Exception e){throw new IOException(note.isEmpty()?"Akademik dizine erişilemedi. İnternet bağlantısını kontrol et.":note+" Akademik dizine de erişilemedi.");}
    }
    return new Report(select(q,hits.values()),academic,note);
  }
}
