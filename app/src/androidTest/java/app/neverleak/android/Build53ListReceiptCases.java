package app.neverleak.android;

import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Real Java/JNI/sheets; empty synthetic alpha emulator only. No resets or network fixture. */
final class Build53ListReceiptCases {
  private final Build50Smoke t; private final MainActivity a;
  private static final String U="c53usd",J="c53jpy",EXP="c53row",MOVE="c53move";
  private Build53ListReceiptCases(Build50Smoke h){t=h;a=h.a;}
  static void run(Build50Smoke h)throws Exception{new Build53ListReceiptCases(h).exercise();}
  private String order(){
    ArrayList<String> ids=new ArrayList<>();for(int i=0;i<a.accounts.length();i++)ids.add(a.accounts.optJSONObject(i).optString("id"));
    return ids.toString();
  }
  private boolean has(View v,String q){
    if(v==null)return false;
    if(v instanceof TextView&&((TextView)v).getText().toString().contains(q))return true;
    CharSequence d=v.getContentDescription();if(d!=null&&d.toString().contains(q))return true;
    if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(has(g.getChildAt(i),q))return true;}
    return false;
  }
  private void seedAccount(String id,String n,String c,String amt,int style)throws Exception{
    JSONObject q=t.account(id,n,style,amt);Core.put(q,"currency",c);Core.put(q,"openingRate","7");
    if(style==1)Core.put(q,"networks",new JSONArray().put("visa"));
    t.ui(()->a.save(q,"",null));t.await("Synthetic account "+id,()->!a.saving&&a.byId.containsKey(id));
  }
  private void save(JSONObject q,int rows,int plans)throws Exception{
    Core.save(a,q,Core.EMPTY);t.ui(()->a.refresh(false));t.await("Synthetic rows/plans "+rows+"/"+plans,()->!a.saving&&a.data.optInt("rowCount")==rows&&a.data.optInt("planCount")==plans);
  }
  private void page(int x)throws Exception{
    t.ui(a::dismiss);t.await("Navigate to "+x,()->{
      if(a.page!=x&&!a.saving&&a.picker==null&&a.sheet==null)a.dock.getChildAt(x).performClick();
      return a.page==x&&!a.saving&&a.sheet==null&&a.picker==null;
    });
  }
  private void clickListId(String id)throws Exception{
    t.await("Visible stable ID "+id,()->a.detail.rows.get(id)!=null);
    t.ui(()->t.check(a.detail.rows.get(id).performClick()));
  }
  private void plan(String id,String name,boolean inst,String day)throws Exception{
    save(Core.obj("op","planSave","id",id,"name",name,"kind",inst?"installment":"subscription","a",U,"cat","餐饮","first",day,
      "unit","month","every",1,"count",inst?3:0,"amount",inst?"9.99":"4.25","fee",inst?"1.02":"0","interest","0","auto",false,"today",day),2,inst?1:2);
  }
  private void checkListOnly() {
    for(String key:new String[]{"Cards","List","✓ Cards","✓ List","Card appearance","卡片","列表","卡面外观"})t.check(t.find(a.root,key)==null);
    t.check(a.detail.rows.get(U)!=null&&a.detail.rows.get(J)!=null&&order().contains(U)&&order().contains(J));
  }
  private void exercise()throws Exception{
    if(!t.disposable53||!"app.neverleak.android.alpha".equals(t.getTargetContext().getPackageName()))throw new IllegalStateException("Isolated alpha AVD required");
    t.ui(()->{t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0&&a.data.optInt("planCount")==0);FxRates.enable(a,false);a.chooseLanguage(null);});
    t.tap("English");t.await("English/foreground ready",()->Lang.en&&a.foreground&&!a.locked&&!a.saving&&a.sheet==null&&a.picker==null);
    seedAccount(U,"QA Cards USD","USD","100",1);seedAccount(J,"QA Cards JPY","JPY","0",2);
    String day=a.day.toString();
    save(Core.obj("op","row","id",EXP,"a",U,"b","","kind","out","cat","餐饮","amount","2.50","day",day,"note","QA soup"),1,0);
    save(Core.obj("op","row","id",MOVE,"a",U,"b",J,"kind","move","cat","转账","amount","10.00","received","1500","fee","0.50","postingRate","7","day",day,"note","QA conversion"),2,0);
    plan("c53inst","QA installments",true,day);plan("c53sub","QA subscription",false,day);
    final byte[] before=Vault.read(Vault.file(a));
    final String[] ids={""};
    page(3);t.await("original account list",()->a.detail.rows.size()==2&&!a.saving);
    t.ui(()->{checkListOnly();ids[0]=order();t.check(a.detail.rows.get(U).isLongClickable()&&has(a.detail.rows.get(U),"Visa"));});
    // Emulate the exact encrypted R1 device-only record, with an unrelated preference to preserve.
    LocalProfile legacy=new LocalProfile(Core.obj("cardMode53",true,"cardLook53/"+U,Core.obj("first","#2F836D","second","#507DAD","gradient",true,"texture","dots"),"payment",U));
    legacy.write(a);java.io.File preferences=new java.io.File(a.getNoBackupFilesDir(),"account-settings.bin");
    byte[] prefBefore=Vault.read(preferences);
    t.ui(()->{a.profile=LocalProfile.load(a);t.check(U.equals(a.profile.payment()));a.render(false);});
    t.await("legacy card flag has no effect on either original list row",()->!a.saving&&a.detail.rows.size()==2&&ids[0].equals(order()));
    t.ui(()->{checkListOnly();t.check(a.detail.rows.get(U).isLongClickable()&&has(a.detail.rows.get(U),"Visa"));});
    t.shot(a.dual()?"b53-account-list-wide":"b53-account-list");
    clickListId(U);t.await("original account details retain selection",()->U.equals(a.detail.accountId)&&(a.dual()||a.sheet!=null));
    t.ui(()->{View details=t.top();t.check(!has(details,"Card appearance")&&!has(details,"Primary card color")&&!has(details,"Edge texture"));});
    t.ui(a::dismiss);
    t.check(Arrays.equals(before,Vault.read(Vault.file(a)))&&Arrays.equals(prefBefore,Vault.read(preferences)));
    if("listWide53".equals(t.suite)){t.check(a.dual());return;}
    page(1);clickListId(EXP);
    t.await("Actual foreign expense receipt",()->has(t.top(),"Local ledger · Posted")&&has(t.top(),EXP)&&has(t.top(),"USD 2.50")&&has(t.top(),"Missing recorded rate")&&t.find(t.top(),Lang.t("编辑"))!=null);
    t.tap(Lang.t("编辑"));t.await("Existing editor still reachable",()->{
      View field=t.find(t.top(),Lang.t("\u91d1\u989d"));
      android.widget.TextView unit=t.top().findViewWithTag(EntryAmountRule.UNIT_TAG);
      if(a.sheet==null||!(field instanceof android.widget.EditText)||unit==null||!unit.isShown()||!field.isShown())return false;
      android.widget.EditText amount=(android.widget.EditText)field;
      return "USD".contentEquals(unit.getText())&&unit.getLabelFor()==amount.getId()
          &&"0.00".contentEquals(amount.getHint())&&"2.50".contentEquals(amount.getText());
    });t.ui(a::dismiss);
    clickListId(MOVE);
    t.await("Transfer receipt both legs/fee/FX",()->has(t.top(),MOVE)&&has(t.top(),"USD 10.00")&&has(t.top(),"JPY 1,500")&&has(t.top(),"USD 0.50")&&has(t.top(),"1 USD = 150 JPY")&&has(t.top(),"1 USD = 7 CNY"));
    t.shot("b53-transfer-receipt");
    page(3);t.tap(PlanUi.title());t.tap("QA installments");
    t.await("Installment schedule separate from posted",()->has(t.top(),"Scheduled amounts · Not posted entries")&&has(t.top(),"Recorded in ledger")&&has(t.top(),"USD 9.99")&&has(t.top(),"c53inst")&&t.find(t.top(),"Post this occurrence")!=null);
    t.shot("b53-installment-receipt");t.tap("Back to plans");t.tap("QA subscription");
    t.await("Subscription estimated vs actual",()->has(t.top(),"Estimated next 365 days")&&has(t.top(),"Posted this year")&&has(t.top(),"USD 4.25")&&has(t.top(),"c53sub"));
    t.ui(a::dismiss);
    t.check(Arrays.equals(before,Vault.read(Vault.file(a))));
    t.ui(()->a.save(Core.obj("op","hide"),"",null));t.await("Amounts hidden",()->!a.saving&&a.hidden);
    page(1);clickListId(MOVE);
    t.await("Hidden receipt has no monetary text/description",()->has(t.top(),"••••")&&!has(t.top(),"10.00")&&!has(t.top(),"1,500")&&!has(t.top(),"0.50")&&!has(t.top(),"1 USD = 7")&&!has(t.top(),"QA conversion"));
    t.ui(a::dismiss);t.ui(()->a.save(Core.obj("op","hide"),"",null));t.await("Amounts restored",()->!a.hidden&&!a.saving);
  }
}
