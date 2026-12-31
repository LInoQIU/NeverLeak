package app.neverleak.android;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.app.Dialog;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import java.util.Arrays;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import org.json.JSONObject;

/** CSV is only written inside a password-protected ZIP. No cache file, persistent URI grant, network or clipboard. */
final class CsvExportUi {
  static final int REQUEST = 5353;
  private final MainActivity a;
  // Intentionally not saved in a Bundle or preferences. Recreation forfeits consent.
  private Export pending;
  private static final class Export {
    final Filter filter;
    final char[] password;
    Export(Filter filter, char[] password){this.filter=filter;this.password=password;}
    void wipe(){Arrays.fill(password,(char)0);}
  }
  void discard(){
    if(pending!=null)pending.wipe();
    pending=null;
  }
  private volatile boolean interrupted;
  void left(){interrupted=true;} // onPause; the SAF request can return later after re-authentication.
  private void checkActive() throws IOException {if(interrupted)throw new IOException();}

  CsvExportUi(MainActivity a) { this.a = a; }
  static String t(String zh,String en) { return Lang.either(zh,en); }

  private static final class Filter {
    final String from,to,account,lang;
    Filter(String f,String t,String id,boolean en){from=f;to=t;account=id;lang=en?"en":"zh";}
    JSONObject query(String after){
      return Core.obj("op","csvPage","from",from,"to",to,"account",account,"displayLang",lang,"after",after);
    }
  }
  private boolean available(){
    if(!a.alive() || a.locked || !a.loaded || !a.foreground) return false;
    if(a.saving){a.note(t("请等当前操作完成。","Wait for the current operation to finish."));return false;}
    if(a.hidden){a.note(t("金额已隐藏。请先显示金额，再导出流水。","Amounts are hidden. Show amounts before exporting transactions."));return false;}
    return true;
  }
  void open(){
    if(!available())return;
    LocalDate today=LocalDate.now();
    LinearLayout body=a.col(),dates=a.col();
    boolean[] all={false};String[] selected={""};
    a.hint(body,t("流水将保存为加密 ZIP，解压后可查看 CSV 表格。每笔转账只列一次。没有匹配流水时只导出表头。",
        "Transactions are saved in a password-protected ZIP. Extract it to open the CSV. Each transfer appears once. Empty selections include only the header."));
    a.label(body,t("日期范围","Date range"));
    final String allTitle=t("全部日期","All dates"),rangeTitle=t("自选日期","Choose dates");
    TextView period=a.button(rangeTitle,false,()->{});
    a.full(body,period);
    period.setOnClickListener(v->{all[0]=!all[0];period.setText(all[0]?allTitle:rangeTitle);dates.setVisibility(all[0]?View.GONE:View.VISIBLE);period.setSelected(all[0]);});
    a.full(body,dates);
    a.label(dates,t("开始日期（含）","From (inclusive)"));
    TextView start=a.button("",false,()->{});a.showDate(start,today.withDayOfMonth(1).toString());
    start.setOnClickListener(v->a.date(start));a.full(dates,start);
    a.label(dates,t("结束日期（含）","Through (inclusive)"));
    TextView end=a.button("",false,()->{});a.showDate(end,today.toString());
    end.setOnClickListener(v->a.date(end));a.full(dates,end);
    a.label(body,t("账户","Account"));
    final String allAccounts=t("全部账户","All accounts");
    TextView account=a.button(allAccounts,false,()->{});a.full(body,account);
    account.setOnClickListener(v->{
      ArrayList<String> ids=new ArrayList<>();ids.add("");
      if(a.accounts!=null)for(int i=0;i<a.accounts.length();i++){
        JSONObject item=a.accounts.optJSONObject(i);if(item!=null&&a.byId.containsKey(item.optString("id")))ids.add(item.optString("id"));
      }
      a.accountChooser(t("筛选账户","Filter account"),ids,selected[0],i->{
        selected[0]=ids.get(i);account.setText(selected[0].isEmpty()?allAccounts:a.name(selected[0]));
      });
    });
    a.hint(body,t("历史收支按入账时的汇率折合人民币；缺少汇率时留空。转账本金不计入收支，只有手续费计入支出。","Historical income and expenses use the rate recorded at posting. Missing conversions stay blank. Only a transfer fee, not its principal, counts toward expenses."));
    a.panel(t("导出流水 CSV","Export transactions to CSV"),body,t("下一步 · 设置密码","Next · Set password"),()->{
      if(!available())return;
      String first=all[0]?"":a.isoDate(start),last=all[0]?"":a.isoDate(end);
      if(first.compareTo(last)>0){a.note(t("结束日期不能早于开始日期。","The end date must not precede the start date."));return;}
      password(new Filter(first,last,selected[0],Lang.en));
    });
  }
  private EditText passwordField(String hint,int action){
    EditText field=a.edit(hint,"",128);
    field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
    field.setImeOptions(action|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
    return field;
  }

  private void password(Filter f){
    LinearLayout body=a.col();
    EditText first=passwordField(t("至少 8 个字符","At least 8 characters"),EditorInfo.IME_ACTION_NEXT);
    EditText again=passwordField(t("再次输入密码","Confirm password"),EditorInfo.IME_ACTION_DONE);
    a.full(body,first);a.space(body,Ui.S8);a.full(body,again);
    TextView error=a.txt("",13,Ui.RED,false);
    error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    error.setVisibility(View.GONE);a.full(body,error);
    a.hint(body,t("请使用独立的长密码。密码无法找回，解压后的 CSV 是明文。",
        "Use a long, unique password. Lost passwords cannot be recovered. The extracted CSV is unencrypted."));
    a.hint(body,t("使用支持 AES-256 的解压工具打开。此文件不能用于恢复账本。",
        "Open with an AES-256 ZIP tool. This file cannot restore your ledger."));
    Runnable submit=()->{
      if(!available()||a.picker==null||!body.isAttachedToWindow())return;
      CharSequence value=first.getText();
      boolean blank=true;
      for(int i=0;i<value.length();i++)
        if(!Character.isWhitespace(value.charAt(i))&&!Character.isSpaceChar(value.charAt(i))){blank=false;break;}
      boolean invalid=blank||Character.codePointCount(value,0,value.length())<8;
      if(invalid||!TextUtils.equals(value,again.getText())){
        error.setText(invalid?t("请输入至少 8 个字符，不能全为空格。","Use at least 8 characters, not just spaces.")
            :t("两次密码不一致","Passwords do not match"));
        error.setVisibility(View.VISIBLE);
        (invalid?first:again).requestFocus();
        return;
      }
      char[] secret=new char[first.length()];
      first.getText().getChars(0,secret.length,secret,0);
      first.getText().clear();again.getText().clear();
      pick(new Export(f,secret));
    };
    again.setOnEditorActionListener((v,id,e)->{
      if(id!=EditorInfo.IME_ACTION_DONE)return false;
      submit.run();return true;
    });
    body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
      public void onViewAttachedToWindow(View v){}
      public void onViewDetachedFromWindow(View v){first.getText().clear();again.getText().clear();}
    });
    Dialog popup=a.showPanel(t("设置 ZIP 密码","Set ZIP password"),body,null,
        t("选择保存位置","Choose destination"),submit,true);
    popup.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  }

  private void pick(Export export){
    if(!available()||pending!=null){export.wipe();return;}
    a.dismiss();pending=export;
    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
      .setType("application/zip").putExtra(Intent.EXTRA_LOCAL_ONLY,true)
      .putExtra(Intent.EXTRA_TITLE,"NeverLeak-"+LocalDate.now()+".zip");
    try{a.startActivityForResult(i,REQUEST);}catch(RuntimeException ex){
      discard();a.note(t("无法打开系统文件选择器。","Could not open the system file picker."));
    }
  }

  private int writeRows(Filter f,JSONObject page,net.lingala.zip4j.io.outputstream.ZipOutputStream out) throws Exception {
    int rows=0;
    String after="";
    for(;;){
      checkActive();out.write(page.getString("csv").getBytes(StandardCharsets.UTF_8));
      rows+=page.getInt("count");String next=page.getString("next");
      if(next.isEmpty()){checkActive();return rows;}
      if(next.compareTo(after)<=0)throw new IOException();
      after=next;page=Core.ask(f.query(after),Core.EMPTY);
    }
  }

  void picked(Intent i){
    if(i==null||i.getData()==null){discard();return;}
    if(pending==null){a.note(t("导出已取消，请重新选择范围。","Export was cancelled. Select your filters again."));return;}
    if(!available()){discard();return;}
    Uri uri=i.getData();
    if(!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())){
      discard();a.note(t("请选择系统文件选择器提供的位置。","Choose a destination in the system file picker."));return;
    }
    final Export export=pending;pending=null;
    // The worker owns the password until the destination stream has closed.
    interrupted=false;a.saving=true;a.progress.setVisibility(View.VISIBLE);
    Core.WORK.execute(()->{
      int rows=0;boolean done=false;
      try{
        synchronized(Vault.FILES){
          checkActive();JSONObject first=Core.ask(export.filter.query(""),Core.EMPTY);checkActive();
          try(OutputStream raw=a.getContentResolver().openOutputStream(uri,"wt")){
            if(raw==null)throw new IOException();
            try(BufferedOutputStream dest=new BufferedOutputStream(raw,32768)){
              rows=CsvZip.write(dest,export.password,out->writeRows(export.filter,first,out));
            }
          }
        }
        checkActive();done=true;
      }catch(Exception|LinkageError failure){
        // A provider may leave a partial file. Never retry encrypted exports as plaintext.
      }finally{export.wipe();}
      final int count=rows;final boolean success=done;
      a.runOnUiThread(()->{
        a.saving=false;if(!a.alive())return;a.progress.setVisibility(View.GONE);
        a.onceVisible(()->{
          if(!success)a.note(t("导出未完成，目标文件可能不完整。账本未改动。",
              "Export failed. The file may be incomplete. Your ledger was not changed."));
          else a.note(t("已将 "+count+" 笔流水导出为加密 ZIP。",
              "Exported "+count+" posted entries to an encrypted ZIP."));
          a.interactionFinished();
        });
      });
    });
  }
}
