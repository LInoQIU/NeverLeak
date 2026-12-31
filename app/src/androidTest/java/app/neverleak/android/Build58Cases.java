package app.neverleak.android;

import java.io.IOException;
import java.util.Arrays;
import org.json.JSONObject;
import static app.neverleak.android.Core.*;

/** Synthetic account, on a disposable emulator only. */
final class Build58Cases {
  static void currency(Build50Smoke t) throws Exception {
    Build56DockCases.gate(t);
    MainActivity a=t.a;
    t.ui(()->{t.check(a.byId.isEmpty());FxRates.enable(a,false);a.chooseLanguage(null);});
    t.tap("简体中文");
    t.await("Chinese",()->!Lang.en && !a.saving);
    JSONObject mop=t.account("mop58","澳门旅行",2,"0");
    put(mop,"currency","MOP");
    t.ui(()->a.save(mop,"",null));
    t.await("MOP wallet",()->!a.saving && a.byId.containsKey("mop58"));
    t.ui(()->a.save(obj("op","budget","id",a.month.toString(),"amount","400"),"",null));
    t.await("400 budget",()->!a.saving && a.data.optLong("budget")==40000);
    t.ui(()->a.save(obj("op","row","id","income58","a","mop58","day",a.day.toString(),
        "kind","in","cat","工资","amount","49.98","postingRate",""),"",null));
    t.await("income with no rate",()->!a.saving && a.data.optInt("missingIncome")==1);
    t.ui(()->{
      t.check(a.data.optInt("missingExpense")==0 && a.data.optInt("missingDaily")==0);
      t.check(t.find(a.root,Lang.t("剩余 ")+a.cash(40000))!=null);
      for(int i=0;i<3;i++){
        android.widget.TextView v=a.root.findViewWithTag("summary-value-"+i);
        t.check(v!=null && (i==0 ? "0.00" : "—").contentEquals(v.getText()));
      }
    });
    t.shot("b58-zh");
    t.ui(()->a.save(obj("op","row","id","priced58","a","mop58","day",a.day.toString(),
        "kind","in","cat","工资","amount","10.00","postingRate","0.88"),"",null));
    t.await("mixed income",()->!a.saving && a.data.optLong("inc")==880 && t.find(a.root,"≈ 8.80")!=null);
    t.ui(()->a.save(obj("op","row","id","expense58","a","mop58","day",a.day.toString(),
        "kind","out","cat","餐饮","amount","1.00","postingRate",""),"",null));
    t.await("partial spending",()->!a.saving && a.data.optInt("missingExpense")==1
        && a.data.optInt("missingDaily")==1 && t.find(a.root,"部分支出未折算")!=null);
  }

