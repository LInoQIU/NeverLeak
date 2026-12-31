package app.neverleak.android;

import android.os.SystemClock;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import org.json.*;

/** Test-only four cold foreground epochs on a disposable ledger. No clock manipulation. */
final class Build55PlanEpochCases {
  static final String ID="qa55crossyear", AC="qa55epochwallet";
  static final LocalDate FIRST=LocalDate.of(2024,12,15);
  static void run(Build50Smoke t,String suite) throws Exception {
    MainActivity a=t.a;
    t.check(t.disposable54 && "app.neverleak.android.alpha".equals(t.getTargetContext().getPackageName()));
    if ("epoch55Seed".equals(suite)) {
      t.ui(()->{t.check(a.byId.isEmpty() && a.data.getClass()==JSONObject.class && a.data.optInt("rowCount")==0 && a.data.optInt("planCount")==0);FxRates.enable(a,false);});
      Core.save(a,Core.obj("op","account","id",AC,"name","QA epoch wallet","style",2,"currency","CNY","amount","1000.00","day","2024-01-01","today",PlanUi.today()),Core.EMPTY);
      Core.save(a,Core.obj("op","planSave","id",ID,"kind","installment","name","QA-55 33 daily installments","a",AC,"cat","\u9910\u996e","first",FIRST.toString(),"unit","day","every",1,"count",33,"amount","33.00","fee","0","interest","0","auto",true,"today",PlanUi.today()),Core.EMPTY);
      // No second artificial resume or call to catch-up is permitted in this suite.
      t.check(rows(a,0)==0);
      return;
    }
    final int expected;
    if ("epoch55First".equals(suite)) expected=32;
    else if ("epoch55Second".equals(suite)||"epoch55Idempotent".equals(suite)) expected=33;
    else throw new IllegalArgumentException(suite);
    t.await("cold foreground batch rows "+expected,()->a.loaded && a.foreground && !a.saving && a.data.optInt("rowCount")==expected && a.byId.size()==1 && a.byId.containsKey(AC) && a.data.optInt("planCount")==1);
    SystemClock.sleep(650);
    t.stage="validate exact persisted amounts, dates and identities";t.check(rows(a,expected)==expected);
    JSONObject state=Core.ask(Core.obj("op","planView","today",PlanUi.today()),Core.EMPTY);
    JSONObject plan=state.getJSONArray("plans").getJSONObject(0);
    t.check(ID.equals(plan.getString("id")) && (expected+".00").equals(plan.getString("paid")) &&
      plan.getInt("nextIndex")==(expected==32?32:-1) && state.getBoolean("autoDue")==(expected==32));
  }
  private static int rows(MainActivity a,int expected)throws Exception{
    JSONObject entries=new JSONObject(new String(Vault.open(Vault.read(Vault.file(a))),StandardCharsets.UTF_8)).getJSONObject("entries");
    Set<Integer> indexes=new HashSet<>();Set<String> seenDays=new HashSet<>();int total=0;
    for(Iterator<String> k=entries.keys();k.hasNext();){
      JSONObject item=entries.getJSONObject(k.next()).optJSONObject("data");if(item==null)continue;
      JSONObject r=item.optJSONObject("R");if(r==null)continue;
      JSONObject org=r.getJSONObject("plan");int idx=org.getInt("index");String day=FIRST.plusDays(idx).toString();
      if(!ID.equals(org.getString("pid")) || idx<0 || idx>=expected || !indexes.add(idx) || !day.equals(org.getString("day")) || !day.equals(r.getString("day")) || !seenDays.add(day) || r.getLong("value")!=100L || org.getLong("principal")!=100L || !AC.equals(r.getString("a"))) throw new AssertionError("duplicate, misplaced or mis-valued occurrence");
      total+=r.getInt("value");
    }
    if(total!=expected*100 || indexes.size()!=expected)throw new AssertionError("incorrect total "+total+" or row count "+indexes.size());
    return indexes.size();
  }
}
