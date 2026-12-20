package android.text;
public final class Html {
  public static final int FROM_HTML_MODE_LEGACY=0;
  public static CharSequence fromHtml(String input,int mode){return input.replaceAll("<[^>]+>"," ");}
}
