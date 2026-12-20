package com.burk.local;

import java.net.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

final class YouTube {
  static final String HOME="https://www.youtube.com/";
  static final String APP="com.google.android.youtube";
  private static final Pattern REF=Pattern.compile("(?iu)(?:^|[^\\p{L}\\p{N}])(?:you\\s*tube|yutub)(?=$|[^\\p{L}\\p{N}])");
  private static final Pattern HANDLE=Pattern.compile("@[\\p{L}\\p{N}._\\p{Pd}·]{1,30}");
  private static final Pattern VIDEO=Pattern.compile("[A-Za-z0-9_-]{11}");
  private static final Pattern CHANNEL=Pattern.compile("UC[A-Za-z0-9_-]{22}");
  private static final Pattern STOP=Pattern.compile("(?iu)(?:^|\\s)(?:lütfen\\s+)?(?:bul(?:\\s+ve\\s+aç|up\\s+aç|ur\\s+musun)?|aç(?:ar\\s+mısın|abilir\\s+misin)?|oynat|çal|göster|ara(?:ştır)?|izlemek\\s+istiyorum|dinlemek\\s+istiyorum|bul\\s+bana)[.!? ]*$");
  private static final Set<String> NOISE=new HashSet<>(Arrays.asList("resmi","official","video","videolar","youtube","music","muzik","kanali","kanal","sarkisi","sarki","klip","clip","lyrics","hd","4k","hq","audio","topic"));
  static final class Command {
    final String q; final boolean channel;
    Command(String q,boolean c){this.q=q;channel=c;}
  }
  static boolean looksLike(String text){
    String f=WebSearch.fold(text);
    return (REF.matcher(text).find()&&(f.matches("(?s).*\\b(?:ac|ara|bul|oynat|cal|goster|izlemek|dinlemek)\\w*.*")||HOME_ONLY(f)))
      || (f.matches("(?s).*\\b(?:sarkisini|sarkiyi|kanalini)\\b.*")&&STOP.matcher(text).find())
      || !canonical(text).isEmpty();
  }
  private static boolean HOME_ONLY(String s){return s.matches("(?iu)\\s*(?:you\\s*tube|yutub)(?:['’]?[ui])?\\s*[.!?]*");}
  static Command parse(String input){
    String text=input.trim();
    String url=canonical(text);if(!url.isEmpty())return new Command(url,channelUrl(url));
    if(HOME_ONLY(WebSearch.fold(text)))return new Command("",false);
    Matcher r=REF.matcher(text);
    if(r.find())text=(text.substring(0,r.start())+" "+text.substring(r.end()).replaceFirst("(?iu)^['’]?(?:dan|den|tan|ten|da|de|ta|te|u|ü|i|ı)(?=\\s|$)","")).trim();
    text=text.replaceFirst("(?iu)^(?:lütfen|bana|aç|bul|ara|çal)\\s+","").trim();
    text=STOP.matcher(text).replaceFirst("").trim();
    text=text.replaceAll("(?iu)(?<=\\p{L})['’](?:n[ıiuü]n|[yn]?[ıiuü]|[dt][ae]n?)(?=\\s|$)","");
    boolean channel=Pattern.compile("(?iu)\\bkanal(?:ı|ını|ı\\s+adlı)?\\b").matcher(text).find();
    text=text.replaceFirst("(?iu)\\s+(?:kanalı|kanalını|kanal|şarkıyı|şarkısı|şarkısını|şarkı|videoyu|videosunu|videosu)\\s*$","").trim();
    text=text.replaceAll("^[\"“”'’ ]+|[\"“”'’.!? ]+$","").trim();
    return new Command(text,channel||HANDLE.matcher(text).matches());
  }
  static String enc(String q){try{return URLEncoder.encode(q,"UTF-8").replace("+","%20");}catch(java.io.UnsupportedEncodingException impossible){throw new AssertionError(impossible);}}
  static String fallback(Command c){
    String url=canonical(c.q);if(!url.isEmpty())return url;
    if(c.q.isEmpty())return HOME;
    if(HANDLE.matcher(c.q).matches())return HOME+"@"+enc(c.q.substring(1));
    return HOME+"results?search_query="+enc(c.q+(c.channel?" kanal":""));
  }
  static boolean channelUrl(String s){return s.startsWith(HOME+"@")||s.startsWith(HOME+"channel/")||s.startsWith(HOME+"c/")||s.startsWith(HOME+"user/");}
  static String canonical(String original){
    if(original==null||original.length()>600)return "";
    try{
      URI u=new URI(original.trim());String host=u.getHost();
      if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getRawUserInfo()!=null||u.getPort()!=-1)return "";
      host=host.toLowerCase(Locale.ROOT);
      String path=u.getPath(), id="";
      if(path==null)return "";
      if(host.equals("youtu.be"))id=path.substring(1);
      else if(host.equals("www.youtube.com")||host.equals("youtube.com")||host.equals("m.youtube.com")||host.equals("music.youtube.com")){
        if(path.equals("/watch")&&u.getRawQuery()!=null){
          for(String part:u.getRawQuery().split("&"))if(part.startsWith("v=")){id=part.substring(2);break;}
        }else if(path.startsWith("/shorts/")||path.startsWith("/live/"))id=path.split("/",-1)[2];
        else{
          String[] p=path.split("/",-1);
          if(p.length>1&&HANDLE.matcher(p[1]).matches())return HOME+"@"+enc(p[1].substring(1));
          if(p.length>2&&p[1].equals("channel")&&CHANNEL.matcher(p[2]).matches())return HOME+"channel/"+p[2];
          if(p.length>2&&(p[1].equals("c")||p[1].equals("user"))&&p[2].matches("[\\p{L}\\p{N}._-]{1,80}"))return HOME+p[1]+"/"+enc(p[2]);
        }
      }
      return VIDEO.matcher(id).matches()?HOME+"watch?v="+id:"";
    }catch(Exception e){return "";}
  }
  static Set<String> tokens(String q){
    Set<String> terms=new LinkedHashSet<>();
    for(String w:WebSearch.fold(q).split("[^\\p{L}\\p{N}]+"))if(w.length()>1&&!NOISE.contains(w))terms.add(w);
    return terms;
  }
  static String match(Command c,JSONObject response){
    JSONArray results=response.optJSONArray("results");
    Set<String> wanted=tokens(c.q);
    if(results==null||wanted.isEmpty()||(!c.channel&&wanted.size()<2))return "";
    String best="";int points=0;
    for(int i=0;i<results.length();i++){
      JSONObject r=results.optJSONObject(i);if(r==null||r.optDouble("score",0)<0.65)continue;
      String url=canonical(r.optString("url"));if(url.isEmpty()||channelUrl(url)!=c.channel)continue;
      Set<String> actual=tokens(r.optString("title"));
      if(!actual.containsAll(wanted))continue;
      int score=100-Math.max(0,actual.size()-wanted.size())*4+(int)(r.optDouble("score")*10);
      if(c.channel&&!actual.equals(wanted))continue;
      if(score>points){best=url;points=score;}
      else if(score==points&&!url.equals(best)){best="";}
    }
    return best;
  }
  static String lookup(Command c,String key)throws Exception{
    if(key.isEmpty()||c.q.isEmpty()||!canonical(c.q).isEmpty()||HANDLE.matcher(c.q).matches())return "";
    JSONObject p=WebSearch.request(c.q+(c.channel?" YouTube channel":" YouTube"),true)
      .put("include_domains",new JSONArray().put("youtube.com").put("youtu.be"));
    return match(c,WebSearch.json("https://api.tavily.com/search",key,p));
  }
}
