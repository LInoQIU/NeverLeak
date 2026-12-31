package app.neverleak.android;

import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.json.*;

/** Explicitly opt-in on a disposable, empty emulator only. Never clears or replaces an existing ledger. */
final class Build52PlanCases {
  final Build50Smoke t;
  Build52PlanCases(Build50Smoke harness){t=harness;}
  boolean has(View v,String s){
    if(v instanceof TextView && ((TextView)v).getText().toString().contains(s))return true;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(has(g.getChildAt(i),s))return true;}
    return false;
  }
  byte[] raw()throws Exception{return Vault.open(Vault.read(Vault.file(t.a)));}
  int version(byte[] b)throws Exception{return new JSONObject(new String(b,StandardCharsets.UTF_8)).getInt("version");}
  void run() throws Exception {
    if(!t.disposable52||!t.getTargetContext().getPackageName().endsWith(".alpha"))throw new IllegalStateException("Explicit disposable52=yes plus debug alpha app required");
    MainActivity a=t.a;
    t.ui(()->{
      t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0&&a.data.optInt("planCount")==0);
      FxRates.enable(a,false);a.tools.settings();
    });
    t.tap(Lang.either("语言 / Language","Language / 语言"));t.tap("English");t.ui(a::dismiss);
    new Build51Cases(t).create("QA-52 CNY","CNY","100.00","");
    final byte[] legacy=raw();t.check(version(legacy)<5);
    final byte[] sealed=Vault.read(Vault.file(a));
    t.ui(()->a.go(3));t.tap("Scheduled entries");
    t.await("empty plan landing",()->has(t.top(),"No plans yet")&&t.find(t.top(),"New installment")!=null);
    t.tap("New installment");
    t.ui(()->{
      EditText n=t.hint(t.top(),"e.g. Laptop installments"),amount=t.hint(t.top(),"0.00");
      View preview=t.find(t.top(),"Preview plan"),close=t.find(t.top(),"Close");
      t.check(n!=null&&amount!=null&&preview!=null&&!preview.isEnabled());
      t.check(close!=null&&close.getWidth()>=a.dp(48)-1&&close.getHeight()>=a.dp(48)-1);
      n.setText("QA-52 laptop");amount.setText("100.00");t.check(preview.isEnabled());
    });
    t.tap("Plan icon");t.tap("Music");t.tap("Preview plan");
    t.await("exact installment preview",()->has(t.top(),"33.33")&&has(t.top(),"33.34")&&t.find(t.top(),"Save plan")!=null);
    t.shot("b52-plan-preview");
    t.check(Arrays.equals(Vault.read(Vault.file(a)),sealed));t.tap("Close");
    t.ui(()->t.check("QA-52 laptop".contentEquals(t.hint(t.top(),"e.g. Laptop installments").getText())));
    t.tap("Preview plan");t.tap("Save plan");
    t.await("first saved plan without expense",()->a.data.optInt("planCount")==1&&a.data.optLong("rowCount")==0&&t.find(t.top(),"QA-52 laptop")!=null);
    t.check(version(raw())==5&&!Vault.snapshots(a,"plans-before-v5-").isEmpty());
    t.check(Arrays.equals(legacy,Vault.open(Vault.read(Vault.snapshots(a,"plans-before-v5-").get(0)))));
    t.tap("QA-52 laptop");t.tap("Post this occurrence");t.tap("Confirm entry");
    t.await("posted one genuine CNY entry",()->a.data.optInt("rowCount")==1&&a.data.optLong("exp")==3333&&!a.saving);
    t.tap("QA-52 laptop");
    t.ui(()->t.check(t.find(t.top(),"Post this occurrence")==null&&has(t.top(),"66.67")));
    t.tap("Settle early");t.tap("Review settlement");t.tap("Confirm settlement");
    t.await("settlement reconciled to principal",()->!a.saving&&a.data.optInt("rowCount")==2&&a.data.optLong("exp")==10000);
    t.tap("New subscription");t.ui(()->{
      t.hint(t.top(),"e.g. Music membership").setText("QA-52 subscription");t.hint(t.top(),"0.00").setText("4.25");
    });
    t.tap("Posting mode");t.tap("Cancel");t.ui(()->t.check(has(t.top(),"Confirm each occurrence")));
    t.tap("Posting mode");t.tap("Enable");t.tap("Preview plan");t.tap("Save plan");
    t.await("auto opted in but no immediate duplication",()->a.data.optInt("planCount")==2&&!a.saving&&a.data.optInt("rowCount")==2);
    t.ui(()->{a.dismiss();a.resumeBook();});
    t.await("foreground catch-up once",()->a.data.optInt("rowCount")==3&&a.data.optLong("exp")==10425&&!a.saving);
    t.ui(a::resumeBook);t.await("second foreground check",()->!a.saving&&a.data.optInt("rowCount")==3);
    t.check(a.data.optLong("exp")==10425);
    t.tap("Scheduled entries");t.tap("View 7- and 30-day forecast");
    t.shot("b52-plan-forecast");
    t.ui(()->{t.check(has(t.top(),"not posted entries"));t.check(has(t.top(),"7 days"));t.check(has(t.top(),"30 days"));});
    t.ui(()->{a.dismiss();a.go(3);a.chooseLanguage(null);});t.tap("简体中文");
    t.await("Chinese plan entry",()->!Lang.en&&t.find(a.root,"计划记账")!=null);
    t.tap("计划记账");t.await("Chinese plan list",()->t.find(t.top(),"新建分期")!=null&&t.find(t.top(),"新建订阅")!=null);t.shot("b52-plan-zh");
  }
  void layout(boolean wide) throws Exception {
    MainActivity a=t.a;
    if(!t.disposable52||!t.getTargetContext().getPackageName().endsWith(".alpha"))throw new IllegalStateException("Dedicated synthetic debug AVD required");
    t.ui(()->{
      t.check(a.byId.size()==1&&a.byId.values().stream().allMatch(x->"QA-52 CNY".equals(x.optString("name"))));
      t.check(a.data.optInt("planCount")==2&&a.data.optInt("rowCount")==3);
      if(wide)t.check(a.widthDp()>=600&&a.dual());else t.check(a.widthDp()<=360&&!a.dual()&&a.getResources().getConfiguration().fontScale>=1.25f);
      a.chooseLanguage(null);
    });
    t.tap(wide?"简体中文":"English");
    t.await("language applied; foreground bookkeeping check settled",()->Lang.en==!wide&&a.foreground&&!a.locked&&a.sheet==null&&a.picker==null&&!a.saving);
    t.await("ordinary account tab opens and its plan row is rendered",()->{
      if(a.page!=3&&!a.saving&&a.sheet==null&&a.picker==null)a.dock.getChildAt(3).performClick();
      return a.page==3&&!a.saving&&t.find(a.root,PlanUi.title())!=null&&a.sheet==null&&a.picker==null;
    });
    if(wide)t.shot("b52-accounts-wide-zh");
    t.tap(PlanUi.title());
    t.await("localized plan sheet",()->t.find(t.top(),PlanUi.tr("新建分期","New installment"))!=null);
    t.tap(PlanUi.tr("新建分期","New installment"));
    t.await("empty draft controls measured",()->{View b=t.find(t.top(),PlanUi.tr("预览计划","Preview plan"));return b!=null&&b.getWidth()>0;});
    t.ui(()->{View next=t.find(t.top(),PlanUi.tr("预览计划","Preview plan")),close=t.find(t.top(),Lang.t("关闭"));android.graphics.Rect onScreen=new android.graphics.Rect();
      t.check(!next.isEnabled()&&next.getGlobalVisibleRect(onScreen)&&onScreen.height()>=a.dp(48)-1);
      t.check(close!=null&&close.getWidth()>=a.dp(48)-1&&close.getHeight()>=a.dp(48)-1);
      EditText field=t.hint(t.top(),wide?"例如：笔记本分期":"e.g. Laptop installments");
      t.check(field!=null);field.setText(wide?"书桌、显示器和其他办公设备分期计划示例":"Long synthetic installment name for work travel expenses");});
    t.shot(wide?"b52-plan-wide-zh":"b52-plan-compact-en");
    t.ui(()->{a.dismiss();a.quickEntry("out",true);});
    t.await("ordinary quick entry amount measured",()->{View x=t.find(t.top(),Lang.t("金额"));return x instanceof EditText&&x.getWidth()>0;});
    t.shot(wide?"b52-entry-wide-preassert":"b52-entry-compact-preassert");
    t.ui(()->{
      new Build51Cases(t).rulePixels((EditText)t.find(t.top(),Lang.t("金额")));
      TextView again=(TextView)t.find(t.top(),Lang.t("再记")),done=(TextView)t.find(t.top(),Lang.t("完成"));
      for(TextView button:new TextView[]{again,done}){
        android.text.Layout lay=button.getLayout();t.check(lay!=null&&lay.getLineCount()>0);
        int last=lay.getLineCount()-1;
        t.check(lay.getLineEnd(last)==button.getText().length()&&lay.getEllipsisCount(last)==0);
        int used=lay.getLineBottom(last)-lay.getLineTop(0),available=button.getHeight()-button.getCompoundPaddingTop()-button.getCompoundPaddingBottom();
        String metric=button.getText()+": width="+button.getWidth()+" height="+button.getHeight()+" lines="+lay.getLineCount()+" textPx="+used+" availablePx="+available+" padding="+button.getCompoundPaddingTop()+","+button.getCompoundPaddingBottom()+" row="+((View)button.getParent()).getHeight()+" sibling="+(button==again?done:again).getHeight();
        android.util.Log.i("Plan52Geometry",metric);
        if(used>available+1)throw new AssertionError(metric);
      }
      t.check(Math.abs(again.getHeight()-done.getHeight())<=1);
    });
    t.shot(wide?"b52-entry-wide-zh":"b52-entry-compact-en");
    t.ui(a::dismiss);
    t.check(a.data.optInt("rowCount")==3);
  }

}

