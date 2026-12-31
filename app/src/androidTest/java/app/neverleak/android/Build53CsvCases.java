package app.neverleak.android;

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
    f.addDataType("application/zip");return f;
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
    String go=tr("下一步 · 设置密码","Next · Set password"),confirm=tr("选择保存位置","Choose destination");
    zip(t,before);
    ContentResolver cr=a.getContentResolver();
    ContentValues metadata=new ContentValues();metadata.put(MediaStore.MediaColumns.DISPLAY_NAME,"NeverLeak-synthetic-csv53-"+System.nanoTime()+".zip");
    metadata.put(MediaStore.MediaColumns.MIME_TYPE,"application/zip");metadata.put(MediaStore.MediaColumns.IS_PENDING,1);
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
      t.tap(go);fillPassword(t);t.tap(confirm);t.await("explicit SAF create document was handled",()->ok.getHits()==1);
      t.await("filtered ZIP export finished",()->!a.saving && a.picker==null && a.sheet==null);
      byte[] result=read(cr,doc);
      String csv=extract(result);t.stage="real CSV content/immutability";
      t.check(csv.startsWith("\ufeff")&&csv.endsWith("\r\n")&&csv.split("\r\n").length==3);
      t.check(csv.contains("\"'=QA, \"\"A\"\"\"")&&csv.contains("\"'=1+1\"")&&csv.contains("12.34"));
      t.check(csv.indexOf("\"csv53move\"")==csv.lastIndexOf("\"csv53move\"")&&csv.contains("\"csv53move\""));
      t.check(csv.contains(",5.00,\"CNY\",0.50,,0.50\r\n")&&!csv.contains("filter-date-out")&&!csv.contains("filter-account-out"));
      t.check(Arrays.equals(before,Vault.read(Vault.file(a)))&&Core.ask(Core.obj("op","formatTransition"),Core.EMPTY).getLong("live")==version);
      // Simulate the production onPause signal while the export waits for the real
      // transaction lock. A cancelled job must neither truncate an existing file at
      // this URI nor mutate the ledger. Does not claim OS power-loss fault injection.
      final byte[] originalZip=result;
      open(t);t.tap(go);fillPassword(t);
      synchronized(Vault.FILES){
        t.tap(confirm);t.await("hold writer before destination open",()->ok.getHits()==2&&a.saving);
        t.ui(()->a.csv53.left());
      }
      t.await("interrupted writer returned",()->!a.saving);
      t.check(Arrays.equals(originalZip,read(cr,doc))&&Arrays.equals(before,Vault.read(Vault.file(a))));

    }finally{
      t.removeMonitor(ok);
      if(doc!=null)cr.delete(doc,null,null); // Our own narrowly scoped pending synthetic MediaStore item only.
    }
  }

  private static final String SAMPLE="测试-zip59-qa";
  private static void fillPassword(Build50Smoke t)throws Exception{
    t.ui(()->{
      t.hint(t.top(),tr("至少 8 个字符","At least 8 characters")).setText(SAMPLE);
      t.hint(t.top(),tr("再次输入密码","Confirm password")).setText(SAMPLE);
    });
  }
  private static String extract(byte[] result)throws Exception{
    try(net.lingala.zip4j.io.inputstream.ZipInputStream in=new net.lingala.zip4j.io.inputstream.ZipInputStream(
        new java.io.ByteArrayInputStream(result),SAMPLE.toCharArray())){
      if(!in.getNextEntry().isEncrypted())throw new AssertionError("Expected encrypted entry");
      ByteArrayOutputStream data=new ByteArrayOutputStream();
      byte[] buffer=new byte[4096];int n;
      while((n=in.read(buffer))!=-1)data.write(buffer,0,n);
      return data.toString("UTF-8");
    }
  }

  private static void zip(Build50Smoke t,byte[] before)throws Exception {
    final MainActivity a=t.a;
    String go=tr("下一步 · 设置密码","Next · Set password");
    String confirm=tr("选择保存位置","Choose destination");
    String first=tr("至少 8 个字符","At least 8 characters"),again=tr("再次输入密码","Confirm password");
    String sample=SAMPLE;
    IntentFilter filter=new IntentFilter(Intent.ACTION_CREATE_DOCUMENT);
    filter.addCategory(Intent.CATEGORY_OPENABLE);filter.addDataType("application/zip");
    Instrumentation.ActivityMonitor cancel=t.addMonitor(filter,new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null),true);
    try{
      open(t);
      t.ui(()->t.check(t.find(t.top(),tr("明文 CSV","Plain CSV"))==null));
      SystemClock.sleep(2800); // Wait out any toast left by the preceding test.
      t.shot("b59-format");
      t.tap(go);t.await("secure password window",()->a.picker!=null && t.hint(t.top(),first)!=null
          && (a.picker.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0);
      t.ui(()->{t.hint(t.top(),first).setText("abc");t.hint(t.top(),again).setText("abc");});
      t.tap(confirm);t.check(cancel.getHits()==0);
      t.ui(()->t.hint(t.top(),first).setText(sample));
      t.tap(confirm);t.check(cancel.getHits()==0);
      t.ui(()->t.hint(t.top(),again).setText(sample));
      t.tap(confirm);t.await("ZIP picker cancelled",()->cancel.getHits()==1 && a.picker==null && a.sheet==null);
      t.check(Arrays.equals(before,Vault.read(Vault.file(a))));
    }finally{t.removeMonitor(cancel);}
    ContentResolver cr=a.getContentResolver();
    ContentValues meta=new ContentValues();
    meta.put(MediaStore.MediaColumns.DISPLAY_NAME,"NeverLeak-synthetic-zip59-"+System.nanoTime()+".zip");
    meta.put(MediaStore.MediaColumns.MIME_TYPE,"application/zip");meta.put(MediaStore.MediaColumns.IS_PENDING,1);
    Uri doc=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,meta);t.check(doc!=null);
    Instrumentation.ActivityMonitor ok=t.addMonitor(filter,new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(doc)),true);
    try{
      open(t);t.tap(go);
      fillPassword(t);
      t.tap(confirm);t.await("ZIP picker",()->ok.getHits()==1 && !a.saving);
      byte[] result=read(cr,doc);
      t.stage="AES ZIP, no plaintext fallback";t.check(result.length>100 && result[0]=='P' && result[1]=='K');
      t.check(!new String(result,StandardCharsets.UTF_8).contains("csv53move"));
      try(net.lingala.zip4j.io.inputstream.ZipInputStream wrong=new net.lingala.zip4j.io.inputstream.ZipInputStream(
          new java.io.ByteArrayInputStream(result),"wrong-test-password".toCharArray())){
        wrong.getNextEntry();while(wrong.read()!=-1){}throw new AssertionError("Wrong password accepted");
      }catch(java.io.IOException rejected){ /* Expected. */ }
      try(net.lingala.zip4j.io.inputstream.ZipInputStream in=new net.lingala.zip4j.io.inputstream.ZipInputStream(
          new java.io.ByteArrayInputStream(result),sample.toCharArray())){
        net.lingala.zip4j.model.LocalFileHeader h=in.getNextEntry();
        t.check(h.isEncrypted() && "NeverLeak.csv".equals(h.getFileName()));
        t.check(h.getAesExtraDataRecord().getAesKeyStrength()==net.lingala.zip4j.model.enums.AesKeyStrength.KEY_STRENGTH_256);
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        byte[] buffer=new byte[4096];int n;
        while((n=in.read(buffer))!=-1)data.write(buffer,0,n);
        t.check(in.getNextEntry()==null);
        String csv=new String(data.toByteArray(),StandardCharsets.UTF_8);
        t.check(csv.startsWith("\ufeff") && csv.contains("csv53move") && csv.contains("'=1+1")
            && !csv.contains("filter-date-out") && csv.contains("filter-account-out"));
        t.check(csv.split("\r\n").length==4);
      }
      t.check(Arrays.equals(before,Vault.read(Vault.file(a))));
      // Encrypted synthetic fixture only, for independent reader interoperability.
      try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(a.getExternalFilesDir(null),"b59-test.zip"))){out.write(result);}
    }finally{t.removeMonitor(ok);cr.delete(doc,null,null);}
  }
}
