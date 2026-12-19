package com.burk.local;

import java.text.Normalizer;
import java.util.Locale;

final class Identity {
  private static String normalized(String input) {
    return Normalizer.normalize(input,Normalizer.Form.NFKC)
      .toLowerCase(Locale.forLanguageTag("tr-TR")).replace('ı','i')
      .replaceAll("[^\\p{L}\\p{N}]+"," ").trim().replaceAll("\\s+"," ");
  }

  static String label() {return "Ben Burk, telefonundaki yapay zekâ asistanın.";}

  static String answer(String input) {
    String q=normalized(input);
    if(q.matches("(sen |peki |hey )?(kimsin|sen kimsin|adin ne|ismin ne|adin nedir|ismin nedir|görevin ne|adinin ne olduğunu söyler misin|kendini tanit|kendini tanitir misin|sana nasil hitap edeyim|meta misin|sen meta misin|burk musun|sen burk musun|meta misin yoksa burk musun)"))return label();
    return null;
  }
}
