package app.neverleak.android;

import android.widget.EditText;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;

/** Run only on a fresh, explicitly disposable API 36 synthetic AVD. */
final class Build54UiCases {
  private final Build50Smoke t;
  private final MainActivity a;
  private Build54UiCases(Build50Smoke t) { this.t=t; this.a=t.a; }
  static void run(Build50Smoke t) throws Exception { new Build54UiCases(t).exercise(); }
  boolean shown(String text) { return t.find(t.top(),text)!=null; }
  void absent(String text) throws Exception { t.ui(()->t.check(!shown(text))); }
  void setAmount(String value) throws Exception {
    t.ui(()->{EditText f=(EditText)t.find(t.top(),"Amount");t.check(f!=null);f.setText(value);});
  }
  void submitWithNote(String note) throws Exception {
    t.ui(()->{EditText f=t.hint(t.top(),Lang.t("添加备注"));t.check(f!=null);f.setText(note);});
    t.tap(Lang.t("完成"));t.await("entry persisted",()->!a.saving&&a.sheet==null);
  }
  boolean saved(String note,String cat) {
    JSONArray rows=a.data.optJSONArray("rows");if(rows==null)return false;
    for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(note.equals(r.optString("note"))&&cat.equals(r.optString("cat")))return true;}return false;
  }
  void exercise() throws Exception {
    t.stage="explicit blank ui54 fixture";
    t.ui(()->{t.check(t.disposable54&&t.getTargetContext().getPackageName().equals("app.neverleak.android.alpha")&&a.byId.isEmpty()&&a.data.optInt("rowCount")==0);FxRates.enable(a,false);a.chooseLanguage(null);});
    t.tap("English");t.await("English",()->Lang.en&&!a.saving);
    t.ui(()->a.save(t.account("qa54wallet","QA wallet",2,"100.00"),"",null));
    t.await("one wallet",()->!a.saving&&a.byId.containsKey("qa54wallet"));

    // Legacy mode values must not change controls or be removed as a side effect of opening/saving.
    for(int old=0;old<=2;old++) {
      final int v=old;
      t.ui(()->{Vault.prefs(a).edit().putInt("detailMode",v).apply();a.quickEntry("out",true);});
      t.tap("Dining");
      t.await("no auto-picker; common items for legacy mode "+v,()->a.picker==null&&shown("Breakfast")&&shown(Lang.t("更多 ›")));
      setAmount("1.00");
      if(v==1){t.tap("Breakfast");t.shot("b54-category-inline");t.tap(Lang.t("更多 ›"));t.await("user-requested full picker",()->a.picker!=null&&t.list(t.top())!=null);t.shot("b54-category-more");t.ui(()->a.closePicker());}
      if(v==2){t.tap("Breakfast");t.tap("Dining");t.ui(()->t.check(a.picker==null));}
      String note="ui54literal"+v;submitWithNote(note);
      t.await("stored category and unchanged preference "+v,()->saved(note,v==1?"餐饮·早餐":"餐饮")&&Vault.prefs(a).getInt("detailMode",-1)==v);
    }

    t.ui(()->{a.tools.settings();t.check(shown("Your ledger is always encrypted on this device.")&&!shown("Device encryption")&&shown(Lang.t("应用锁")));});
    t.tap(Lang.t("分类管理"));t.ui(()->{t.check(!shown("Simple")&&!shown("Standard")&&!shown("Detailed")&&shown(Lang.t("新建")+Lang.t("大类"))&&shown(Lang.t("长按拖动排序")));a.dismiss();a.go(1);});
    t.await("history",()->a.page==1&&a.sheet==null&&a.data.optInt("rowCount")==3);
    t.ui(()->{a.query="ui54literal0";a.literal=false;a.refresh(false);});
    t.await("literal note does not produce useless controls",()->a.data.optInt("matches")==1&&a.data.optInt("related")==0&&!shown("Literal text only")&&!shown("Related matches on"));
    t.ui(()->{a.query="wallet ui54literal0";a.literal=false;a.refresh(false);});
    t.await("different result sets despite zero inferred terms",()->a.data.optInt("related")==0&&a.data.optInt("matches")==1&&a.data.optBoolean("literalDiff")&&shown("Literal text only"));
    t.tap("Literal text only");t.await("split exact has no match",()->a.literal&&a.data.optInt("matches")==0&&shown("Include related"));
    t.tap("Include related");t.await("split search restored",()->!a.literal&&a.data.optInt("matches")==1);
    t.ui(()->{a.query="Breakfast";a.literal=false;a.refresh(false);});
    t.await("related category visible",()->a.data.optInt("matches")==1&&a.data.optInt("related")==1&&shown("Includes 1 related match"));
    t.shot("b54-search-modes");
    t.tap("Literal text only");
    t.await("literal has zero rows and a way back",()->a.literal&&a.data.optInt("matches")==0&&shown("Include related"));
    t.tap("Include related");t.await("related back",()->!a.literal&&a.data.optInt("matches")==1&&shown("Includes 1 related match"));

    final byte[] before=Vault.read(Vault.file(a));
    t.ui(()->{a.reset();a.go(3);});t.tap("Exchange rates");t.tap("View and set rates");
    String usd="USD · "+FxCurrency.name("USD");t.tap(usd);
    t.await("manual editor via single source",()->t.hint(t.top(),FxCurrency.rateHint("USD","CNY"))!=null);
    t.ui(()->t.hint(t.top(),FxCurrency.rateHint("USD","CNY")).setText("7.125"));t.tap(Lang.t("保存修改"));
    t.await("saved quote shown with source and time",()->shown(usd)&&FxRates.manual(a,"USD").equals("7.125")&&FxUi.status(a,"USD").startsWith("Set manually")&&shown("1 USD = 7.125 CNY\n"+FxUi.status(a,"USD")));
    t.shot("b54-fx-list");
    t.tap(usd);t.ui(()->t.hint(t.top(),FxCurrency.rateHint("USD","CNY")).setText(""));t.tap(Lang.t("保存修改"));
    t.await("missing instead of fake zero after clearing",()->FxRates.manual(a,"USD").isEmpty()&&shown("—\nNo rate"));
    t.check(Arrays.equals(before,Vault.read(Vault.file(a))));
    t.ui(()->{a.dismiss();a.tools.settings();});t.shot("b54-ui-settings");
  }
}
