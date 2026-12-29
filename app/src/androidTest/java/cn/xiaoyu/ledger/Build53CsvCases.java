package cn.xiaoyu.ledger;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.widget.ListView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import org.json.JSONObject;

/** An empty disposable emulator only. The picker result is supplied by an ActivityMonitor;
 * the Uri, provider bytes, production activity callback, native export and ledger file are real. */
final class Build53CsvCases {
  private static String tr(String z,String e){return Lang.either(z,e);}
  private static IntentFilter documents() throws Exception {
    IntentFilter f=new IntentFilter(Intent.ACTION_CREATE_DOCUMENT);f.addCategory(Intent.CATEGORY_OPENABLE);
    f.addDataType("text/csv");return f;
  }
  private static void save(MainActivity a,JSONObject q)throws Exception {Core.save(a,q,Core.EMPTY);}
  private static JSONObject acc(String id,String name,String date){return Core.obj("op","account","id",id,"name",name,"style",2,"amount","100","day",date);}
  private static JSONObject out(String id,String a,String day,String note){return Core.obj("op","row","id",id,"kind","out","a",a,"b","","cat","餐饮","amount","12.34","day",day,"note",note);}
  private static byte[] read(ContentResolver cr,Uri uri)throws Exception {
    try(InputStream stream=cr.openInputStream(uri); ByteArrayOutputStream buf=new ByteArrayOutputStream()){
      if(stream==null)throw new AssertionError("No content stream");
      byte[] b=new byte[4096];int n;
      while((n=stream.read(b))!=-1){if(buf.size()+n>65536)throw new AssertionError("Unexpected export size");buf.write(b,0,n);}
      return buf.toByteArray();
    }
  }
  private static void open(Build50Smoke t)throws Exception{
    t.ui(()->t.a.tools.backupMenu());t.tap(tr("导出 CSV 表格","Export CSV"));
    t.await("CSV filters",()->t.find(t.top(),tr("日期范围","Date range"))!=null&&t.find(t.top(),tr("全部账户","All accounts"))!=null);
  }
  static void run(Build50Smoke t)throws Exception {
    final MainActivity a=t.a;
    t.stage="explicit disposable empty emulator only";
    t.ui(()->t.check(t.disposable53 && (Build.FINGERPRINT.contains("generic") || Build.MODEL.contains("sdk"))));
    t.ui(()->t.check(a.loaded&&!a.locked&&!a.hidden&&!a.saving&&a.byId.isEmpty()));
    t.check(Build.VERSION.SDK_INT>=29);
    LocalDate today=LocalDate.now();String d=today.toString(),old=today.minusMonths(2).withDayOfMonth(1).toString();
    save(a,acc("csv53a","=QA, \"A\"",old));save(a,acc("csv53b","QA B",old));
    save(a,out("csv53out","csv53a",d,"=1+1"));save(a,out("csv53other","csv53b",d,"filter-account-out"));
    save(a,out("csv53old","csv53a",old,"filter-date-out"));
    save(a,Core.obj("op","row","id","csv53move","kind","move","a","csv53a","b","csv53b","cat","转账","amount","5.00","fee","0.50","day",d,"note","transfer-once"));
    t.ui(()->a.refresh(false));t.await("CSV fixture ready",()->a.byId.containsKey("csv53a")&&!a.saving);
    byte[] before=Vault.read(Vault.file(a));long version=Core.ask(Core.obj("op","formatTransition"),Core.EMPTY).getLong("live");
    String go=tr("继续导出","Continue"), confirm=tr("选择保存位置","Choose destination");
    Instrumentation.ActivityMonitor cancel=t.addMonitor(documents(),new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null),true);
    try{
      open(t);t.tap(go);t.await("explicit plaintext warning",()->t.find(t.top(),tr("导出明文文件？","Export an unencrypted file?"))!=null);
      t.check(cancel.getHits()==0);t.tap(Lang.t("取消"));t.check(cancel.getHits()==0);
      t.tap(go);t.tap(confirm);t.await("SAF cancellation",()->cancel.getHits()==1);
      t.check(Arrays.equals(before,Vault.read(Vault.file(a))));
    }finally{t.removeMonitor(cancel);}
    ContentResolver cr=a.getContentResolver();
    ContentValues metadata=new ContentValues();metadata.put(MediaStore.MediaColumns.DISPLAY_NAME,"NeverLeak-synthetic-csv53-"+System.nanoTime()+".csv");
    metadata.put(MediaStore.MediaColumns.MIME_TYPE,"text/csv");metadata.put(MediaStore.MediaColumns.IS_PENDING,1);
    Uri doc=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,metadata);t.check(doc!=null);
    // Materialize the empty document as the system picker does, before the async writer starts.
    try(java.io.OutputStream empty=cr.openOutputStream(doc,"wt")){t.check(empty!=null);}

    Instrumentation.ActivityMonitor ok=t.addMonitor(documents(),new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(doc)),true);
    try{
      open(t);
      t.tap(tr("全部账户","All accounts"));t.await("account selector",()->t.list(t.top())!=null);
      t.ui(()->{ListView list=t.list(t.top());int idx=-1;
        for(int i=1;i<list.getCount();i++){Object position=list.getAdapter().getItem(i); if(position instanceof Integer){int pos=(Integer)position; if(pos>0 && pos<=a.accounts.length() && "csv53a".equals(a.accounts.optJSONObject(pos-1).optString("id")))idx=i;}}
        t.check(idx>=0);list.performItemClick(list.getChildAt(idx),idx,list.getAdapter().getItemId(idx));});
      t.tap(go);t.tap(confirm);t.await("explicit SAF create document was handled",()->ok.getHits()==1);
      byte[] result;long deadline=SystemClock.elapsedRealtime()+15000;
      do{result=read(cr,doc);if(result.length>3&&new String(result,StandardCharsets.UTF_8).contains("'=1+1"))break;SystemClock.sleep(80);}while(SystemClock.elapsedRealtime()<deadline);
      t.await("export finished",()->!a.saving);
      String csv=new String(result,StandardCharsets.UTF_8);t.stage="real CSV content/immutability";
      t.check(csv.startsWith("\ufeff")&&csv.endsWith("\r\n")&&csv.split("\r\n").length==3);
      t.check(csv.contains("\"'=QA, \"\"A\"\"\"")&&csv.contains("\"'=1+1\"")&&csv.contains("12.34"));
      t.check(csv.indexOf("\"csv53move\"")==csv.lastIndexOf("\"csv53move\"")&&csv.contains("\"csv53move\""));
      t.check(csv.contains(",5.00,\"CNY\",0.50,,0.50\r\n")&&!csv.contains("filter-date-out")&&!csv.contains("filter-account-out"));
      t.check(Arrays.equals(before,Vault.read(Vault.file(a)))&&Core.ask(Core.obj("op","formatTransition"),Core.EMPTY).getLong("live")==version);
      // Simulate the production onPause signal while the export waits for the real
      // transaction lock. A cancelled job must neither truncate an existing file at
      // this URI nor mutate the ledger. Does not claim OS power-loss fault injection.
      final byte[] originalCsv=result;
      open(t);t.tap(go);
      synchronized(Vault.FILES){
        t.tap(confirm);t.await("hold writer before destination open",()->ok.getHits()==2&&a.saving);
        t.ui(()->a.csv53.left());
      }
      t.await("interrupted writer returned",()->!a.saving);
      t.check(Arrays.equals(originalCsv,read(cr,doc))&&Arrays.equals(before,Vault.read(Vault.file(a))));

    }finally{
      t.removeMonitor(ok);
      if(doc!=null)cr.delete(doc,null,null); // Our own narrowly scoped pending synthetic MediaStore item only.
    }
  }
}
