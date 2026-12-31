package app.neverleak.android;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class FxRates {
  static final String ENDPOINT=FxPolicy.ENDPOINT, SOURCE="https://www.exchangerate-api.com";
  static final long HOUR=3600000L, DAY=24*HOUR;
  static final AtomicBoolean BUSY=new AtomicBoolean(false);
  private static volatile HttpsURLConnection active;
  static SharedPreferences p(Context c){return Vault.prefs(c);}
  static String base(Context c){String v=p(c).getString("fxBase","CNY");return FxCurrency.known(v)?v:"CNY";}
  static boolean enabled(Context c){return FxPolicy.enabled(p(c).contains("fxOnline")?p(c).getBoolean("fxOnline",false):null);}
  static long date(Context c){return p(c).getLong("fxDate",0);}
  static boolean stale(Context c){return date(c)>0&&FxPolicy.expired(System.currentTimeMillis(),date(c),p(c).getLong("fxNext",0));}
  static boolean due(Context c,boolean manual){return FxPolicy.due(enabled(c),manual,System.currentTimeMillis(),date(c),p(c).getLong("fxNext",0),p(c).getLong("fxAttempt",0));}
  static JSONObject cached(Context c){try{return new JSONObject(p(c).getString("fxFeed","{}"));}catch(JSONException e){return new JSONObject();}}
  static String manual(Context c,String code){return "CNY".equals(code)?"1":p(c).getString("fxManual."+code,"");}
  static String effective(Context c,String code){String v=manual(c,code);return !v.isEmpty()?v:cached(c).optString(code);}
  static JSONObject effective(Context c){JSONObject result=cached(c);for(String code:FxCurrency.CODES){String m=manual(c,code);if(!m.isEmpty())Core.put(result,code,m);}return result;}
  static boolean usesFeed(Context c){return date(c)>0 && cached(c).length()>1;}
  static JSONObject math(String fn,Object...kv)throws Exception{
    JSONObject cmd=Core.obj(kv);Core.put(cmd,"op","fxMath");Core.put(cmd,"fn",fn);return Core.ask(cmd,Core.EMPTY);
  }
  static String normalized(String rate)throws Exception{return math("normalize","rate",rate).getString("rate");}
  static void manual(Context c,String code,String raw)throws Exception{
    if(!FxCurrency.known(code)||code.equals("CNY"))throw new IllegalArgumentException("未知币种");
    String v=raw.trim();SharedPreferences.Editor e=p(c).edit();if(v.isEmpty())e.remove("fxManual."+code).remove("fxManualAt."+code);
    else e.putString("fxManual."+code,normalized(v)).putLong("fxManualAt."+code,System.currentTimeMillis());
    if(!e.commit())throw new IOException("无法保存汇率设置");
  }
  static final class Snapshot{final JSONObject quotes;final long published,next;Snapshot(JSONObject q,long t,long n){quotes=q;published=t;next=n;}}
  static Snapshot parse(byte[] input,long now)throws Exception{
    JSONObject p=Core.ask(Core.obj("op","fxFeed","now",now),input);
    return new Snapshot(p.getJSONObject("quotes"),p.getLong("published"),p.getLong("next"));
  }
  static void fetch(Context c,long generation,boolean manual)throws Exception{
    SharedPreferences p=p(c);if(!enabled(c)||p.getLong("fxGeneration",0)!=generation)throw new IOException("汇率联网已关闭");
    long now=System.currentTimeMillis();
    if(!due(c,manual))throw new IOException("行情尚未到刷新时间");
    if(!p.edit().putLong("fxAttempt",now).commit())throw new IOException("无法保存汇率设置");
    HttpsURLConnection conn=(HttpsURLConnection)new URL(ENDPOINT).openConnection();
    conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);conn.setConnectTimeout(5000);conn.setReadTimeout(7000);conn.setRequestProperty("Accept","application/json");
    Snapshot snap;active=conn;
    try{if(!enabled(c)||p.getLong("fxGeneration",0)!=generation)throw new IOException("汇率联网已关闭");int status=conn.getResponseCode();if(status!=200)throw new IOException(status==429?"行情请求受限":"行情服务暂不可用");
      if(conn.getContentLengthLong()>131072)throw new IOException("行情响应过大");
      try(InputStream in=conn.getInputStream()){snap=parse(Vault.take(in,131072),now);}
    }finally{conn.disconnect();active=null;}
    synchronized(FxRates.class){
      if(!enabled(c)||p.getLong("fxGeneration",0)!=generation)throw new IOException("汇率联网已关闭");
      if(!FxPolicy.accept(enabled(c),generation,p.getLong("fxGeneration",0),date(c),snap.published))throw new IOException("行情早于现有缓存");
      if(!p.edit().putString("fxFeed",snap.quotes.toString()).putLong("fxDate",snap.published).putLong("fxNext",snap.next).remove("fxFailed").commit())throw new IOException("无法保存汇率设置");
    }
  }
  static synchronized void enable(Context c,boolean on){p(c).edit().putBoolean("fxOnline",on).putLong("fxGeneration",p(c).getLong("fxGeneration",0)+1).apply();if(!on&&active!=null){try{active.disconnect();}catch(RuntimeException ignored){}}}
  private FxRates(){}
}
