package com.burk.local;
import java.util.Locale;
final class MediaPrompt {
  static String build(String input,boolean video){
    String s=input.toLowerCase(Locale.forLanguageTag("tr-TR"));
    if(!video && (s.startsWith("bu fotoğraftaki şeklin rengi")||s.matches("(rengi|bu ne renk|ne renk|hangi renk)( nedir)?[? ]*")))
      return "What color is the main visible object? Answer briefly.";
    if(!video && s.matches("(şekli nedir|bu hangi şekil|şekli ne)[? ]*"))
      return "Describe the main visible shape in a few words.";
    if(video&&(s.startsWith("bu videodan seçilen karelerde ne görüyorsun")||s.matches("(bu videoyu özetle|videoyu özetle|ne oluyor|bu videoyu anlat)[? .]*")))
      return "The images are sampled video frames in chronological order. Describe briefly what is visible and what changes between them.";
    if(!video&&(s.startsWith("bu fotoğrafta ne görüyorsun")||s.matches("(bu fotoğrafı anlat|bu görseli anlat|fotoğrafta ne var|ne görüyorsun)[? .]*")))
      return "Describe the image in one short sentence. Only mention things you can see.";
    return "Answer this question based on the visible "+(video?"sampled frames":"image")+
      ". Do not repeat the question. If you cannot answer, briefly describe what is visible. Question: "+input;
  }
}
