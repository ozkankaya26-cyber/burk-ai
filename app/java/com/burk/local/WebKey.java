package com.burk.local;
import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class WebKey {
  static final String ALIAS="BurkWebKey1";
  private static SecretKey key(boolean create)throws Exception{
    KeyStore s=KeyStore.getInstance("AndroidKeyStore");s.load(null);
    if(s.containsAlias(ALIAS))return (SecretKey)s.getKey(ALIAS,null);
    if(!create)return null;
    KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
    g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
    return g.generateKey();
  }
  static boolean configured(Context c){return configured(c,"sealed");}
  static boolean configured(Context c,String field){return c.getSharedPreferences("web",0).contains(field);}
  static String get(Context c)throws Exception{return get(c,"sealed");}
  static String get(Context c,String field)throws Exception{
    String stored=c.getSharedPreferences("web",0).getString(field,null);if(stored==null)return "";
    String[] p=stored.split(":",-1);if(p.length!=2)throw new IllegalStateException();
    SecretKey key=key(false);if(key==null)throw new IllegalStateException();
    Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.decode(p[0],Base64.NO_WRAP)));
    return new String(cipher.doFinal(Base64.decode(p[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
  }
  static void put(Context c,String value)throws Exception{put(c,"sealed",value);}
  static void put(Context c,String field,String value)throws Exception{
    android.content.SharedPreferences.Editor e=c.getSharedPreferences("web",0).edit();
    if(value.isEmpty()){e.remove(field).apply();return;}
    Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));
    String stored=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    e.putString(field,stored).apply();
  }
}
