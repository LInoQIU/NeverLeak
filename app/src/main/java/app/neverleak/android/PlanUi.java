package app.neverleak.android;

import android.app.Dialog;
import android.app.DatePickerDialog;
import android.content.res.Configuration;
import android.view.ContextThemeWrapper;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;
import static app.neverleak.android.Core.*;
import static app.neverleak.android.Ui.*;

/** Foreground-only planned bookkeeping; all ledger arithmetic and occurrence identity live in Rust. */
final class PlanUi {
  private final MainActivity a;
  private volatile int epoch;
  private boolean pending;
  PlanUi(MainActivity a) { this.a=a; }
  static String tr(String zh,String en){return Lang.either(zh,en);}
  static String title(){return tr("计划记账","Scheduled entries");}
  static String today(){return LocalDate.now().toString();}
  static JSONArray arr(JSONObject o,String k){JSONArray x=o.optJSONArray(k);return x==null?new JSONArray():x;}
  static String dateLabel(String iso){
    try{return Lang.displayDate(LocalDate.parse(iso));}catch(RuntimeException e){return "—";}
  }
  static String status(String s){
    switch(s){
      case "active": return tr("进行中","Active");
      case "paused": return tr("已暂停","Paused");
      case "settled": return tr("已结清","Settled");
      case "cancelled": return tr("已终止","Ended");
      default: return tr("已完成","Finished");
    }
  }
  static boolean allPaid(JSONObject p){
    return "installment".equals(p.optString("kind")) && "active".equals(p.optString("status")) && p.optInt("nextIndex",-1)<0 && p.optString("remaining","").matches("0+(?:[.]0+)?");
  }
  static String shownStatus(JSONObject p){return allPaid(p)?tr("已完成","Completed"):status(p.optString("status"));}
  static String kind(boolean installment){return installment?tr("分期","Installment"):tr("订阅","Subscription");}
  static String unit(String s){
    switch(s){case "day":return tr("天","days");case "week":return tr("周","weeks");case "quarter":return tr("季度","quarters");case "year":return tr("年","years");default:return tr("月","months");}
  }
  static String cycle(int n,String u) {
    if(n==1)switch(u){case "day":return tr("每天","Daily");case "week":return tr("每周","Weekly");case "month":return tr("每月","Monthly");case "quarter":return tr("每季度","Quarterly");case "year":return tr("每年","Yearly");}
    return tr("每 ","Every ")+n+" "+unit(u);
  }
  String price(String c,String decimal){return a.hidden?"••••":decimal==null||decimal.isEmpty()||"null".equals(decimal)?"—":c+" "+decimal;}
  JSONArray archived(){
    JSONArray ids=new JSONArray(); if(a.accounts!=null)for(int i=0;i<a.accounts.length();i++){
      JSONObject x=a.accounts.optJSONObject(i);if(x!=null&&a.profile.archived(x.optString("id")))ids.put(x.optString("id"));}
    return ids;
  }
  JSONObject req(String op){return obj("op",op,"today",today(),"archived",archived());}
  void query(JSONObject q,Consumer<JSONObject> done){
    Dialog owner=a.sheet, sub=a.picker; int page=a.page,token=epoch;
    a.work(()->ask(q,EMPTY), result->{if(epoch==token&&a.page==page&&a.sheet==owner&&a.picker==sub)done.accept(result);},a::note);
  }
  // A foreground epoch may post a bounded batch once. Rendering, previews and ordinary startup on v2-v4 never write.
  void resumed(){epoch++;pending=true;}
  void left(){epoch++;pending=false;}
  void ready(){
    if(!pending||!a.loaded||a.data==null||a.locked||!a.foreground||a.saving)return;
    if(a.data.optInt("planCount",0)==0){pending=false;return;}
    final int current=epoch;
    a.root.post(()->{
      if(epoch!=current||!pending||!a.foreground||a.locked||a.saving||a.sheet!=null||a.picker!=null)return;
      pending=false; final JSONObject inspect=req("planView"),run=req("planCatchUp");
      a.work(()->{
        if(epoch!=current||!ask(inspect,EMPTY).optBoolean("autoDue")||epoch!=current)return false;
        Core.save(a.getApplicationContext(),run,EMPTY);return true;
      },posted->{if(posted)a.refresh(false);},a::note);
    });
  }

