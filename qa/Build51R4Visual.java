package app.neverleak.android;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Read-only UI acceptance. Never submit an entry, change a preference, reveal hidden amounts or read ledger content. */
public final class Build51R4Visual extends Instrumentation {
  MainActivity a;Bundle args;String stage="target";static final String ZH="总资产按最新可用汇率估算，历史收支按记账时的汇率统计。";
  void require(boolean b){if(!b)throw new AssertionError(stage);}
  public void onCreate(Bundle b){super.onCreate(b);args=b;start();}
  void ui(Runnable r)throws Exception{FutureTask<Void> f=new FutureTask<>(r,null);runOnMainSync(f);f.get(12,TimeUnit.SECONDS);}
  void waitFor(String s,BooleanSupplier r)throws Exception{stage=s;long end=SystemClock.elapsedRealtime()+18000;boolean[] yes={false};do{ui(()->yes[0]=r.getAsBoolean());if(yes[0])return;SystemClock.sleep(90);}while(SystemClock.elapsedRealtime()<end);throw new AssertionError(s);}
  View top(){Dialog d=a.picker!=null?a.picker:a.sheet;return d==null?a.root:d.getWindow().getDecorView();}
  View find(View v,String s){if(v instanceof TextView&&s.contentEquals(((TextView)v).getText())||s.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),s);if(x!=null)return x;}}return null;}
  EditText amount(){View v=find(top(),Lang.t("金额"));return v instanceof EditText?(EditText)v:null;}
  View scroll(View v){if(v instanceof ScrollView)return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View hit=scroll(g.getChildAt(i));if(hit!=null)return hit;}}return null;}
  void tap(String s,String where)throws Exception{waitFor(where,()->find(top(),s)!=null);ui(()->{require(a.foreground&&!a.locked);View v=find(top(),s);while(v!=null&&!v.isClickable())v=v.getParent() instanceof View?(View)v.getParent():null;require(v!=null&&v.isShown()&&v.performClick());});}
  static Rect rect(View v){int[] at=new int[2];v.getLocationOnScreen(at);return new Rect(at[0],at[1],at[0]+v.getWidth(),at[1]+v.getHeight());}
  static void crop(Bundle b,String key,Bitmap frame,Rect region)throws Exception{
    if(region.left<0||region.top<0||region.right>frame.getWidth()||region.bottom>frame.getHeight()||region.width()<1||region.height()<1)throw new IllegalArgumentException("ROI");
    Bitmap part=Bitmap.createBitmap(frame,region.left,region.top,region.width(),region.height());
    try(ByteArrayOutputStream out=new ByteArrayOutputStream()){if(!part.compress(Bitmap.CompressFormat.PNG,100,out)||out.size()>230000)throw new IOException("ROI");b.putString(key,Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP));}finally{if(part!=frame)part.recycle();}
  }
  static boolean same(int x,int y){return Math.abs(Color.red(x)-Color.red(y))<=2&&Math.abs(Color.green(x)-Color.green(y))<=2&&Math.abs(Color.blue(x)-Color.blue(y))<=2;}
  static int span(Bitmap b,Rect r,int color){int y=r.centerY(),left=-1,right=-1;for(int x=r.left;x<r.right;x++)if(same(color,b.getPixel(x,y))){if(left<0)left=x;right=x;}return left<0?0:right-left+1;}
  void exercise(Bundle report)throws Exception{
    Context c=getTargetContext();require("app.neverleak.android.alpha".equals(c.getPackageName())&&Build.MODEL.equals("sdk_gphone64_x86_64"));stage="locked device";require(!Vault.prefs(c).getBoolean("lock",false));
    a=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitFor("unlocked overview",()->a.loaded&&a.foreground&&!a.locked&&!a.isLocked()&&a.data!=null&&!a.saving&&a.picker==null&&a.sheet==null);
    final int expected=args==null?126:args.getInt("expected",126);require(expected==126&&a.data.optInt("rowCount")==expected);
    final String base=FxRates.base(a),lang=a.languageMode();final boolean hidden=a.hidden;
    if(a.page!=0){ui(()->a.go(0));waitFor("overview",()->a.page==0);}
    final String entry=Lang.t("记一笔");tap(entry,"open entry from visible user control");
    waitFor("blank entry measured",()->amount()!=null&&amount().length()==0&&amount().getWidth()>0&&scroll(top())!=null&&top().findViewWithTag(EntryAmountRule.TAG)!=null);
    SystemClock.sleep(700);getUiAutomation().waitForIdle(150,2500); // Measure after the actual dialog transition, not at its moving coordinates.
    final Rect[] bounds=new Rect[6];ui(()->{
      EditText amount=amount();require(amount.getHint()!=null&&amount.getHint().toString().matches("0(?:\\.00)?")&&((TextView)top().findViewWithTag(EntryAmountRule.UNIT_TAG)).getText().toString().matches("[A-Z]{3}"));
      View rule=top().findViewWithTag(EntryAmountRule.TAG),again=find(top(),Lang.t("再记")),done=find(top(),Lang.t("完成"));
      require(rule!=null&&again!=null&&done!=null&&rule.isShown()&&again.isShown()&&done.isShown()&&again.isClickable()&&done.isClickable());
      bounds[0]=rect(top().findViewWithTag(EntryAmountRule.LINE_TAG));bounds[1]=rect(rule);bounds[2]=rect(again);bounds[3]=rect(done);bounds[4]=rect(scroll(top()));
    });
    Rect amount=bounds[0],rule=bounds[1],again=bounds[2],done=bounds[3],categories=bounds[4];
    require(rule.height()==a.dp(2)&&rule.width()>=a.dp(120)-1&&rule.width()<=a.dp(148)+1&&Math.abs(rule.centerX()-amount.centerX())<=1&&rule.top>=amount.bottom&&rule.bottom<=categories.top);
    require(Math.abs(done.width()-2*again.width())<=2&&again.height()>=a.dp(48)&&done.height()>=a.dp(48));
    SystemClock.sleep(650);stage="Android compositor / entry pixels";Bitmap frame=getUiAutomation().takeScreenshot();require(frame!=null);
    try{
      int ink=span(frame,rule,EntryAmountRule.COLOR),th=0;for(int y=rule.top;y<rule.bottom;y++)if(same(frame.getPixel(rule.centerX(),y),EntryAmountRule.COLOR))th++;
      int bg=frame.getPixel(rule.left-a.dp(3),rule.centerY());double contrast=(Color.luminance(EntryAmountRule.COLOR)+0.05)/(Color.luminance(bg)+0.05);
      int left=span(frame,again,Ui.FIELD),right=span(frame,done,Ui.ACTION);
      report.putString("geometry",String.format(Locale.ROOT,"density=%.3f rule=%dx%dpx linePixels=%d contrast=%.2f buttons=%d:%dpx painted=%d:%dpx gap=%dpx",a.den,rule.width(),rule.height(),ink,contrast,again.width(),done.width(),left,right,done.left-again.right));
      crop(report,"amount_png",frame,new Rect(amount.left,amount.top,amount.right,rule.bottom+a.dp(3)));
      crop(report,"buttons_png",frame,new Rect(again.left,again.top,done.right,done.bottom));
      stage="line paint w="+ink+"/"+rule.width()+" h="+th+"/"+rule.height()+" ratio="+contrast;require(ink>=rule.width()-a.dp(3)&&th==rule.height()&&contrast>=3);
      stage="button paint "+left+"/"+again.width()+" "+right+"/"+done.width();require(left>=again.width()-a.dp(3)&&right>=done.width()-a.dp(3)&&Math.abs(right-2*left)<=a.dp(4));
    }finally{frame.recycle();}
    for(String sample:new String[]{"12","12+3"}){
      stage="unsaved amount "+sample;ui(()->{require(amount()!=null);amount().setText(sample);});
      waitFor("unsaved amount layout",()->sample.contentEquals(amount().getText())&&(sample.indexOf('+')<0||find(top(),"= "+amount().getHint().toString().split(" ")[0]+" 15.00")!=null||find(top(),"= "+amount().getHint().toString().split(" ")[0]+" 15")!=null));
      SystemClock.sleep(450);Rect[] q=new Rect[2];ui(()->{q[0]=rect(top().findViewWithTag(EntryAmountRule.LINE_TAG));q[1]=rect(top().findViewWithTag(EntryAmountRule.TAG));});
      Bitmap f=getUiAutomation().takeScreenshot();require(f!=null);try{
        require(span(f,q[1],EntryAmountRule.COLOR)>=q[1].width()-a.dp(3)&&q[1].top>=q[0].bottom&&Math.abs(q[1].centerX()-q[0].centerX())<=1);
        crop(report,sample.equals("12")?"typed_png":"expression_png",f,new Rect(amount.left,q[0].top,amount.right,q[1].bottom+a.dp(3)));
      }finally{f.recycle();}
    }
    tap(Lang.t("关闭"),"dismiss unsaved entry without submitting");waitFor("overview before currency",()->a.page==0&&a.picker==null&&a.sheet==null);
    final String explanation=Lang.en?"Total assets are estimated using the latest available rates. Income and expenses use the rates recorded with each transaction.":ZH;
    require(find(a.root,explanation)!=null);tap(FxUi.tr("切换资产显示币种：","Change display currency: ")+base,"overview currency control");
    tap(base.equals("USD")?"JPY":"USD","choose for preview only");
    String title=FxUi.tr("切换资产显示币种？","Switch display currency?"),action=FxUi.tr("切换","Switch");
    waitFor("confirmation",()->find(top(),title)!=null&&find(top(),action)!=null);
    SystemClock.sleep(650);getUiAutomation().waitForIdle(150,2500);
    final Rect[] modal=new Rect[3];ui(()->{
      View titleV=find(top(),title),cancel=find(top(),Lang.t("取消")),accept=find(top(),action);require(cancel!=null&&accept!=null);String chosen=base.equals("USD")?"JPY":"USD";String msg=Lang.en?"Total assets will be shown in "+chosen+". Account balances stay the same. Past income, expenses and budgets are still reported in CNY.":"总资产将以"+FxCurrency.name(chosen)+"（"+chosen+"）显示。账户余额不变，历史收支和预算仍按人民币统计。";require(find(top(),msg)!=null);
      modal[0]=rect(titleV);modal[1]=rect(cancel);modal[2]=rect(accept);
    });
    SystemClock.sleep(500);stage="Android compositor / currency modal";Bitmap dialog=getUiAutomation().takeScreenshot();require(dialog!=null);
    try{crop(report,"currency_png",dialog,new Rect(modal[1].left,modal[0].top,modal[2].right,modal[2].bottom));}finally{dialog.recycle();}
    tap(Lang.t("取消"),"cancel without setting currency");waitFor("return to overview",()->a.page==0&&a.picker==null&&a.sheet==null&&a.data.optInt("rowCount")==126);
    require(base.equals(FxRates.base(a))&&lang.equals(a.languageMode())&&a.hidden==hidden);report.putString("rowCount","126");report.putString("final","overview; currency/language/privacy unchanged");
  }
  public void onStart(){Bundle b=new Bundle();int code=Activity.RESULT_CANCELED;try{exercise(b);b.putString("result","PASS");code=Activity.RESULT_OK;}catch(Throwable e){b.putString("result","STOP: "+stage+" ["+e.getClass().getSimpleName()+"]");}finally{finish(code,b);}}
}
