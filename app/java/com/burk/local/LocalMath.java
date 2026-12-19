package com.burk.local;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Locale;
import java.util.regex.*;

final class LocalMath {
  private static final String N="(-?[0-9]{1,12}(?:[,.][0-9]{1,8})?|sıfır|bir|iki|üç|dört|beş|altı|yedi|sekiz|dokuz|on)";
  private static final Pattern FORM=Pattern.compile("^"+N+"\\s*(artı|eksi|çarpı|bölü|[+−×÷*/-])\\s*"+N+"(?:\\s*(?:kaç(?:tır| eder| olur)?|=))?\\s*[?.!]*$");
  private static final String[] WORDS={"sıfır","bir","iki","üç","dört","beş","altı","yedi","sekiz","dokuz","on"};
  private static BigDecimal num(String text){
    for(int i=0;i<WORDS.length;i++)if(WORDS[i].equals(text))return BigDecimal.valueOf(i);
    return new BigDecimal(text.replace(',','.'));
  }
  static String answer(String question){
    Matcher m=FORM.matcher(question.trim().toLowerCase(new Locale("tr","TR")));
    if(!m.matches())return null;
    BigDecimal x=num(m.group(1)),y=num(m.group(3)),r;
    switch(m.group(2)) {
      case "artı": case "+": r=x.add(y);break;
      case "eksi": case "-": case "−": r=x.subtract(y);break;
      case "çarpı": case "*": case "×":r=x.multiply(y);break;
      default:
        if(y.signum()==0)return "Sıfıra bölme tanımsızdır.";
        r=x.divide(y,MathContext.DECIMAL64);
    }
    return "Sonuç: "+r.stripTrailingZeros().toPlainString().replace('.',',')+".";
  }
}
