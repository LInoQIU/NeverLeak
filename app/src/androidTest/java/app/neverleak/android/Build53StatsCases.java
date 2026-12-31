package app.neverleak.android;

import android.view.*;
import android.widget.TextView;
import java.time.YearMonth;
import java.util.Arrays;
import org.json.*;
import static app.neverleak.android.Core.*;

/** Actual JNI & Android pages; requires an explicit disposable empty emulator and never resets a ledger. */
final class Build53StatsCases {
  static void run(Build50Smoke t) throws Exception {
    if(!t.disposable53||!t.getTargetContext().getPackageName().endsWith(".alpha"))
      throw new IllegalStateException("Requires disposable53=yes and a dedicated empty debug emulator");
    MainActivity a=t.a;
    t.await("unlocked empty fixture",()->a.loaded&&a.foreground&&!a.saving&&a.data!=null);
    t.ui(()->{t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0&&a.data.optInt("planCount")==0);FxRates.enable(a,false);});
    Core.save(a,obj("op","account","id","qa53cny","name","QA 53 CNY","style",2,"day","2020-01-01","amount","100"),EMPTY);
    Core.save(a,obj("op","account","id","qa53usd","name","QA 53 USD","style",2,"day","2020-01-01","currency","USD","amount","0"),EMPTY);
    Core.save(a,obj("op","row","id","qa53one","kind","out","a","qa53cny","cat","餐饮","day","2024-02-29","amount","12.34","note","QA leap lunch"),EMPTY);
    Core.save(a,obj("op","row","id","qa53two","kind","out","a","qa53usd","cat","餐饮","day","2024-02-29","amount","1.23","note","QA missing FX"),EMPTY);
    Core.save(a,obj("op","row","id","qa53three","kind","in","a","qa53cny","cat","工资","day","2024-12-01","amount","50","note","QA income"),EMPTY);
    t.ui(()->{a.month=YearMonth.of(2024,2);a.refresh(false);});
    t.await("fixture visible",()->a.byId.size()==2&&a.data.optInt("rowCount")==3);
    byte[] sealed=Vault.read(Vault.file(a));
    t.await("navigate via real statistics tab",()->{
      if(a.page!=2&&!a.saving)a.dock.getChildAt(2).performClick();return a.page==2&&t.find(a.root,Stats53Ui.tr("月度","Month"))!=null;
    });
    t.tap(Stats53Ui.tr("本月收支明细","Monthly activity"));
    String leap=Lang.displayDate(java.time.LocalDate.of(2024,2,29));
    t.await("leap day chart",()->t.find(t.top(),leap)!=null);t.tap(leap);
    t.await("day drill retains priced and missing records",()->t.find(t.top(),"QA leap lunch")!=null&&t.find(t.top(),"QA missing FX")!=null);
    t.ui(a::dismiss);
    t.tap(Stats53Ui.tr("年度","Year"));
    t.await("annual report includes exact natural interval",()->t.find(a.root,"2024-01-01 – 2024-12-31")!=null);
    t.shot("b53-stats-year");
    String feb=Lang.month(YearMonth.of(2024,2));t.tap(feb);
    t.await("annual month drill uses same records",()->t.find(t.top(),"QA leap lunch")!=null&&t.find(t.top(),"QA missing FX")!=null);
    t.shot("b53-stats-drill");t.ui(a::dismiss);
    JSONObject year=ask(obj("op","stats53","mode","year","month","2024-02","today","2024-12-31"),EMPTY);
    t.check(year.getInt("calendarDays")==366&&year.getJSONObject("totals").getLong("expenseKnown")==1234&&year.getJSONObject("totals").getLong("income")==5000&&year.getJSONObject("totals").getInt("expenseMissing")==1&&year.getJSONObject("totals").isNull("net"));
    t.check(Arrays.equals(sealed,Vault.read(Vault.file(a))));
    t.ui(()->a.save(obj("op","hide"),"",null));
    t.await("protected annual summary removed",()->a.hidden&&!a.saving&&t.find(a.root,Stats53Ui.tr("显示金额","Show amounts"))!=null);
    JSONObject hidden=ask(obj("op","stats53Rows","mode","year","month","2024-02","today","2024-12-31"),EMPTY);
    t.check(hidden.optBoolean("hidden")&&!hidden.has("rows")&&!hidden.has("totals"));
    t.tap(Stats53Ui.tr("显示金额","Show amounts"));
    t.await("restored annual report",()->!a.hidden&&t.find(a.root,"2024-01-01 – 2024-12-31")!=null);
    t.tap(Stats53Ui.tr("月度","Month"));t.await("legacy monthly report retained",()->!a.stats53.annual&&t.find(a.root,Lang.t("日均支出"))!=null);
  }
}