  static void run(Build50Smoke t) throws Exception {
    Build56DockCases.gate(t);
    MainActivity a=t.a;
    String account="wallet58", note="Private meal 19.95";
    t.ui(()->{
      t.check(!a.hidden && a.byId.isEmpty() && a.data.optInt("rowCount")==0);
      a.save(t.account(account,"旅行钱包",2,"13245.06"),"",null);
    });
    t.await("account",()->!a.saving && a.byId.containsKey(account));
    t.ui(()->t.check(a.data.has("missingExpense") && a.data.has("missingIncome") && a.data.has("missingDaily")));
    byte[] original=Vault.open(Vault.read(Vault.file(a)));
    Tools.Review old=a.tools.new Review(original,true);
    Core.preview(old.command("preview"), original);
    JSONObject entry=obj("op","row","id","entry58","a",account,"day",a.day.toString(),
        "kind","out","cat","餐饮","amount","19.95","note",note);
    t.ui(()->a.save(entry,"",null));
    t.await("visible note",()->!a.saving && t.find(a.root,note)!=null);
    byte[] changed=Vault.read(Vault.file(a));
    for(boolean replace:new boolean[]{true,false}){
      JSONObject apply=old.command("apply");
      put(apply,"replace",replace);
      try {Core.save(a,apply,original);throw new AssertionError("stale apply");}
      catch(IOException stale){t.check(a.error(stale).equals(Lang.either(
          "本机账本已更新，请重新导入并核对。","The local ledger changed. Import again to review the latest changes.")));}
      t.check(Arrays.equals(changed,Vault.read(Vault.file(a))));
    }
    t.ui(()->a.save(obj("op","budget","id",a.month.toString(),"amount","400"),"",null));
    t.await("budget",()->!a.saving && a.data.optLong("budget")==40000);
    t.shot("b58-dark");
    t.ui(()->a.save(obj("op","hide"),"",null));
    t.await("redacted overview",()->!a.saving && a.hidden && t.find(a.root,note)==null);
    t.ui(()->{
      a.transaction(entry,account,false);
      a.transaction(entry,account,true);
      a.account(a.byId.get(account));
      a.budget();
      a.tools.review(original,true);
      t.check(!a.saving && (a.sheet==null || !a.sheet.isShowing()));
      t.check(!a.restoreDraft(obj("type","out","a",account,"srcCurrency","JPY","expression","10")));
      t.check(!a.restoreDraft(obj("type","move","a",account,"b",account)));
      t.check(FxUi.rowColor(obj("kind","in","net",0))==Ui.MINT);
      t.check(FxUi.rowColor(obj("kind","out","net",0))==Ui.TEXT);
      t.check(FxUi.rowColor(obj("kind","move","net",0))==Ui.PURPLE);
      t.check(FxUi.rowColor(obj("kind","move","net",5,"feeOnly",true))==Ui.TEXT);
      a.go(1);
    });
    t.await("redacted history",()->a.page==1 && a.displayedRequest.optBoolean("groups") && a.data.optInt("matches")==1 && t.find(a.root,note)==null);
    android.os.SystemClock.sleep(4700);
    t.shot("b58-hidden");
    t.ui(()->a.save(obj("op","hide"),"",null));
    t.await("visible history",()->!a.saving && !a.hidden && t.find(a.root,note)!=null);
    t.ui(()->a.go(0));
    t.await("home",()->a.page==0 && t.find(a.root,note)!=null);
    Build53ThemeCases.select(t,Theme53Palette.MIST);
    t.await("light",()->Theme53.light() && t.find(a.root,note)!=null);
    t.shot("b58-light");
    t.ui(()->a.go(2));
    t.await("monthly statistics",()->a.page==2 && t.find(a.root,Lang.t("日均支出"))!=null);
    t.shot("b58-stats");
    t.ui(()->a.go(0));
    t.await("home for quick entry",()->a.page==0 && t.find(a.root,note)!=null);
    // Simulate a resume while a quick-entry sheet is already on screen.
    t.ui(()->a.save(obj("op","planSave","id","pending58","kind","installment",
        "name","Private plan","a",account,"cat","餐饮","first",a.day.toString(),"unit","day",
        "every",1,"count",2,"amount","10.00","fee","0","interest","0","auto",true),"",null));
    t.await("new plan",()->!a.saving && a.data.optInt("planCount")==1);
    t.ui(()->{
      a.transaction(null,account,false);
      a.plans.resumed();
      a.plans.ready();
    });
    t.waitForIdleSync();
    t.ui(()->{
      t.check(a.sheet!=null && !a.saving && a.data.optInt("rowCount")==1);
      a.dismiss();
    });
    t.await("catch-up after closing entry",()->!a.saving && a.data.optInt("rowCount")==2
        && a.data.optLong("total")==1322011);
    t.ui(()->{a.interactionFinished();a.interactionFinished();});
    t.waitForIdleSync();
    t.ui(()->t.check(!a.saving && a.data.optInt("rowCount")==2));
    Tools.Review current=a.tools.new Review(original,true);
    Core.preview(current.command("preview"),original);
    Core.save(a,current.command("apply"),original);
    // Restore intentionally retains tombstones for local-only records.
    Core.load(a);
    JSONObject restored=ask(obj("op","view","month",a.month.toString(),"today",a.day.toString()),EMPTY);
    t.check(restored.getLong("total")==1324506 && restored.getInt("rowCount")==0
        && restored.optLong("budget")==0 && !restored.optBoolean("hidden"));
  }
}
