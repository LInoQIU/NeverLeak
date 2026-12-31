package app.neverleak.android;
import android.widget.*;
import android.view.*;
import java.util.*;
import org.json.*;
import java.nio.charset.StandardCharsets;

/** Real app entry points; for a dedicated empty emulator only. Never wipes an existing ledger. */
final class Build51Cases {
  final Build50Smoke t;Build51Cases(Build50Smoke test){t=test;}
  void checkOrder(View v,List<String> seen){
    CharSequence desc=v.getContentDescription();if(desc!=null)for(String c:FxCurrency.CODES)if(desc.toString().equals(c+", "+FxCurrency.name(c)))seen.add(c);
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)checkOrder(g.getChildAt(i),seen);}
  }
  void verifyOrder()throws Exception{t.ui(()->{List<String> seen=new ArrayList<>();checkOrder(t.top(),seen);t.check(seen.equals(Arrays.asList(FxCurrency.CODES))&&"CNY".equals(seen.get(0)));});}
  void rulePixels(EditText e){
    View rule=t.top().findViewWithTag(EntryAmountRule.TAG);
    t.check(rule!=null&&rule.isShown()&&rule.getWidth()>0&&rule.getHeight()==t.a.dp(2));
    View line=t.top().findViewWithTag(EntryAmountRule.LINE_TAG);TextView unit=t.top().findViewWithTag(EntryAmountRule.UNIT_TAG);
    t.check(line!=null&&unit!=null&&unit.isShown()&&unit.getLabelFor()==e.getId());
    int[] amt=new int[2],bar=new int[2],left=new int[2],field=new int[2];
    line.getLocationOnScreen(amt);unit.getLocationOnScreen(left);e.getLocationOnScreen(field);rule.getLocationOnScreen(bar);
    t.check(field[0]-left[0]-unit.getWidth()==t.a.dp(Ui.S8)&&field[0]+e.getWidth()<=amt[0]+line.getWidth());
    t.check(Math.abs(left[0]+field[0]+e.getWidth()-(2*amt[0]+line.getWidth()))<=2);
    t.check(bar[1]>=amt[1]+line.getHeight()&&Math.abs(2*(bar[0]-amt[0])+rule.getWidth()-line.getWidth())<=2);
    android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(rule.getWidth(),rule.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
    try{rule.draw(new android.graphics.Canvas(bitmap));t.check(bitmap.getPixel(rule.getWidth()/2,rule.getHeight()/2)==EntryAmountRule.COLOR);}
    finally{bitmap.recycle();}
    View again=t.find(t.top(),Lang.t("再记")),done=t.find(t.top(),Lang.t("完成"));
    t.check(again!=null&&done!=null&&Math.abs(done.getWidth()-2*again.getWidth())<=2);
  }
  void create(String name,String code,String opening,String rate)throws Exception{
    MainActivity a=t.a;t.ui(()->a.account(null));t.tap("Currency");verifyOrder();t.tap(code);
    if(code.equals("USD")){
      t.ui(()->{EditText r=t.hint(t.top(),"e.g. 6.71");t.check(r!=null&&r.length()==0);r.setText("6.12345678");});
      t.tap("Currency");t.tap("JPY");t.ui(()->{EditText r=t.hint(t.top(),"e.g. 0.04");t.check(r!=null&&r.length()==0);});
      t.tap("Currency");t.tap("USD");t.ui(()->t.check("6.12345678".contentEquals(t.hint(t.top(),"e.g. 6.71").getText())));
    }
    t.ui(()->{EditText n=t.hint(t.top(),"e.g. WeChat · Balance");t.check(n!=null);n.setText(name);
      EditText amt=t.hint(t.top(),FxCurrency.digits(code)==0?"0":"0.00");t.check(amt!=null);amt.setText(opening);
      if(!code.equals("CNY")){EditText r=t.hint(t.top(),FxCurrency.rateHint(code,"CNY"));t.check(r!=null);r.setText(rate);}
    });
    t.tap("Create account");t.await("created "+code,()->a.sheet==null && a.byId.values().stream().anyMatch(v->name.equals(v.optString("name"))));
  }
  void run()throws Exception{
    MainActivity a=t.a;
    t.ui(()->{t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0);FxRates.enable(a,false);a.tools.settings();});t.tap(Lang.either("语言 / Language","Language / 语言"));t.tap("English");t.ui(()->a.dismiss());
    create("FX QA dollar","USD","100","7");create("FX QA yen","JPY","0","");
    String usd=a.byId.values().stream().filter(v->"USD".equals(FxUi.ccy(v))).findFirst().get().optString("id");
    String yen=a.byId.values().stream().filter(v->"JPY".equals(FxUi.ccy(v))).findFirst().get().optString("id");
    t.ui(()->a.transferFrom(usd));t.await("cross-currency editor",()->t.hint(t.top(),"Amount received: JPY")!=null);
    t.ui(()->{
      EditText entryAmount=(EditText)t.find(t.top(),"Amount");rulePixels(entryAmount);
      TextView unit=t.top().findViewWithTag(EntryAmountRule.UNIT_TAG);t.check("USD".contentEquals(unit.getText())&&"0.00".contentEquals(entryAmount.getHint()));
      t.check(t.find(t.top(),"2").performClick());t.check(t.find(t.top(),"+").performClick());t.check(t.find(t.top(),"8").performClick());t.check("2+8".contentEquals(entryAmount.getText())&&"USD".contentEquals(unit.getText()));
      t.check(t.find(t.top(),"=").performClick());t.check("10.00".contentEquals(entryAmount.getText())&&"USD".contentEquals(unit.getText()));t.hint(t.top(),"Amount received: JPY").setText("1500");
      EditText post=t.hint(t.top(),"e.g. 6.71"),deal=t.hint(t.top(),"e.g. 150.25");
      t.check(post!=null&&deal!=null&&post.length()==0&&deal.length()==0&&t.find(t.top(),"中 / EN")==null);
      t.check(t.find(t.top(),"1 USD =")!=null&&t.find(t.top(),"JPY")!=null&&t.find(t.top(),"CNY")!=null);
      t.hint(t.top(),"Optional fee paid by source · USD").setText("0.50");post.setText("7");
    });t.tap("Done");t.await("posted transfer and fee",()->a.sheet==null&&a.data.optInt("rowCount")==1&&a.data.optLong("exp")==350);
    t.ui(()->{
      t.check(a.byId.get(usd).optLong("balance")==8950&&a.byId.get(yen).optLong("balance")==1500);
      t.check(a.data.isNull("total")&&a.data.optJSONArray("accounts")!=null);
    });
    t.ui(()->FxUi.menu(a));t.tap("View and set rates");t.tap("USD · "+FxCurrency.name("USD"));t.await("manual USD quote",()->t.hint(t.top(),"e.g. 6.71")!=null);
    t.ui(()->t.hint(t.top(),"e.g. 6.71").setText("7.1"));t.tap("Save changes");
    t.tap("JPY · "+FxCurrency.name("JPY"));t.ui(()->t.hint(t.top(),"e.g. 0.04").setText("0.048"));t.tap("Save changes");
    t.await("current valuation only",()->a.data.optLong("total")==70745&&a.data.optLong("exp")==350);
    byte[] original=Vault.open(Vault.read(Vault.file(a)));
    t.ui(()->{a.dismiss();a.go(0);});
    t.await("overview valuation explainer",()->t.find(a.root,"Total assets are estimated using the latest available rates. Income and expenses use the rates recorded with each transaction.")!=null);
    t.tap("Change display currency: CNY");verifyOrder();t.tap("USD");t.ui(()->t.check(t.find(t.top(),"Total assets will be shown in USD (US dollar). This won’t change account balances in their original currencies, past income and expenses, or budgets.")!=null));t.tap("Cancel");
    t.ui(()->t.check(FxRates.base(a).equals("CNY")&&a.data.optLong("total")==70745));
    t.tap("Change display currency: CNY");t.tap("USD");t.tap("Switch");
    t.await("overview revalues, history untouched",()->a.data.optLong("total")==9964&&a.data.optLong("exp")==350&&t.find(a.root,"Change display currency: USD")!=null);
    t.ui(()->a.go(3));t.await("native balances and shared setting",()->a.page==3&&t.find(a.root,"USD 89.50")!=null&&t.find(a.root,"Change display currency: USD")!=null);
    t.await("accounts valuation explainer",()->t.find(a.root,"Total assets are estimated using the latest available rates. Income and expenses use the rates recorded with each transaction.")!=null);
    t.tap("Change display currency: USD");verifyOrder();t.tap("CNY");t.tap("Switch");
    t.await("accounts shortcut back to CNY",()->a.data.optLong("total")==70745&&a.data.optLong("exp")==350);
    t.check(Arrays.equals(original,Vault.open(Vault.read(Vault.file(a)))));
    byte[] raw=Vault.open(Vault.read(Vault.file(a)));
    t.check(new JSONObject(new String(raw,StandardCharsets.UTF_8)).getInt("version")==4);
    t.check(!Vault.snapshots(a,"fx-before-v4-").isEmpty());
    byte[] back=Vault.importFile(Vault.portableFile(raw,"synthetic-fx51-test".toCharArray()),"synthetic-fx51-test".toCharArray());
    t.check(Arrays.equals(raw,back));JSONObject preview=Core.ask(Core.obj("op","preview","choices",Core.obj(),"displayLang","en"),back);t.check(preview.optBoolean("identical"));
    t.ui(()->{t.check(!FxRates.enabled(a));t.check(FxRates.p(a).getLong("fxAttempt",0)==0);});
  }
}
