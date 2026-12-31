package app.neverleak.android;

import android.os.SystemClock;
import android.view.View;
import android.widget.EditText;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import static app.neverleak.android.Core.*;

/** Genuine UI/JNI smoke for a disposable blank ledger only. Never run on a person's app or their AVD. */
final class Build53HomeCases {
  private static View tag(View v,String name){return v==null?null:v.findViewWithTag(name);}
  private static void noCustomization(Build50Smoke t){
    for(String name:new String[]{"Customize home","Home & quick entries","Home modules and order","Restore default layout","Move up","Move down","Hide module","Show module"})
      t.check(t.find(t.top(),name)==null);
    for(String k:new String[]{"budget","accounts","templates","bills","recent"})t.check(tag(t.top(),"home53.module."+k)==null);
  }
  private static int nextIndex(View v,View sought,int[] ordinal){
    if(v==sought)return ordinal[0];ordinal[0]++;
    if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){int n=nextIndex(g.getChildAt(i),sought,ordinal);if(n>=0)return n;}}
    return -1;
  }
  private static int position(View root,View v){return v==null?-1:nextIndex(root,v,new int[]{0});}
  static void run(Build50Smoke t)throws Exception{
    MainActivity a=t.a;final String acc="b53quickacct",manual="b53quickmanual",label="QA-53-metro";
    t.stage="home53: disposable empty gate";
    t.ui(()->t.check(t.disposable53&&t.getTargetContext().getPackageName().endsWith(".alpha")&&a.data.optInt("planCount")==0&&a.byId.isEmpty()&&a.data.optInt("rowCount")==0&&!Vault.exists(Quick53Store.file(a))));
    t.ui(()->a.chooseLanguage(null));t.tap("English");t.await("English active",()->Lang.en&&!a.saving);
    t.ui(()->a.save(t.account(acc,"QA-53 wallet",2,"100.00"),"",null));
    t.await("home53 account",()->a.byId.containsKey(acc)&&!a.saving);
    t.ui(()->t.check(a.data.optLong("total")==10000&&t.find(a.root,"Upcoming bills")==null&&t.find(a.root,"Quick templates")==null));
    t.ui(()->a.save(obj("op","row","id",manual,"a",acc,"b","","day",a.day.toString(),"kind","out","cat","餐饮","amount","3.50","note","QA-53-note"),"",null));
    t.await("same-looking manual row",()->!a.saving&&a.data.optInt("rowCount")==1&&a.data.optLong("total")==9650);
    final String oldOrder="recent,bills,templates,accounts,budget",oldHidden="budget,accounts,templates,bills,recent";
    final byte[] initial=Vault.read(Vault.file(a));t.check(Vault.prefs(a).edit().putString("home53Order",oldOrder).putString("home53Hidden",oldHidden).commit());
    t.ui(()->{a.render(false);noCustomization(t);t.check(t.find(a.root,Lang.t("最近流水"))!=null&&a.addEntry.isShown());a.tools.settings();noCustomization(t);t.check(t.find(t.top(),Lang.t("设置预算"))!=null);});
    t.check(Arrays.equals(initial,Vault.read(Vault.file(a))));
    t.tap("Quick templates");t.ui(()->noCustomization(t));t.shot("b53-quick-templates-manager");t.tap("New template");
    t.ui(()->{EditText name=t.hint(t.top(),"e.g. Commute"),amount=t.hint(t.top(),"0.00"),note=t.hint(t.top(),"Entry note (optional)");
      t.check(name!=null&&amount!=null&&note!=null);name.setText(label);amount.setText("3.50");note.setText("QA-53-note");});
    t.tap("Save template");t.await("saved recipe only",()->!a.saving&&t.find(t.top(),label)!=null&&a.data.optInt("rowCount")==1);
    String persisted=Quick53Store.read(a);JSONArray local=new JSONArray(persisted);t.check(local.length()==1);
    String tid=local.getJSONObject(0).getString("id"),postTag="home53.post."+tid;
    t.check(local.getJSONObject(0).getString("amount").equals("3.50")&&!new String(Vault.read(Quick53Store.file(a)),StandardCharsets.ISO_8859_1).contains(label));
    t.ui(()->a.dismiss());t.await("one-tap row",()->tag(a.root,postTag)!=null);
    t.ui(()->{View v=tag(a.root,postTag);t.check(v.performClick());v.performClick();});
    t.await("tap posts exactly once",()->!a.saving&&a.data.optInt("rowCount")==2&&a.data.optLong("total")==9300);
    t.tap(Lang.t("撤销"));t.await("undo exact generated row",()->!a.saving&&a.data.optInt("rowCount")==1&&a.data.optLong("total")==9650);
    t.ui(()->{t.check(manual.equals(a.data.optJSONArray("rows").optJSONObject(0).optString("id")));View v=tag(a.root,postTag);t.check(v!=null&&v.performLongClick());});
    t.await("temporary editor",()->a.sheet!=null&&t.find(t.top(),"Amount") instanceof EditText);
    t.ui(()->{EditText e=(EditText)t.find(t.top(),"Amount");t.check(e.getText().toString().equals("3.50"));e.setText("7.25");});
    t.tap("Done");t.await("temporary price only",()->!a.saving&&a.sheet==null&&a.data.optInt("rowCount")==2&&a.data.optLong("total")==8925);
    t.check(Quick53Store.read(a).equals(persisted));
    // Privacy: title (which can itself contain money), amount and posting are all suppressed.
    t.ui(()->a.save(obj("op","hide"),"",null));t.await("hidden template title",()->a.hidden&&tag(a.root,postTag)!=null&&t.find(a.root,label)==null);
    t.ui(()->tag(a.root,postTag).performClick());t.ui(()->t.check(!a.saving&&a.data.optInt("rowCount")==2));
    t.ui(()->a.save(obj("op","hide"),"",null));t.await("privacy restored",()->!a.hidden&&t.find(a.root,label)!=null);
    // Ineligible archived accounts cannot be silently substituted.
    t.ui(()->a.setArchive(a.byId.get(acc),true));t.await("archived account",()->a.profile.archived(acc)&&!a.saving&&t.find(a.root,"Account unavailable; edit the template")!=null);
    t.ui(()->tag(a.root,postTag).performClick());t.ui(()->t.check(!a.saving&&a.data.optInt("rowCount")==2));
    t.ui(()->a.setArchive(a.byId.get(acc),false));t.await("restored account",()->!a.profile.archived(acc)&&!a.saving);
    JSONObject prior=a.library.fields("out","餐饮");JSONObject changed=new JSONObject(prior.toString());put(changed,"hidden",true);
    t.ui(()->a.save(a.library.change("out","餐饮",changed),"",null));t.await("hidden category blocks template",()->!a.saving&&t.find(a.root,"Category changed; choose it again")!=null);
    t.ui(()->tag(a.root,postTag).performClick());t.ui(()->t.check(!a.saving&&a.data.optInt("rowCount")==2));
    t.ui(()->a.save(a.library.change("out","餐饮",prior),"",null));t.await("category restored",()->!a.saving&&!a.library.hidden("out","餐饮"));
    t.ui(()->{a.tools.settings();noCustomization(t);});t.tap("Quick templates");t.await("saved recipe visible in direct settings manager",()->t.find(t.top(),label)!=null);
    t.ui(a::dismiss);t.await("template remains visible despite old hidden flag",()->tag(a.root,postTag)!=null);
    t.check(Quick53Store.read(a).equals(persisted));t.shot("b53-home-templates-en");
    // Populate the rollup from a real manual plan; it never posts or enters the monthly total.
    t.ui(()->a.plans.open());t.tap("New subscription");
    t.ui(()->{t.hint(t.top(),"e.g. Music membership").setText("QA-53 next bill");t.hint(t.top(),"0.00").setText("6.00");});
    t.tap("Preview plan");t.tap("Save plan");
    t.await("manual plan saved only",()->!a.saving&&a.data.optInt("planCount")==1&&a.data.optInt("rowCount")==2);
    t.ui(()->{a.dismiss();a.render(false);});t.await("upcoming bill rollup",()->t.find(a.root,"QA-53 next bill")!=null);
    final byte[] finalBook=Vault.read(Vault.file(a));
    t.ui(()->{a.render(false);noCustomization(t);
      // A pinned wide-pane title is outside the scroll container in the view tree.
      // Check the visible title in its proper host, and the actual data rows in reading order.
      View pane=a.dual()?a.right:a.body;
      t.check(t.find(a.dual()&&a.pinned()?a.readerTitle:pane,"Quick templates")!=null);
      int template=position(pane,tag(pane,postTag)),bills=position(pane,t.find(pane,"Upcoming bills")),recent=position(pane,t.find(pane,Lang.t("最近流水")));
      t.check(template>=0 && bills>template && recent>bills && a.addEntry.isShown());
      t.check((t.find(a.root,Lang.t("账户余额"))!=null)==a.dual());
    });
    t.check(Arrays.equals(finalBook,Vault.read(Vault.file(a)))&&oldOrder.equals(Vault.prefs(a).getString("home53Order",""))&&oldHidden.equals(Vault.prefs(a).getString("home53Hidden","")));
    t.ui(()->t.check(a.data.optLong("total")==8925));t.shot(a.dual()?"b53-home-fixed-wide-en":"b53-home-fixed-en");

  }
}

