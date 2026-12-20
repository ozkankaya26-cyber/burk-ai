package com.burk.local;
import java.util.*;
import org.json.*;
public final class WebSearchHostTest {
 static void check(boolean condition,String description){if(!condition)throw new AssertionError(description);}
 public static void main(String[] args)throws Exception{
    check(WebSearch.requested("Şah İbrahim Veli Ocağı'nı araştır"),"research intent");
    check(WebSearch.requested("İnternetten bunu bul bana"),"web intent");
    check(!WebSearch.requested("Bugün nasılsın?"),"normal offline intent");
    check(WebSearch.plainQuery("İnternetten Şah İbrahim Veli Ocağı araştır").equals("Şah İbrahim Veli Ocağı"),"keep exact name");
    Map<String,WebSearch.Hit> list=new LinkedHashMap<>();
    WebSearch.add(list,"Şah İbrahim Veli Ocağı","https://dergipark.org.tr/tr/pub/ornek","Alevi ocakları");
    WebSearch.add(list,"Şah İbrahim Veli Ocağı","https://www.dergipark.org.tr/tr/pub/ornek?from=1","Alevi ocakları");
    WebSearch.add(list,"Dede Garkın Ocağı","https://test.example.com/dede-garkin","Alevi ocakları");
    WebSearch.add(list,"Şah İbrahim Veli Ocağı","javascript:alert(1)","Alevi ocakları");
    check(list.size()==2,"safe links and deduplication");
    check(WebSearch.select("Şah İbrahim Veli Ocağını",list.values()).size()==1,"reject unrelated lineage");
    check(WebSearch.select("\"Şah İbrahim Veli Ocağı\"",list.values()).size()==1,"quoted name");
    check(WebSearch.select("Hayali Örnek Ocağı",list.values()).isEmpty(),"no invented match");
    check(WebSearch.request("a",false).getString("search_depth").equals("advanced"),"deep request config");
    Map<String,WebSearch.Hit> tavily=new LinkedHashMap<>();
    WebSearch.parseTavily(new JSONObject("{\"results\":[{\"title\":\"Şah İbrahim Veli Ocağı\",\"url\":\"https://www.example.org/ocak\",\"content\":\"Kamu kaynağı örneği\"}]}"),tavily);
    check(tavily.size()==1,"Tavily JSON parsing");
    if(args.length>0){
      String live=new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[0])),java.nio.charset.StandardCharsets.UTF_8);
      Map<String,WebSearch.Hit> academic=new LinkedHashMap<>();
      WebSearch.parseCrossref(new JSONObject(live),academic);
      java.util.List<WebSearch.Hit> filtered=WebSearch.select("Şah İbrahim Veli Ocağı",academic.values());
      check(!filtered.isEmpty()&&filtered.size()<academic.size(),"live academic payload: reject unrelated records");
      for(WebSearch.Hit h:filtered)System.out.println(h.title+" | "+h.url);
    }
    System.out.println("WebSearch checks passed.");
 }
}
