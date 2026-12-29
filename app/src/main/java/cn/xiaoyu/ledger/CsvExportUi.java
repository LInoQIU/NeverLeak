package cn.xiaoyu.ledger;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import org.json.JSONObject;

/** User-initiated plaintext export. No cache file, persistent URI grant, network or clipboard. */
final class CsvExportUi {
  static final int REQUEST = 5353;
  private final MainActivity a;
  // Intentionally not saved in a Bundle or preferences. Recreation forfeits consent.
  private Filter pending;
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
    if(a.hidden){a.note(t("金额已隐藏。请先取消隐藏，再导出明文文件。","Amounts are hidden. Unhide them before exporting a plaintext file."));return false;}
    return true;
  }
  void open(){
    if(!available())return;
    LocalDate today=LocalDate.now();
    LinearLayout body=a.col(),dates=a.col();
    boolean[] all={false};String[] selected={""};
    a.hint(body,t("只导出实际流水；转账只列一次。没有匹配的流水时只导出表头。","Only posted entries are exported. Each transfer appears once. An empty selection exports the header only."));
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
    a.panel(t("导出流水 CSV","Export transactions to CSV"),body,t("继续导出","Continue"),()->{
      if(!available())return;
      String first=all[0]?"":a.isoDate(start),last=all[0]?"":a.isoDate(end);
      if(first.compareTo(last)>0){a.note(t("结束日期不能早于开始日期。","The end date must not precede the start date."));return;}
      Filter f=new Filter(first,last,selected[0],Lang.en);
      a.confirm(t("导出明文文件？","Export an unencrypted file?"),
        t("CSV 包含所选流水的账户、金额和备注，不受应用锁保护，也不是可恢复的加密备份。请保存到可信位置；选择云盘可能会同步到云端。","The CSV contains account names, amounts and notes. It is not protected by the app lock and is not a restorable backup. Choose a trusted destination; a cloud provider may sync the file."),
        t("选择保存位置","Choose destination"),()->pick(f));
    });
  }
  private void pick(Filter f){
    if(!available())return;
    a.dismiss();pending=f;
    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
      .setType("text/csv").putExtra(Intent.EXTRA_LOCAL_ONLY,true)
      .putExtra(Intent.EXTRA_TITLE,"NeverLeak-"+LocalDate.now()+".csv");
    try{a.startActivityForResult(i,REQUEST);}catch(RuntimeException ex){
      pending=null;a.note(t("无法打开系统文件选择器。","Could not open the system file picker."));
    }
  }
  void picked(Intent i){
    Filter f=pending;pending=null;
    if(i==null||i.getData()==null)return; // SAF cancellation is not an export.
    if(f==null){a.note(t("导出已取消，请重新选择范围。","Export was cancelled. Select your filters again."));return;}
    if(!available())return;
    Uri uri=i.getData();
    if(!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())){
      a.note(t("请选择系统文件选择器提供的位置。","Choose a destination in the system file picker."));return;
    }
    // Run this read-only job without Session.work() (which clears pending undo).
    // Keep writers out until the final page; never build a full plaintext copy in memory.
    interrupted=false;a.saving=true;a.progress.setVisibility(View.VISIBLE);
    Core.WORK.execute(()->{
      int rows=0;boolean done=false;
      try{
        synchronized(Vault.FILES){
          checkActive();JSONObject page=Core.ask(f.query(""),Core.EMPTY);checkActive();
          try(OutputStream raw=a.getContentResolver().openOutputStream(uri,"wt")){
            if(raw==null)throw new IOException();
            try(BufferedOutputStream dest=new BufferedOutputStream(raw,32768)){
              String after="";
              for(;;){
                checkActive();dest.write(page.getString("csv").getBytes(StandardCharsets.UTF_8));
                rows+=page.getInt("count");String next=page.getString("next");
                if(next.isEmpty()){checkActive();dest.flush();break;}
                if(next.compareTo(after)<=0)throw new IOException();
                after=next;page=Core.ask(f.query(after),Core.EMPTY);
              }
            }
          }
        }
        checkActive();done=true;
      }catch(Exception|LinkageError e){/* No paths, names or rows in logs. Some providers can leave a partial file. */}
      final int count=rows;final boolean success=done;
      a.runOnUiThread(()->{
        a.saving=false;if(!a.alive())return;a.progress.setVisibility(View.GONE);
        a.onceVisible(()->a.note(success
          ?t("已导出 "+count+" 笔实际流水。","Exported "+count+" posted entries.")
          :t("未能完整保存 CSV。账本未改动，请检查目标文件是否完整。","The CSV could not be saved completely. Your ledger was not changed. Check the destination file.")));
      });
    });
  }
}
