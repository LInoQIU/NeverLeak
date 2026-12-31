package app.neverleak.android;

import android.app.Dialog;
import android.content.Context;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.time.LocalDate;
import java.util.*;
import org.json.*;
import static app.neverleak.android.Core.*;
import static app.neverleak.android.Ui.*;

/** Private quick-entry recipes and fixed dashboard. Neither presentation nor recipes change the ledger schema. */
final class Home53 {
  final MainActivity a;
  private String seen="[]",loadFailure="";
  private boolean loading,ready;
  private JSONArray recipes=new JSONArray(),duePlans=new JSONArray();
  private JSONObject queried;
  private String queriedDay="";
  private String lastUsed="";
  private long lastUse=-1;
  private Runnable afterLoad;
  Home53(MainActivity a){this.a=a;}
  static String t(String zh,String en){return Lang.either(zh,en);}
  static String templatesTitle(){return t("随手记模板","Quick templates");}
  boolean ok(){return a.alive()&&a.foreground&&!a.locked&&a.loaded&&a.data!=null;}
  private void ensure(Runnable follow){
    if(ready){if(follow!=null)follow.run();return;}
    if(follow!=null)afterLoad=follow;
    if(loading||!ok())return;
    loading=true;final Context c=a.getApplicationContext();
    WORK.execute(()->{
      try{
        String snap=Quick53Store.read(c);JSONArray rows=new JSONArray(snap);
        a.runOnUiThread(()->a.onceVisible(()->{loading=false;ready=true;loadFailure="";seen=snap;recipes=rows;
          Runnable next=afterLoad;afterLoad=null;
          if(next!=null)next.run();else if(ok() && a.page==0 && a.sheet==null)a.render(false);}));
      }catch(Exception bad){
        a.runOnUiThread(()->a.onceVisible(()->{loading=false;ready=true;loadFailure=t("无法读取本机模板，已保留原文件。","Local templates could not be read. The file is unchanged.");
          Runnable next=afterLoad;afterLoad=null;if(next!=null)next.run();else if(ok()&&a.page==0&&a.sheet==null)a.render(false);}));
      }
    });
  }
  private void loadUpcoming(){
    if(!ok())return;
    final JSONObject snapshot=a.data;
    final LocalDate now=LocalDate.now();final String today=now.toString(),until=now.plusDays(6).toString();
    if(queried==snapshot && today.equals(queriedDay))return;
    queried=snapshot;queriedDay=today;duePlans=new JSONArray();
    if(snapshot.optInt("planCount")==0)return;
    final JSONObject request=a.plans.req("planView");
    WORK.execute(()->{
      try{
        JSONArray input=Core.ask(request,EMPTY).optJSONArray("plans");ArrayList<JSONObject> list=new ArrayList<>();
        if(input!=null)for(int i=0;i<input.length();i++){JSONObject x=input.optJSONObject(i);
          if(x!=null&&"active".equals(x.optString("status"))&&x.optInt("nextIndex",-1)>=0&&Home53Rules.withinWeek(x.optString("nextDue"),today,until))list.add(x);}
        list.sort(Comparator.comparing((JSONObject x)->x.optString("nextDue")).thenComparing(x->x.optString("id")));
        JSONArray next=new JSONArray();for(JSONObject x:list)next.put(x);
        a.runOnUiThread(()->{if(!ok()||queried!=snapshot||a.data!=snapshot||!today.equals(queriedDay))return;
          duePlans=next;if(next.length()>0&&a.page==0)a.render(false);});
      }catch(Exception e){/* This optional roll-up never changes data. The Plans page owns explicit retry/error UI. */}
    });
  }
  void dashboard(){
    ensure(null);loadUpcoming();
    a.hero();
    if(a.accounts.length()==0){a.nextPane();a.homeWelcome53();return;}
    // Primary pane: assets + posted budget + wide-only account summary.
    if(a.data.optLong("budget")>0)a.homeBudget53();
    a.homeAccounts53(); // Contains its original wide-layout and height guards.
    a.nextPane(); // A no-op on phones.
    if(recipes.length()>0)templateSection();
    if(duePlans.length()>0)billSection();
    if(a.data.optInt("matches")>0)a.homeRecent53();
  }
  private void billSection(){
    a.section(t("近期账单","Upcoming bills"),t("查看计划","View plans"),a.plans::open);LinearLayout card=a.card();
    for(int i=0;i<Math.min(4,duePlans.length());i++){
      JSONObject p=duePlans.optJSONObject(i);if(i>0)a.divider(card);
      String date=p.optString("nextDue");String due=date.compareTo(LocalDate.now().toString())<0?t("已逾期","Overdue"):t("预计","Planned");
      a.full(card,a.line(a.hidden?"clock":p.optString("icon","clock"),a.hidden?DIM:AMBER,a.hidden?t("账单","Bill")+" "+(i+1):p.optString("name"),due+" · "+PlanUi.dateLabel(date)+" · "+a.plans.price(p.optString("currency"),p.optString("nextAmount")),a.plans::open));
    }
    a.full(a.content,card);
  }
  private void redraw(){if(ok()&&a.page==0)a.render(false);}
  void templates(){
    if(!ok()||a.saving)return;
    ensure(()->{
      if(!loadFailure.isEmpty()){LinearLayout b=a.col();a.hint(b,loadFailure);a.panel(templatesTitle(),b,t("重试","Retry"),()->{ready=false;templates();});return;}
      if(a.hidden){a.note(t("请先显示金额，再管理模板。","Show amounts before managing templates."));return;}
      LinearLayout b=a.col();a.hint(b,t("模板仅在本机保存，不随账本同步。从首页轻点即按今天记入一笔流水；长按可先调整本次记录，不会付款。","Templates stay on this device and do not sync. On Home, tap to record an entry for today, or hold to adjust just that entry. No payments are made."));
      a.full(b,a.button(t("新建模板","New template"),true,()->edit(null)));
      if(recipes.length()==0)a.hint(b,t("还没有随手记模板。可先保存一笔常用的支出或收入。","No templates yet. Save a frequently used expense or income here."));
      for(int i=0;i<recipes.length();i++){
        JSONObject x=recipes.optJSONObject(i);View row=a.line(icon(x),a.colorFor(x.optString("kind"),x.optString("cat")),x.optString("name"),caption(x),()->edit(x));
        row.setTag("home53.manage."+x.optString("id"));a.full(b,row);if(i+1<recipes.length())a.divider(b);
      }
      a.panel(templatesTitle(),b,null,null);
    });
  }
  private String icon(JSONObject x){String icon=x.optString("icon");return icon.isEmpty()?a.library.glyph(x.optString("kind"),x.optString("cat")):icon;}
  private String invalid(JSONObject x){
    String id=x.optString("a"),type=x.optString("kind"),cat=x.optString("cat");
    if(!a.active(id))return t("账户不可用，请编辑模板","Account unavailable; edit the template");
    if(!FxUi.ccy(a.byId.get(id)).equals(x.optString("currency")))return t("账户币种已不同，请重新填写金额","Account currency differs; re-enter the amount");
    if(!categoryExists(type,cat))return t("分类已变更，请重新选择","Category changed; choose it again");
    return "";
  }
  private boolean categoryExists(String kind,String cat){
    String top=Forms.parentCat(cat);if(!a.library.keys(kind,"",false).contains(top)||!a.library.available(kind,cat))return false;
    List<String> available=a.library.keys(kind,top,false);
    for(String sub:Forms.detailsOf(cat))if(!available.contains(top+"·"+sub))return false;
    return true;
  }
  private String caption(JSONObject x){
    if(a.hidden)return "••••";String err=invalid(x);return err.isEmpty()?
      (x.optString("kind").equals("in")?Lang.t("收入"):Lang.t("支出"))+" · "+a.name(x.optString("a"))+" · "+x.optString("currency")+" "+x.optString("amount"):err;
  }
  private void templateSection(){
    a.section(templatesTitle(),t("管理","Manage"),this::templates);LinearLayout box=a.card();
    for(int i=0;i<Math.min(4,recipes.length());i++){
      JSONObject x=recipes.optJSONObject(i);boolean privateMode=a.hidden;
      String name=privateMode?t("随手记模板","Quick template")+" "+(i+1):x.optString("name");
      if(i>0)a.divider(box);
      View row=a.line(privateMode?"star":icon(x),privateMode?DIM:a.colorFor(x.optString("kind"),x.optString("cat")),name,caption(x),()->tap(x));
      row.setTag("home53.post."+x.optString("id"));row.setOnLongClickListener(v->{temporary(x);return true;});
      a.full(box,row);
    }
    if(recipes.length()>4){a.divider(box);a.full(box,a.button(t("所有随手记模板","All quick templates"),false,this::allTemplates));}
    a.full(a.content,box);
  }
  private void allTemplates(){
    if(!ok())return;LinearLayout b=a.col();a.hint(b,t("轻点记账，长按仅调整本次。","Tap to record; hold to adjust once."));
    for(int i=0;i<recipes.length();i++){
      JSONObject x=recipes.optJSONObject(i);boolean hide=a.hidden;
      View v=a.line(hide?"star":icon(x),SKY,hide?templatesTitle()+" "+(i+1):x.optString("name"),caption(x),()->tap(x));
      v.setOnLongClickListener(w->{temporary(x);return true;});a.full(b,v);
    }
    a.panel(templatesTitle(),b,null,null);
  }
  private boolean canPost(JSONObject x){
    if(!ok()||a.saving)return false;
    if(a.hidden){a.note(t("请先显示金额，再使用模板。","Show amounts before using a template."));return false;}
    String err=invalid(x);if(!err.isEmpty()){a.note(err);return false;}
    return true;
  }
  private void temporary(JSONObject x){
    if(!canPost(x))return;
    // Fresh regular editor, not an edit of an earlier transaction or of the template.
    a.dismiss();Forms.Editor ed=a.new Editor(null,x.optString("a"),false);
    ed.type=x.optString("kind");ed.cat=x.optString("cat");ed.today=true;ed.explicitSource=true;ed.show();
    ed.amount.setText(x.optString("amount"));ed.amount.setSelection(ed.amount.length());ed.noteField.setText(x.optString("note"));
    a.note(t("仅调整本次记录，不改变模板。","Changes apply only to this entry."));
  }
  private void tap(JSONObject x){
    if(!canPost(x))return;
    String recipe=x.optString("id");long now=SystemClock.elapsedRealtime();
    if(recipe.equals(lastUsed)&&lastUse>=0&&now-lastUse<1000)return;
    lastUsed=recipe;lastUse=now;
    final String account=x.optString("a"),currency=x.optString("currency"),type=x.optString("kind"),category=x.optString("cat");
    final String id=Ui.uuid(),today=LocalDate.now().toString();
    final JSONObject event=obj("op","row","id",id,"kind",type,"a",account,"b","","day",today,"cat",category,"amount",x.optString("amount"),"note",x.optString("note"),"postingRate","");
    final JSONObject request=a.request();final Dialog owner=a.sheet;
    a.work(()->{
      // Serialized behind prior restores/merges; verify the actual account in the latest authorized ledger.
      JSONObject live=Core.ask(request,EMPTY);JSONArray accounts=live.getJSONArray("accounts");
      JSONObject source=null;for(int i=0;i<accounts.length();i++){JSONObject acct=accounts.getJSONObject(i);if(account.equals(acct.optString("id"))){source=acct;break;}}
      LocalProfile prof=LocalProfile.load(a);
      if(source==null || !currency.equals(FxUi.ccy(source)) || !prof.readable || prof.archived(account))
        throw new IllegalArgumentException(t("模板账户已变更，请重新选择。","The template account changed. Choose an account again."));
      if(live.optBoolean("hidden") || !categoryInSnapshot(live,type,category))throw new IllegalArgumentException(t("隐私状态或模板分类已改变，请刷新后重试。","Privacy or category settings changed. Refresh and try again."));
      Core.save(a.getApplicationContext(),event,EMPTY);return true;
    },saved->{
      if(owner!=null&&owner==a.sheet)a.dismiss();
      a.budgetAlert=type.equals("out");a.refresh(false);a.offerUndo(id,today,null);
    },why->{lastUsed="";a.note(why);});
  }
  private static boolean has(JSONArray arr,String key){
    if(arr!=null)for(int i=0;i<arr.length();i++)if(key.equals(arr.optString(i)))return true;
    return false;
  }
  private static boolean categoryInSnapshot(JSONObject live,String kind,String cat){
    String parent=Forms.parentCat(cat);
    JSONObject libs=live.optJSONObject("library");JSONObject map=libs==null?null:libs.optJSONObject(kind);
    JSONObject entry=map==null?null:map.optJSONObject(parent);
    if((!has(live.optJSONArray(kind+"Cats"),parent) && entry==null) || (entry!=null&&entry.optBoolean("hidden")))return false;
    JSONObject catalog=live.optJSONObject("catalog");JSONObject ids=catalog==null?null:catalog.optJSONObject(kind);
    for(String s:Forms.detailsOf(cat)){
      JSONObject part=map==null?null:map.optJSONObject(parent+"·"+s);
      // Builtins and custom leaf IDs come from the same live catalog as the picker.
      if((!has(ids==null?null:ids.optJSONArray(parent),s)&&part==null)||(part!=null&&part.optBoolean("hidden")))return false;
    }
    return true;
  }
  private static final String[] GLYPHS={"","star","wallet","clock","list","target"};
  private static String glyphLabel(String key){
    switch(key){case "star":return t("收藏","Star");case "wallet":return t("钱包","Wallet");case "clock":return t("时钟","Clock");case "list":return t("清单","List");case "target":return t("目标","Target");default:return t("跟随分类","Use category icon");}
  }
  void edit(JSONObject existing){
    if(!ok()||a.saving||a.hidden)return;
    if(existing==null && recipes.length()>=Quick53Store.LIMIT){a.note(t("最多保存 48 个模板。","You can save up to 48 templates."));return;}
    List<String> ids=a.plans.activeAccounts();
    if(ids.isEmpty()){LinearLayout b=a.col();a.hint(b,t("先添加或恢复一个账户，再建立模板。","Add or restore an account before creating a template."));a.panel(templatesTitle(),b,Lang.t("添加账户"),()->a.account(null));return;}
    String acc=ids.contains(a.profile.payment())?a.profile.payment():ids.get(0);
    List<String> cats=a.library.keys("out","",false);
    JSONObject draft=existing==null?obj("id",Ui.uuid(),"name","","a",acc,"currency",FxUi.ccy(a.byId.get(acc)),"kind","out","cat",cats.isEmpty()?"":cats.get(0),"amount","","note","","icon",""):copy(existing);
    form(draft,existing!=null);
  }
  private static JSONObject copy(JSONObject x){
    try{return new JSONObject(x.toString());}catch(JSONException impossible){throw new IllegalStateException(impossible);}
  }
  private void form(JSONObject d,boolean editing){
    if(!ok()||a.hidden)return;
    String c=d.optString("currency"),kind=d.optString("kind"),cat=d.optString("cat"),acc=d.optString("a");
    LinearLayout b=a.col();a.hint(b,t("保存模板不会记账。以后点击首页模板才会按今天记一笔。","Saving a template does not post anything. Tapping it on Home records one entry dated today."));
    a.label(b,t("模板名称","Template name"));EditText name=a.edit(t("例如：通勤","e.g. Commute"),d.optString("name"),50);name.setContentDescription(t("模板名称","Template name"));a.full(b,name);
    a.label(b,Lang.t("金额")+" · "+c);EditText amount=a.edit(FxCurrency.digits(c)==0?"0":"0.00",d.optString("amount"),20);
    amount.setRawInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);amount.setContentDescription(t("模板金额","Template amount"));a.full(b,amount);
    a.label(b,Lang.t("备注"));EditText memo=a.edit(t("每笔流水的备注（可选）","Entry note (optional)"),d.optString("note"),100);memo.setContentDescription(t("模板备注","Template note"));a.full(b,memo);
    Runnable collect=()->{put(d,"name",name.getText().toString().trim());put(d,"amount",a.amountText(amount));put(d,"note",memo.getText().toString().trim());};
    a.full(b,a.line("list",SKY,t("记账类型","Entry type"),"out".equals(kind)?Lang.t("支出"):Lang.t("收入"),()->{
      collect.run();a.plans.chooser(t("记账类型","Entry type"),Arrays.asList(Lang.t("支出"),Lang.t("收入")),kind.equals("out")?0:1,i->{
        String next=i==0?"out":"in";if(!kind.equals(next)){put(d,"kind",next);List<String> keys=a.library.keys(next,"",false);put(d,"cat",keys.isEmpty()?"":keys.get(0));}form(d,editing);});
    }));
    a.full(b,a.line("wallet",SKY,Lang.t("账户"),a.name(acc)+" · "+c,()->{
      collect.run();List<String> ids=a.plans.activeAccounts();a.accountChooser(Lang.t("账户"),ids,acc,i->{String id=ids.get(i),newC=FxUi.ccy(a.byId.get(id));Runnable change=()->{
        put(d,"a",id);put(d,"currency",newC);if(!newC.equals(c))put(d,"amount","");form(d,editing);};
        if(!c.equals(newC)&&!d.optString("amount").isEmpty())a.confirm(t("更改模板币种？","Change template currency?"),t("请按新币种重新填写金额。","The existing amount will be cleared."),t("更改","Change"),change);else change.run();});
    }));
    a.full(b,a.line(a.library.glyph(kind,cat),a.colorFor(kind,cat),Lang.t("分类"),cat.isEmpty()?Lang.t("未选择"):a.library.title(kind,cat),()->{
      collect.run();a.pickDetail(kind,"",cat,false,key->{put(d,"cat",key);form(d,editing);});
    }));
    a.full(b,a.line(icon(d),SKY,t("模板图标","Template icon"),glyphLabel(d.optString("icon")),()->{
      collect.run();ArrayList<String> options=new ArrayList<>();for(String k:GLYPHS)options.add(glyphLabel(k));
      a.plans.chooser(t("模板图标","Template icon"),options,Arrays.asList(GLYPHS).indexOf(d.optString("icon")),index->{put(d,"icon",GLYPHS[index]);form(d,editing);});
    }));
    if(!"CNY".equals(c))a.hint(b,t("轻点只记原币，不会使用今天的估值报价。要填写实际汇率，长按模板后录入。","A tap posts the original currency without a historical rate. Hold the template to enter the actual rate."));
    if(editing){a.space(b,S16);a.full(b,a.button(t("删除此模板","Delete template"),false,()->a.confirm(t("删除这个模板？","Delete this template?"),t("不会删除已经记录的流水。","Previously posted entries stay in your ledger."),Lang.t("删除"),()->persist(d,true))));}
    a.panel(editing?t("编辑模板","Edit template"):t("新建模板","New template"),b,t("保存模板","Save template"),()->{
      collect.run();if(d.optString("name").isEmpty()){name.setError(t("填写模板名称","Enter a template name"));return;}
      if(d.optString("amount").isEmpty()){amount.setError(t("填写金额","Enter an amount"));return;}
      String why=invalid(d);if(!why.isEmpty()){a.note(why);return;}persist(d,false);
    });
  }
  private void persist(JSONObject d,boolean del){
    if(a.saving||!ok()||!ready||!loadFailure.isEmpty()||a.hidden)return;
    final String expected=seen;
    a.work(()->{
      JSONObject change=copy(d);
      if(!del){
        // Normalize by the Rust fixed-point amount parser; Java does not round decimal money.
        String c=change.getString("currency");JSONObject normalized=Core.ask(obj("op","fxMath","fn","convert","from",c,"to",c,"fromRate","1","toRate","1","amount",change.getString("amount")),EMPTY);
        if(normalized.getLong("minor")<=0)throw new IllegalArgumentException(t("金额必须大于零","The amount must be positive"));
        put(change,"amount",normalized.getString("amount"));
      }
      JSONArray old=new JSONArray(expected),next=new JSONArray();boolean replaced=false;
      for(int i=0;i<old.length();i++){JSONObject row=old.getJSONObject(i);if(change.optString("id").equals(row.optString("id"))){
        if(!del)next.put(change);replaced=true;
      }else next.put(row);}
      if(!del&&!replaced)next.put(change);
      Quick53Store.write(a.getApplicationContext(),expected,next);return next;
    },next->{recipes=next;seen=next.toString();a.dismiss();redraw();templates();},a::note);
  }
}

