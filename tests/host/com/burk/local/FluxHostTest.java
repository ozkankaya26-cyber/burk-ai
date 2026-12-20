package com.burk.local;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.imageio.ImageIO;
import org.json.*;
public final class FluxHostTest {
 static void check(boolean b,String detail){if(!b)throw new AssertionError(detail);}
 public static void main(String[] args)throws Exception{
   check(Flux.intent("Görsel üret: sisli bir İstanbul sokağı"),"button phrase");
   check(Flux.prompt("Görsel üret: sisli bir İstanbul sokağı").equals("sisli bir İstanbul sokağı"),"strip leading command");
   check(Flux.prompt("bir UFO görseli oluştur").equals("bir UFO"),"trailing command");
   check(!Flux.intent("YouTube’da Barış Manço çal"),"not image");
   check(Flux.accountOK("0123456789abcdef0123456789ABCDEF"),"account");
   check(!Flux.accountOK("some/account"),"reject route modification");
   check(!Flux.tokenOK("prefix\r\nAuthorization:"),"reject header injection");
   ByteArrayOutputStream out=new ByteArrayOutputStream();
   ImageIO.write(new BufferedImage(2,2,BufferedImage.TYPE_INT_RGB),"jpeg",out);
   byte[] jpeg=out.toByteArray();
   JSONObject response=new JSONObject().put("success",true).put("result",new JSONObject().put("image",Base64.getEncoder().encodeToString(jpeg)));
   Flux.Result r=Flux.parse(response.toString().getBytes(StandardCharsets.UTF_8));
   check(r.mime.equals("image/jpeg")&&Arrays.equals(r.data,jpeg),"Cloudflare wrapped image");
   check(ImageIO.read(new ByteArrayInputStream(r.data)).getWidth()==2,"renderable image");
   check(Flux.parse(jpeg).mime.equals("image/jpeg"),"binary image");
   try{Flux.parse("{\"success\":false}".getBytes(StandardCharsets.UTF_8));throw new AssertionError("error treated as image");}catch(IOException expected){}
   check(Flux.payload("bulut").getInt("steps")==4,"documented steps");
   check(Flux.error(429).contains("kota"),"quota message");
   System.out.println("FLUX tests passed.");
 }
}
