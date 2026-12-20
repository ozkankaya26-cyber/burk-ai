package com.burk.local;
import org.json.*;
public final class YouTubeHostTest {
 static void equal(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
 static JSONObject result(String title,String url)throws Exception{return new JSONObject().put("title",title).put("url",url).put("score",0.95);}
 public static void main(String[] args)throws Exception{
   equal(YouTube.looksLike("YouTube’u aç"),true);
   equal(YouTube.fallback(YouTube.parse("YouTube’u aç")),YouTube.HOME);
   equal(YouTube.looksLike("YouTube’dan Sezen Aksu Gülümse’yi aç"),true);
   equal(YouTube.parse("YouTube’dan Sezen Aksu Gülümse’yi aç").q,"Sezen Aksu Gülümse");
   equal(YouTube.parse("Barış Manço’nun Gülpembe şarkısını çal").q,"Barış Manço Gülpembe");
   equal(YouTube.looksLike("YouTube nedir?"),false);
   equal(YouTube.looksLike("YouTube’dan Evrenin Ötesi kanalını bul"),true);
   YouTube.Command channel=YouTube.parse("YouTube’dan Evrenin Ötesi kanalını bul");
   equal(channel.q,"Evrenin Ötesi");
   equal(channel.channel,true);
   equal(YouTube.fallback(channel),"https://www.youtube.com/results?search_query=Evrenin%20%C3%96tesi%20kanal");
   equal(YouTube.fallback(YouTube.parse("@SezenAksu")),YouTube.HOME+"@SezenAksu");
   equal(YouTube.canonical("https://www.youtube.com.evil.test/watch?v=abcdefghijk"),"");
   equal(YouTube.canonical("https://www.youtube.com/redirect?q=https://bad.test"),"");
   equal(YouTube.canonical("https://youtu.be/abcdefghijk?si=tracking"),YouTube.HOME+"watch?v=abcdefghijk");
   JSONObject search=new JSONObject().put("results",new JSONArray()
     .put(result("Evrenin Ötesi",YouTube.HOME+"watch?v=abcdefghijk"))
     .put(result("Evrenin Ötesi",YouTube.HOME+"@EvreninOtesi"))
     .put(result("Evrenin Ötesi Belgeseller",YouTube.HOME+"@belgesel")));
   equal(YouTube.match(channel,search),YouTube.HOME+"@EvreninOtesi");
   search.getJSONArray("results").put(result("Evrenin Ötesi",YouTube.HOME+"@EvreninOtesi2"));
   equal(YouTube.match(channel,search),"");
   System.out.println("YouTube command and matching checks passed.");
 }
}