  void addEntry(LinearLayout list){
    a.full(list,a.line("clock",SKY,title(),tr("分期、订阅和即将到期的记录","Installments, subscriptions and upcoming entries"),this::open));
  }
  void open(){
    if(a.saving){a.note(tr("正在完成上一项操作，请稍候。","Finishing the previous action. Try again in a moment."));return;}
    final Dialog original=a.sheet,originalPicker=a.picker;final Dialog[] waiting={null};final boolean[] finished={false};
    final int token=epoch, page=a.page;final JSONObject q=req("planView");
    Runnable showLoading=()->{
      if(!finished[0]&&token==epoch&&a.alive()&&a.foreground&&!a.locked&&a.page==page&&a.sheet==original&&a.picker==originalPicker){
        LinearLayout b=a.col();TextView info=a.txt(tr("正在读取本地计划…","Loading local plans…"),15,TEXT,false);
        info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);a.full(b,info);
        ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setIndeterminate(true);a.full(b,bar);
        waiting[0]=a.panel(title(),b,null,null);
      }
    };
    a.root.postDelayed(showLoading,220);
    a.work(()->ask(q,EMPTY),out->{finished[0]=true;a.root.removeCallbacks(showLoading);
      if(token==epoch&&a.page==page&&(waiting[0]!=null?a.sheet==waiting[0]:a.sheet==original&&a.picker==originalPicker))menu(out);
    },why->{finished[0]=true;a.root.removeCallbacks(showLoading);
      if(token!=epoch||a.page!=page||(waiting[0]!=null?a.sheet!=waiting[0]:a.sheet!=original||a.picker!=originalPicker))return;
      LinearLayout b=a.col();line(b,"info",AMBER,tr("暂时无法读取计划","Couldn’t load plans"),why,null);
      message(b,tr("账本没有被修改。你可以重试，或关闭此页。","The ledger has not changed. Retry or close this page."));
      btn(b,tr("重试","Retry"),true,this::open);a.panel(title(),b,null,null);
    });
  }
  void line(LinearLayout body,String icon,int color,String title,String sub,Runnable click){
    if(body.getChildCount()>0)a.divider(body);
    a.full(body,a.line(icon,color,title,sub,click));
  }
  void btn(LinearLayout b,String text,boolean primary,Runnable action){
    a.space(b,S8);TextView v=a.button(text,primary,action);v.setMinHeight(a.dp(HIT));a.full(b,v);
  }
  void message(LinearLayout b,String s){a.hint(b,s);}
  String planName(JSONObject p){return a.hidden?"••••":p.optString("name");}
  void menu(JSONObject report){menu(report,0);}
  void menu(JSONObject report,int offset){
    LinearLayout b=a.col();
    message(b,tr("计划只在本机账本中生成流水，不会发起付款。","Plans create ledger entries only. They never make payments."));
    btn(b,tr("新建分期","New installment"),false,()->edit(null,true));
    btn(b,tr("新建订阅","New subscription"),false,()->edit(null,false));
    JSONArray plans=arr(report,"plans"),due=arr(report,"due");
    if(due.length()>0){a.label(b,tr("待确认或补记","Ready to post"));Set<String> shown=new HashSet<>();for(int i=0;i<due.length()&&shown.size()<8;i++){
      JSONObject o=due.optJSONObject(i);if(o==null)continue;JSONObject p=find(plans,o.optString("id"));if(p==null||!shown.add(p.optString("id")))continue;
      String d=o.optString("day"),label=d.compareTo(today())<0?tr("已逾期","Overdue"):tr("今日到期","Due today");
      line(b,"clock",AMBER,planName(p),label+" · "+dateLabel(d)+" · "+price(o.optString("currency"),o.optString("amount")),()->detail(p));
    }if(due.length()>8||report.optBoolean("moreDue"))message(b,tr("下方可按计划逐期处理其他到期记录。","Open a plan below to review its other due entries."));}
    a.label(b,tr("我的计划","My plans"));
    if(plans.length()==0)message(b,tr("还没有计划。新建一个，先预览日期和金额，再保存。","No plans yet. Create one to preview dates and amounts before saving."));
    for(int i=offset;i<Math.min(offset+24,plans.length());i++){JSONObject p=plans.optJSONObject(i);if(p==null)continue;
      boolean inst="installment".equals(p.optString("kind"));String sub=kind(inst)+" · "+shownStatus(p);
      if(p.optInt("nextIndex",-1)>=0)sub+="\n"+dateLabel(p.optString("nextDue"))+" · "+price(p.optString("currency"),p.optString("nextAmount"));
      line(b,p.optString("icon",inst?"list":"clock"),inst?PURPLE:SKY,planName(p),sub,()->detail(p));
    }
    if(offset>0)btn(b,tr("上一页","Previous page"),false,()->menu(report,offset-24));
    if(offset+24<plans.length())btn(b,tr("下一页","Next page"),false,()->menu(report,offset+24));
    JSONArray f=arr(report,"forecast");if(f.length()>0)btn(b,tr("查看 7 天 / 30 天预测","View 7- and 30-day forecast"),false,()->forecast(f));
    a.panel(title(),b,null,null);
  }
  JSONObject find(JSONArray list,String id){for(int i=0;i<list.length();i++){JSONObject p=list.optJSONObject(i);if(p!=null&&id.equals(p.optString("id")))return p;}return null;}
  void forecast(JSONArray entries){forecast(entries,0);}
  void forecast(JSONArray entries,int offset){
    LinearLayout b=a.col();message(b,tr("按账户原币预测未来支出；预测不计入实际流水，也不会更改余额。","Forecasts use each account’s currency. They are not posted entries and do not change balances."));
    for(int i=offset;i<Math.min(offset+16,entries.length());i++){JSONObject f=entries.optJSONObject(i);if(f==null)continue;
      String c=f.optString("currency"),id=f.optString("a"),d=f.optString("firstShortfall","");
      String sub=tr("当前余额：","Balance: ")+price(c,f.optString("balance"))+"\n"+tr("预计支出：","Planned spending: ")+price(c,f.optString("planned"))+"\n"+tr("预计不足：","Estimated shortfall: ")+price(c,f.optString("shortfall"));
      if(!a.hidden&&!d.isEmpty()&&!d.equals("null"))sub+="\n"+tr("首次不足：","First shortfall: ")+dateLabel(d);
      line(b,"wallet",SKY,a.name(id)+" · "+f.optInt("days")+tr(" 天"," days"),sub,null);
      if(!a.hidden&&!d.isEmpty()&&!d.equals("null")&&a.activeCount>1&&a.active(id))
        btn(b,tr("记录转入 · ","Record transfer to ")+a.name(id),false,()->a.planTransferTo(id));
    }
    if(offset>0)btn(b,tr("上一页","Previous page"),false,()->forecast(entries,offset-16));
    if(offset+16<entries.length())btn(b,tr("下一页","Next page"),false,()->forecast(entries,offset+16));
    btn(b,tr("返回计划","Back to plans"),false,this::open);a.panel(tr("余额预测","Balance forecast"),b,null,null);
  }
  JSONObject action(JSONObject p,String verb){JSONObject q=req("planAction");put(q,"id",p.optString("id"));put(q,"action",verb);
    put(q,"index",p.optInt("nextIndex",-1));if(p.has("rev"))put(q,"expectedRev",p.optString("rev"));return q;}
  void changed(JSONObject event,String msg){a.save(event,msg,this::open);}
  void detail(JSONObject p){
    if(!a.requireVisibleAmounts())return;
    LinearLayout b=a.col();boolean inst="installment".equals(p.optString("kind"));String state=p.optString("status"),c=p.optString("currency");
    int index=p.optInt("nextIndex",-1);String due=p.optString("nextDue","");
    ReceiptUi.plan(a,b,p);
    boolean active="active".equals(state)&&!allPaid(p),paused="paused".equals(state);
    if(active&&index>=0&&due.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")&&due.compareTo(today())<=0){
      btn(b,tr("确认本期入账","Post this occurrence"),true,()->post(p,false));
      btn(b,tr("跳过本期","Skip this occurrence"),false,()->a.confirm(tr("跳过本期？","Skip this occurrence?"),inst?tr("本期不生成流水，也不减免本金。未付本金可在结清时处理。","No entry will be posted. Skipping does not forgive principal; the unpaid amount can be settled later."):tr("本期不会生成流水，后续日期保持原约定。","No entry will be created for this occurrence. Future dates keep their original schedule."),tr("跳过","Skip"),()->changed(action(p,"skip"),tr("已跳过本期","Occurrence skipped"))));
    }
    if(active||paused){
      btn(b,tr("编辑未来期次","Edit future occurrences"),false,()->edit(p,inst));
      if(inst&&!p.optString("remaining","0").matches("0+(?:[.]0+)?"))btn(b,tr("提前结清","Settle early"),false,()->post(p,true));
      if(active)btn(b,tr("暂停计划","Pause plan"),false,()->a.confirm(tr("暂停这个计划？","Pause this plan?"),tr("暂停期间不会入账。已记流水不会改变。","Nothing will post while paused. Existing entries stay unchanged."),tr("暂停","Pause"),()->changed(action(p,"pause"),tr("计划已暂停","Plan paused"))));
      else btn(b,tr("恢复计划","Resume plan"),false,()->a.confirm(tr("恢复这个计划？","Resume this plan?"),tr("从恢复日起继续；暂停期间错过的期次不会自动补记。","Continue from today. Missed occurrences will not be posted automatically."),tr("恢复","Resume"),()->changed(action(p,"resume"),tr("计划已恢复","Plan resumed"))));
      btn(b,tr("终止计划","End plan"),false,()->a.confirm(tr("终止这个计划？","End this plan?"),tr("停止后续期次并保留已经记入的流水。这不会向服务商取消订阅。","Stops future occurrences and keeps posted entries. This does not cancel a subscription with its provider."),tr("终止","End plan"),()->changed(action(p,"cancel"),tr("计划已终止","Plan ended"))));
    }
    btn(b,tr("返回计划","Back to plans"),false,this::open);a.panel(planName(p),b,null,null);
  }
  void post(JSONObject p,boolean settle){
    if(a.hidden){a.note(tr("请先显示金额，再核对本次入账。","Show amounts first so you can review this entry."));return;}
    if(!a.active(p.optString("a"))){a.note(tr("请先恢复此账户，或将计划改到可用账户。","Restore this account or move the plan to an active account first."));return;}
    LinearLayout b=a.col();String c=p.optString("currency"),value=p.optString(settle?"remaining":"nextAmount");
    message(b,p.optString("name")+" · "+a.name(p.optString("a"))+"\n"+(settle?tr("剩余本金：","Remaining principal: "):tr("本期应记：","Occurrence amount: "))+price(c,value));
    message(b,settle?tr("结清只记剩余本金和你明确填写的结清费，不会重复计入未来利息。","Settlement records only remaining principal and the fee you enter, not future interest."):tr("流水采用这期的约定日期：","This entry uses the scheduled date: ")+dateLabel(p.optString("nextDue")));
    final EditText fee=settle?number(b,tr("结清费（可选）","Settlement fee (optional)"),"",c):null;
    final EditText rate;
    if(!"CNY".equals(c)){
      String label=tr("记账时的汇率（可选）","Posting rate (optional)");a.label(b,label);
      rate=FxUi.decimal(a,FxCurrency.rateHint(c,"CNY"),"");rate.setContentDescription(label);rate.setHintTextColor(SUB);rate.setBackground(a.box(FIELD,FIELD_RADIUS,DIM));
      a.full(b,FxUi.rateRow(a,rate,c,"CNY",label));
      message(b,tr("留空时只记原币，不计入人民币收支统计。不会使用今天的估值汇率补写历史。","Leave blank to record only the original currency, excluding it from CNY totals. Today’s valuation rate will not be applied to history."));
    }else rate=null;
    a.panel(settle?tr("提前结清","Settle early"):tr("本期入账","Post occurrence"),b,settle?tr("核对结清","Review settlement"):tr("确认入账","Confirm entry"),()->{
      JSONObject q=action(p,settle?"settle":"post");String entered=fee==null?"":a.amountText(fee);
      if(fee!=null)put(q,"settlementFee",entered.isEmpty()?"0":entered);
      if(rate!=null)put(q,"rate",rate.getText().toString().trim());
      Runnable save=()->changed(q,settle?tr("已结清","Plan settled"):tr("已记入账本","Entry posted"));
      if(settle)a.confirm(tr("结清这笔分期？","Settle this installment?"),tr("剩余本金：","Remaining principal: ")+price(c,value)+"\n"+tr("本次结清费：","Settlement fee: ")+price(c,entered.isEmpty()?"0":entered)+"\n"+tr("仅生成账本记录，不会付款。","This creates a ledger entry only, not a payment."),tr("确认结清","Confirm settlement"),save);
      else save.run();
    });
  }

  EditText field(LinearLayout b,String label,String hint,String value,int max){
    TextView l=a.txt(label,13,SUB,true);a.space(b,S16);a.full(b,l);a.space(b,S8);
    EditText e=a.edit(hint,value,max);e.setHintTextColor(SUB);e.setBackground(a.box(FIELD,FIELD_RADIUS,DIM));e.setId(View.generateViewId());l.setLabelFor(e.getId());a.full(b,e);return e;
  }
  EditText number(LinearLayout b,String label,String value,String c){
    EditText e=field(b,label,FxCurrency.digits(c)==0?"0":"0.00",value,36);
    e.setRawInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);return e;
  }
  static final class Draft {
    String id,name,kind,acc,cat,first,unit,every,count,amount,fee,interest,rev,icon;
    boolean auto,existing,lockedTerms;
  }
  List<String> activeAccounts(){
    ArrayList<String> ids=new ArrayList<>();if(a.accounts!=null)for(int i=0;i<a.accounts.length();i++){
      JSONObject p=a.accounts.optJSONObject(i);if(p!=null&&a.active(p.optString("id")))ids.add(p.optString("id"));
    }return ids;
  }
  void edit(JSONObject p,boolean installment){
    if(a.hidden&&p!=null){a.note(tr("请先显示金额，再编辑计划。","Show amounts before editing a plan."));return;}
    List<String> ids=activeAccounts();
    if(ids.isEmpty()){LinearLayout b=a.col();message(b,tr("先添加或恢复一个账户，才能记录计划支出。","Add or restore an account before scheduling spending."));
      btn(b,tr("添加账户","Add account"),true,()->a.account(null));if(a.accounts!=null&&a.accounts.length()>0)btn(b,tr("查看归档账户","View archived accounts"),false,a::archiveList);
      a.panel(title(),b,null,null);return;}
    Draft d=new Draft();d.existing=p!=null;d.id=p==null?Ui.uuid():p.optString("id");d.name=p==null?"":p.optString("name");d.kind=installment?"installment":"subscription";
    d.acc=p==null?(ids.contains(a.profile.payment())?a.profile.payment():ids.get(0)):p.optString("a");
    List<String> groups=a.library.keys("out","",false);d.cat=p==null?(groups.isEmpty()?"":groups.get(0)):p.optString("cat");
    d.first=p==null?today():p.optString("first",today());d.unit=p==null?"month":p.optString("unit","month");d.every=p==null?"1":String.valueOf(p.optInt("every",1));
    d.count=p==null?"3":String.valueOf(p.optInt("count",3));d.amount=p==null?"":p.optString("amount",p.optString("total"));
    d.fee=p==null?"":p.optString("fee");d.interest=p==null?"":p.optString("interest");d.auto=p!=null&&p.optBoolean("auto");d.rev=p==null?"":p.optString("rev","");
    d.icon=p==null?(installment?"list":"clock"):p.optString("icon",installment?"list":"clock");
    d.lockedTerms=p!=null&&Math.max(0,p.optInt("nextIndex",0))>0;editor(d);
  }
  interface Select {void set(int n);}
  void chooser(String head,List<String> labels,int selected,Select callback){
    LinearLayout b=a.col();for(int i=0;i<labels.size();i++){final int k=i;
      a.full(b,a.act(a.option("list",SKY,labels.get(i),"",null,i==selected),()->{a.closePicker();callback.set(k);}));}
    a.showPanel(head,b,null,null,null,true);
  }
  void category(String selected, Consumer<String> cb){
    List<String> roots=a.library.keys("out","",false);LinearLayout box=a.col();
    for(String root:roots)line(box,a.library.glyph("out",root),a.colorFor("out",root),a.library.title("out",root),"",()->{
      List<String> leaves=a.library.keys("out",root,false);
      if(leaves.isEmpty()){a.closePicker();cb.accept(root);return;}
      LinearLayout sub=a.col();line(sub,"check",SKY,a.library.title("out",root),tr("仅使用大类","Use this category"),()->{a.closePicker();cb.accept(root);});
      for(String k:leaves)line(sub,a.library.glyph("out",k),a.colorFor("out",k),a.library.title("out",k),k.equals(selected)?tr("已选","Selected"):"",()->{a.closePicker();cb.accept(k);});
      a.showPanel(tr("选择分类","Choose a category"),sub,null,null,null,true);
    });
    a.showPanel(tr("选择支出分类","Choose expense category"),box,null,null,null,true);
  }
  void date(String iso,Consumer<String> done){
    LocalDate d=LocalDate.parse(iso);Configuration locale=new Configuration(a.getResources().getConfiguration());locale.setLocale(Lang.locale());
    ContextThemeWrapper themed=new ContextThemeWrapper(a,a.themeStyle53());themed.applyOverrideConfiguration(locale);
    DatePickerDialog dialog=new DatePickerDialog(themed, (picker,y,m,i)->done.accept(LocalDate.of(y,m+1,i).toString()),d.getYear(),d.getMonthValue()-1,d.getDayOfMonth());
    a.secure(dialog.getWindow());dialog.show();
  }
  void editor(Draft d){
    final boolean inst="installment".equals(d.kind);
    String c=FxUi.ccy(a.byId.get(d.acc));LinearLayout b=a.col();
    message(b,tr("只创建本地计划。到期默认由你确认，不会自动付款。","This is a local ledger plan. Confirmation is the default; no payments are made."));
    EditText name=field(b,tr("计划名称","Plan name"),inst?tr("例如：笔记本分期","e.g. Laptop installments"):tr("例如：音乐会员","e.g. Music membership"),d.name,60);
    EditText amount=number(b,(inst?tr("本金总额","Total principal"):tr("每期金额","Price per occurrence"))+" · "+c,d.amount,c);
    EditText count=inst?field(b,tr("期数","Number of installments"),"3",d.count,4):null;
    if(count!=null)count.setRawInputType(InputType.TYPE_CLASS_NUMBER);
    EditText fee=inst?number(b,tr("总手续费（可选）","Total fees (optional)")+" · "+c,d.fee,c):null;
    EditText interest=inst?number(b,tr("总利息（可选）","Total interest (optional)")+" · "+c,d.interest,c):null;
    a.label(b,tr("记账设置","Ledger settings"));
    EditText every=field(b,tr("间隔数","Repeat every"),"1",d.every,4);every.setRawInputType(InputType.TYPE_CLASS_NUMBER);
    Runnable collect=()->{
      d.name=name.getText().toString().trim();d.amount=a.amountText(amount);d.every=every.getText().toString().trim();
      if(inst){d.count=count.getText().toString().trim();d.fee=a.amountText(fee);d.interest=a.amountText(interest);}
    };
    final String[] units={"day","week","month","quarter","year"};
    line(b,"clock",BLUE,tr("周期单位","Frequency unit"),unit(d.unit),()->{collect.run();ArrayList<String> labels=new ArrayList<>();for(String u:units)labels.add(unit(u));
      chooser(tr("周期单位","Frequency unit"),labels,Arrays.asList(units).indexOf(d.unit),k->{d.unit=units[k];editor(d);});});
    line(b,"calendar",SKY,tr("首次日期","First date"),dateLabel(d.first),()->{collect.run();date(d.first,v->{d.first=v;editor(d);});});
    line(b,"wallet",MINT,tr("记账账户","Posting account"),a.name(d.acc)+" · "+c,()->{
      collect.run();List<String> ids=activeAccounts();a.accountChooser(tr("记账账户","Posting account"),ids,d.acc,k->{
        String newId=ids.get(k),to=FxUi.ccy(a.byId.get(newId));Runnable select=()->{d.acc=newId;if(!c.equals(to)){d.amount="";d.fee="";d.interest="";}editor(d);};
        if(!c.equals(to)&&(!d.amount.isEmpty()||!d.fee.isEmpty()||!d.interest.isEmpty()))a.confirm(tr("更改计划币种？","Change plan currency?"),tr("已填金额会清空，请按新币种重新填写。","Entered amounts will be cleared. Re-enter them in the new currency."),tr("更改","Change"),select);else select.run();});});
    line(b,a.library.glyph("out",d.cat),a.colorFor("out",d.cat),tr("支出分类","Expense category"),a.library.title("out",d.cat),()->{collect.run();category(d.cat,k->{d.cat=k;editor(d);});});
    String[] icons={"clock","list","wallet","music","film","digital","star"};String[] labels={tr("时钟","Clock"),tr("清单","List"),tr("钱包","Wallet"),tr("音乐","Music"),tr("影视","Streaming"),tr("数字服务","Digital service"),tr("收藏","Favorite")};
    line(b,d.icon,PURPLE,tr("计划图标","Plan icon"),labels[Math.max(0,Arrays.asList(icons).indexOf(d.icon))],()->{collect.run();LinearLayout list=a.col();
      for(int i=0;i<icons.length;i++){final int n=i;a.full(list,a.act(a.option(icons[n],SKY,labels[n],"",null,icons[n].equals(d.icon)),()->{a.closePicker();d.icon=icons[n];editor(d);}));}
      a.showPanel(tr("选择计划图标","Choose a plan icon"),list,null,null,null,true);});
    line(b,"check",d.auto?MINT:SKY,tr("入账方式","Posting mode"),d.auto?tr("自动生成本地流水","Post locally on return"):tr("每期手动确认","Confirm each occurrence"),()->{
      collect.run();if(d.auto){d.auto=false;editor(d);return;}
      a.confirm(tr("开启自动入账？","Enable automatic posting?"),tr("回到应用并解锁账本后，到期记录才会补记。不保证准点执行，也不会扣款。外币没有交易汇率时只计原币。","Due entries are recorded when you return to the unlocked app, not at an exact time. No payment is made. Foreign-currency entries without a posting rate are recorded in their original currency only."),tr("开启","Enable"),()->{d.auto=true;editor(d);});
    });
    if(d.existing)message(b,d.lockedTerms?tr("已有期次被处理；如要改首期日期或周期，请新建另一项计划。历史流水不会重算。","This plan has processed occurrences. Create a new plan to change the anchor date or frequency. Posted entries are not recalculated."):tr("仅调整尚未生成的期次，历史流水不会重算。","Changes apply to future occurrences only. Posted entries are never recalculated."));
    LinearLayout footer=a.col();TextView missing=a.txt(tr("填写计划名称、金额和周期后可预览。","Enter the name, amount and interval to preview."),13,SUB,false);
    missing.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);a.full(footer,missing);a.space(footer,S8);
    TextView next=a.button(tr("预览计划","Preview plan"),true,()->{collect.run();preview(d);});a.full(footer,next);
    Runnable validate=()->{boolean ok=!name.getText().toString().trim().isEmpty()&&!amount.getText().toString().trim().isEmpty()&&every.length()>0&&(!inst||count.length()>0)&&a.active(d.acc)&&!d.cat.isEmpty();
      next.setEnabled(ok);missing.setVisibility(ok?View.GONE:View.VISIBLE);};
    android.text.TextWatcher watch=new android.text.TextWatcher(){
      public void beforeTextChanged(CharSequence s,int st,int n,int after){}public void onTextChanged(CharSequence s,int st,int before,int n){validate.run();}public void afterTextChanged(android.text.Editable e){}};
    for(EditText e:new EditText[]{name,amount,every,count})if(e!=null)e.addTextChangedListener(watch);validate.run();
    a.showPanel((d.existing?tr("编辑","Edit "):tr("新建","New "))+kind(inst),b,null,null,null,false,footer);
  }
  JSONObject fields(Draft d){
    boolean inst="installment".equals(d.kind);
    if(d.name.isEmpty()||d.acc.isEmpty()||d.cat.isEmpty()||d.amount.isEmpty()||!a.active(d.acc))throw new IllegalArgumentException(tr("请填写名称、金额并选择可用账户和分类。","Enter a name and amount, then choose an active account and category."));
    int every,count;try{every=Integer.parseInt(d.every);count=inst?Integer.parseInt(d.count):0;}catch(NumberFormatException e){throw new IllegalArgumentException(tr("间隔和期数必须是正整数。","Interval and installment count must be positive whole numbers."));}
    if(every<1||(inst&&count<1))throw new IllegalArgumentException(tr("间隔和期数必须是正整数。","Interval and installment count must be positive whole numbers."));
    JSONObject q=req("planPreview");put(q,"id",d.id);put(q,"kind",d.kind);put(q,"name",d.name);put(q,"a",d.acc);put(q,"cat",d.cat);put(q,"first",d.first);
    put(q,"unit",d.unit);put(q,"every",every);put(q,"count",count);put(q,"amount",d.amount);
    put(q,"fee",inst&&!d.fee.isEmpty()?d.fee:"0");put(q,"interest",inst&&!d.interest.isEmpty()?d.interest:"0");put(q,"auto",d.auto);
    put(q,"icon",d.icon);if(!d.rev.isEmpty())put(q,"expectedRev",d.rev);return q;
  }
  void preview(Draft d){
    final JSONObject q;try{q=fields(d);}catch(IllegalArgumentException e){a.note(e.getMessage());return;}
    query(q,preview->{String c=preview.optString("currency",FxUi.ccy(a.byId.get(d.acc)));LinearLayout b=a.col();boolean inst="installment".equals(d.kind);
      a.label(b,d.name+" · "+a.name(d.acc));message(b,cycle(q.optInt("every",1),d.unit)+" · "+(d.auto?tr("自动入账","Automatic posting"):tr("逐期确认","Manual confirmation")));
      if(inst)message(b,tr("共 ","")+q.optInt("count")+tr(" 期，尾差计入最后一期。"," installments; rounding goes to the last one."));
      else message(b,tr("年度预计：","Estimated annual cost: ")+price(c,preview.optString("annual")));
      JSONArray periods=arr(preview,"periods");for(int i=0;i<periods.length();i++){JSONObject o=periods.optJSONObject(i);if(o==null)continue;
        String sub=price(c,o.optString("amount"));if(inst)sub+="\n"+tr("本金 ","Principal ")+price(c,o.optString("principal"))+" · "+tr("手续费 ","Fees ")+price(c,o.optString("fee"))+" · "+tr("利息 ","Interest ")+price(c,o.optString("interest"));
        line(b,"calendar",SKY,tr("第 ","#")+(o.optInt("index",i)+1)+tr(" 期 · "," · ")+dateLabel(o.optString("day")),sub,null);
      }
      JSONObject last=preview.optJSONObject("last");
      if(inst&&last!=null&&periods.length()>0&&last.optInt("index")>periods.optJSONObject(periods.length()-1).optInt("index"))
        line(b,"calendar",SKY,tr("末期 · ","Final occurrence · ")+dateLabel(last.optString("day")),price(c,last.optString("amount")),null);
      if(periods.length()<q.optInt("count")||!inst)message(b,tr("仅显示近期的预览，不是已记流水。","Only upcoming occurrences are shown. These are not posted entries."));
      if(!d.existing)message(b,tr("首次保存计划会升级本地账本格式，并先备份旧版账本。旧版应用无法读取含计划的账本。","Saving your first plan upgrades the local ledger format and backs up the previous ledger first. Older app versions cannot open a ledger with plans."));
      a.showPanel(tr("计划预览","Plan preview"),b,null,tr("保存计划","Save plan"),()->{
        a.closePicker();put(q,"op","planSave");changed(q,tr("计划已保存","Plan saved"));
      },true);
    });
  }
  void checkArchive(JSONObject account,Runnable allow){
    if(a.data==null||!a.data.has("planCount")){a.note(tr("请稍候，账户和计划还在加载。","Accounts and plans are still loading."));return;}
    if(a.data.optInt("planCount")==0){allow.run();return;}
    query(req("planView"),view->{JSONArray plans=arr(view,"plans");List<String> names=new ArrayList<>();
      for(int i=0;i<plans.length();i++){JSONObject p=plans.optJSONObject(i);if(p!=null&&account.optString("id").equals(p.optString("a"))&&p.optString("status").equals("active")&&!allPaid(p))names.add(planName(p));}
      if(names.isEmpty()){allow.run();return;}
      String values=String.join("、",names.subList(0,Math.min(4,names.size())))+(names.size()>4?"…":"");
      a.confirm(tr("账户仍有关联计划","Account has active plans"),tr("请先暂停以下计划，或更换它们的记账账户，再归档：","Pause these plans or change their account before archiving: ")+values,tr("管理计划","Manage plans"),this::open);
    });
  }
}

