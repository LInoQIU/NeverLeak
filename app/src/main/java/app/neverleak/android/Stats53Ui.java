package app.neverleak.android;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.function.Consumer;
import org.json.*;
import static app.neverleak.android.Core.*;

/** Historical posted flows only. The same read-only Rust query backs each chart and its drill-down. */
final class Stats53Ui {
  private final MainActivity a; boolean annual;
  // A request, not a report cache. readyYear exists only inside one synchronous
  // UI-thread render(). Never persist it or keep it across a lifecycle change.
  private JSONObject readyYear;
  private TextView yearChoice, busyYear;
  private volatile int yearTicket;
  void cancelYear(){
    ++yearTicket;
    if(busyYear!=null){busyYear.setText(tr("年度","Year"));busyYear.setAlpha(1f);busyYear=null;}
  }
  Stats53Ui(MainActivity host){ a=host; }
  static String tr(String zh,String en){return Lang.either(zh,en);}
  static JSONArray arr(JSONObject o,String k){JSONArray x=o.optJSONArray(k);return x==null?new JSONArray():x;}
  static JSONObject totals(JSONObject o){JSONObject x=o.optJSONObject("totals");return x==null?new JSONObject():x;}
  JSONObject request(boolean drill,boolean year,String metric,String category,String bucket,int offset){
    return obj("op",drill?"stats53Rows":"stats53","mode",year?"year":"month","month",a.month.toString(),"today",a.day.toString(),
      "metric",metric,"category",category,"bucket",bucket,"offset",offset,"limit",30,"displayLang",Lang.en?"en":"zh");
  }
  void fetch(JSONObject q,Consumer<JSONObject> draw,Consumer<String> fail){
    final int seq=a.renderId; final Dialog sheet=a.sheet, picker=a.picker;
    WORK.execute(()->{try{
      JSONObject r=ask(q,EMPTY); a.runOnUiThread(()->a.onceVisible(()->{
        if(a.page==2 && a.renderId==seq && a.sheet==sheet && a.picker==picker && !a.hidden&&!a.locked&&!r.optBoolean("hidden"))draw.accept(r);}));
    }catch(Exception|LinkageError ex){String msg=a.error(ex);a.runOnUiThread(()->a.onceVisible(()->{
      if(a.page==2&&a.renderId==seq&&a.sheet==sheet&&a.picker==picker&&!a.locked)fail.accept(msg);}));}});
  }
  TextView switchButton(String label,boolean selected,Runnable click){
    TextView v=a.chip(label,selected,click);v.setTag(selected?"stats53-selected":"stats53-choice");v.setSelected(selected);
    v.setMinHeight(a.dp(a.HIT));v.setMaxLines(2);return v;
  }
  void section(LinearLayout b,String text){a.space(b,a.S16);a.full(b,a.txt(text,17,a.TEXT,true));a.space(b,a.S8);}
  void action(LinearLayout b,String text,Runnable click){
    TextView v=a.button(text,false,click);a.full(b,v);a.space(b,a.S8);
  }
  String categoryName(String kind,String key){
    return key.equals("~fxfee")?tr("转账手续费","Transfer fees"):a.library.name(kind,key);
  }
  String metricName(String m){return m.equals("in")?tr("收入","Income"):m.equals("out")?tr("支出","Expenses"):tr("收支","Income and expenses");}
  String show(long n){return a.hidden?"••••":"CNY "+a.cash(n);}
  String amount(JSONObject t,String metric){
    String f=metric.equals("in")?"income":"expense";long k=t.optLong(f+"Known");
    int u=t.optInt(f+"Missing"), count=t.optInt(f+"Rows");
    if(u>0&&count==u)return tr("未折算","Unpriced");
    return show(k)+(u==0?"":tr("（已折算部分）"," (priced only)"));
  }
  String net(JSONObject t){
    int u=t.optInt("incomeMissing")+t.optInt("expenseMissing");
    if(u>0&&t.optInt("rows")==u)return tr("未折算","Unpriced");
    return show(t.optLong("netKnown"))+(u==0?"":tr("（已折算部分）"," (priced only)"));
  }
  String range(JSONObject r){return r.optString("from")+" – "+r.optString("through");}
  String nrows(int n){return Lang.en?n+(n==1?" entry":" entries"):n+" 笔";}
  void message(LinearLayout b,String text){a.hint(b,text);}
  // Monthly retains the existing balance curve, category ring and six-month chart.
  boolean render(){
    cancelYear();
    LinearLayout tab=a.row(); a.grow(tab,switchButton(tr("月度","Month"),!annual,()->toggle(false)),a.HIT);a.space(tab,a.S8);
    yearChoice=switchButton(tr("年度","Year"),annual,()->toggle(true));a.grow(tab,yearChoice,a.HIT);a.full(a.content,tab);a.space(a.content,a.S8);
    if(!annual){
      if(!a.hidden)action(a.content,tr("本月收支明细","Monthly activity"),this::monthActivity);
      return false;
    }
    if(a.hidden){
      message(a.content,tr("金额已隐藏。显示金额后可查看年度统计和明细。","Amounts are hidden. Show them to see the annual report and entries."));
      action(a.content,tr("显示金额","Show amounts"),()->a.save(obj("op","hide"),"",null));return true;
    }
    final LinearLayout left=a.col(),right=a.dual()?a.col():left;a.full(a.content,left);
    if(right!=left){a.nextPane();a.full(a.content,right);a.primary();}
    if(readyYear!=null){report(left,right,readyYear,true);return true;}
    TextView loading=a.txt(tr("正在读取本地年度统计…","Reading annual report…"),14,a.SUB,false);a.full(left,loading);
    fetch(request(false,true,"all","","",0),r->{left.removeAllViews();report(left,right,r,true);},
       why->{left.removeAllViews();message(left,why);action(left,tr("重试","Retry"),()->a.render(false));});
    return true;
  }
  // Keep the visibly selected monthly report intact while the year query runs.
  // A rapid return to Month, tab navigation, date/FX/ledger refresh or onPause
  // invalidates the request. No stale read may replace the current screen.
  void toggle(boolean next){
    if(!next){cancelYear();if(annual){annual=false;a.render(false);}return;}
    if(annual||yearChoice==null||busyYear!=null||a.page!=2||a.data==null||!a.foreground||a.locked||a.saving)return;
    if(a.hidden){annual=true;a.render(false);return;}
    final int token=++yearTicket, generation=a.viewGeneration(), seq=a.renderId;
    final JSONObject snapshot=a.data, query=request(false,true,"all","","",0);
    final YearMonth month=a.month;final LocalDate day=a.day;final boolean english=Lang.en;
    final TextView choice=yearChoice;busyYear=choice;
    choice.postDelayed(()->{if(busyYear==choice&&yearTicket==token&&choice.isShown()){
      choice.setText(tr("读取中…","Loading…"));choice.setAlpha(.75f);
    }},150);
    WORK.execute(()->{
      if(token!=yearTicket)return;
      if(generation!=a.viewGeneration()){
        a.runOnUiThread(()->{if(token==yearTicket)cancelYear();});return;
      }
      JSONObject result=null;String error=null;
      try{result=ask(query,EMPTY);}catch(Exception|LinkageError ex){error=a.error(ex);}
      final JSONObject year=result;final String why=error;
      a.runOnUiThread(()->{
        if(token!=yearTicket)return;
        cancelYear();
        if(!a.alive()||!a.foreground||a.locked||a.hidden||a.saving||a.sheet!=null||a.picker!=null||
           a.page!=2||annual||a.renderId!=seq||a.viewGeneration()!=generation||a.data!=snapshot||
           !day.equals(a.day)||!month.equals(a.month)||english!=Lang.en)return;
        if(why!=null){a.note(why);return;}
        if(year==null||year.optBoolean("hidden"))return;
        annual=true;readyYear=year;
        try{a.render(false);}finally{readyYear=null;}
      });
    });
  }
  void yearPicker(){
    LinearLayout b=a.col();NumberPicker pick=new NumberPicker(a);pick.setMinValue(1900);pick.setMaxValue(2199);
    pick.setWrapSelectorWheel(false);pick.setValue(a.month.getYear());pick.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
    pick.setContentDescription(tr("年份","Year"));a.full(b,pick);
    a.panel(tr("选择统计年份","Choose report year"),b,tr("确定","Done"),()->{a.dismiss();a.chooseMonth(a.month.withYear(pick.getValue()),false);});
  }
  void monthActivity(){
    if(a.hidden)return;
    LinearLayout b=a.col();a.full(b,a.txt(tr("正在读取本地流水…","Reading posted entries…"),14,a.SUB,false));a.panel(tr("本月收支明细","Monthly activity"),b,null,null);
    fetch(request(false,false,"all","","",0),r->{b.removeAllViews();report(b,b,r,false);},why->{b.removeAllViews();message(b,why);action(b,tr("重试","Retry"),this::monthActivity);});
  }
  void report(LinearLayout left,LinearLayout right,JSONObject r,boolean year){
    if(a.hidden)return;
    JSONObject t=totals(r);LinearLayout summary=a.card();
    // Cards beginning and ending in bare text need their own vertical inset; list cards
    // get it from their padded rows. Keep all report metrics on the same minimum rhythm.
    a.pad(summary,a.S16,a.S12);summary.setTag("report-summary");a.full(left,summary);
    a.full(summary,a.txt(range(r),15,a.TEXT,true));
    a.hint(summary,tr("已入账 · 按记账时的汇率折算为人民币。预测不计入收支。","Posted entries at their recorded CNY rates. Forecasts are not included."));
    if(t.optInt("rows")==0)a.hint(summary,tr("此期间暂无已记收支。账户期初余额和转账本金不计入。","No posted income or expenses. Opening balances and transfer principal are excluded."));
    statLine(summary,"in",amount(t,"in"),()->drill(year,"in","","",0,()->backReport(year)));
    statLine(summary,"out",amount(t,"out"),()->drill(year,"out","","",0,()->backReport(year)));
    LinearLayout netLine=a.moneyRow(a.txt(tr("结余","Net"),15,a.TEXT,true),net(t),16,a.TEXT);netLine.setMinimumHeight(a.dp(a.HIT));a.full(summary,netLine);
    int missing=t.optInt("incomeMissing")+t.optInt("expenseMissing");
    if(missing>0)message(summary,tr("缺少记账时汇率：","Without recorded FX: ")+nrows(missing)+tr("。已折算部分未包含这些流水。","; excluded from priced subtotals."));
    int days=r.optInt("elapsedDays");String av=r.isNull("dailyKnownAverage")?"—":show(r.optLong("dailyKnownAverage"));
    message(summary,tr("日均支出：","Daily spending: ")+av+" · "+days+tr(" 个已过自然日"," elapsed calendar days")+
      (r.optInt("dailyMissing")>0?tr("（仅已折算流水）"," (priced entries only)"):""));
    if(days==0)message(summary,tr("此期间尚未开始。","This period has not started."));
    if(left!=right)a.space(right,a.S4);
    section(right,tr("查看已记流水","Explore posted entries"));
    LinearLayout sel=a.row();final LinearLayout chart=a.col();String[] chosen={a.metric.equals("in")?"in":"out"};
    Runnable[] draw=new Runnable[1]; draw[0]=()->{sel.removeAllViews();chart.removeAllViews();
      for(String m:new String[]{"out","in"}){if(sel.getChildCount()>0)a.space(sel,a.S8);
        TextView v=switchButton(metricName(m),m.equals(chosen[0]),()->{chosen[0]=m;draw[0].run();});a.grow(sel,v,a.HIT);}
      buildCharts(chart,r,year,chosen[0]);};
    a.full(right,sel);a.full(right,chart);draw[0].run();
  }
  void statLine(LinearLayout b,String m,String amt,Runnable tap){
    LinearLayout line=a.moneyRow(a.txt(metricName(m),15,a.TEXT,true),amt,16,m.equals("in")?a.MINT:a.TEXT);
    line.setMinimumHeight(a.dp(a.HIT));line.setContentDescription(metricName(m)+" · "+amt);a.full(b,a.act(line,tap));
  }
  void backReport(boolean year){a.dismiss();if(year)a.render(false);else monthActivity();}
  void buildCharts(LinearLayout b,JSONObject r,boolean year,String m){
    String field=m.equals("in")?"income":"expense"; JSONArray bins=arr(r,"buckets"),cats=arr(r,"categories");
    section(b,year?tr("每月收支","Monthly breakdown"):tr("每日收支","Daily breakdown"));
    TextView legend=a.hintText(tr("点选日期或分类查看对应流水。转账只计实际手续费。","Select a period or category to see its entries. Transfers contribute fees only."));
    legend.setTag("report-legend");a.full(b,legend);a.space(b,a.S8);
    long peak=0;for(int i=0;i<bins.length();i++){JSONObject t=totals(bins.optJSONObject(i));peak=Math.max(peak,t.optLong(field+"Known"));}
    LinearLayout bars=a.card();a.full(b,bars);int n=0;
    for(int i=0;i<bins.length();i++){JSONObject bin=bins.optJSONObject(i),t=totals(bin);String key=bin.optString("key");
      if(!year&&t.optInt(field+"Rows")==0)continue;
      if(n++>0)a.divider(bars);
      String when=year?Lang.month(YearMonth.parse(key)):Lang.displayDate(LocalDate.parse(key));
      plot(bars,when,t,m,peak,()->drill(year,m,"",key,0,()->backReport(year)));
    }
    if(n==0)emptyMessage(bars,tr("没有对应流水。","No matching entries."));
    section(b,tr("分类构成","By category")); LinearLayout stack=a.col();a.full(b,stack);categories(stack,cats,m,year,0);
  }
  void emptyMessage(LinearLayout card,String msg) {
    // Do not insert hint()'s leading spacer above the sole caption in a card.
    a.pad(card,a.S16,a.S12);card.setMinimumHeight(a.dp(a.HIT));
    card.setGravity(android.view.Gravity.CENTER_VERTICAL);card.setTag("report-empty");
    a.full(card,a.hintText(msg));
  }

  void plot(LinearLayout parent,String title,JSONObject t,String m,long peak,Runnable onClick){
    String field=m.equals("in")?"income":"expense";int count=t.optInt(field+"Rows");long known=t.optLong(field+"Known");
    LinearLayout line=a.col();a.pad(line,0,a.S8);line.setMinimumHeight(a.dp(a.HIT));
    line.setGravity(android.view.Gravity.CENTER_VERTICAL);line.setTag("report-plot-row");
    a.full(line,a.moneyRow(a.txt(title,14,a.TEXT,true),amount(t,m),15,m.equals("in")?a.MINT:a.TEXT));
    if(count>0){
      if(known>0&&peak>0){
        ProgressBar p=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);p.setMax(1000);
        p.setProgress((int)Math.max(1,Math.round(1000d*known/peak)));p.setProgressTintList(ColorStateList.valueOf(m.equals("in")?a.MINT:a.SKY));p.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);a.full(line,p);
      }
      a.full(line,a.txt(nrows(count)+"  ›",12,a.SUB,false));line.setContentDescription(title+" · "+amount(t,m)+" · "+nrows(count));a.act(line,onClick);
    }
    a.full(parent,line);
  }
  void categories(LinearLayout dest,JSONArray cats,String m,boolean year,int offset){
    dest.removeAllViews();LinearLayout b=a.card();a.full(dest,b);long peak=0;int total=0;String field=m.equals("in")?"income":"expense";
    for(int i=0;i<cats.length();i++){JSONObject c=cats.optJSONObject(i);if(m.equals(c.optString("kind"))){peak=Math.max(peak,totals(c).optLong(field+"Known"));total++;}}
    if(total==0){emptyMessage(b,tr("暂无该类收支。","No entries for this type."));return;}
    int pos=0;for(int i=0;i<cats.length();i++){JSONObject c=cats.optJSONObject(i);if(!m.equals(c.optString("kind")))continue;
      if(pos++<offset)continue;if(pos>offset+24)break;if(pos>offset+1)a.divider(b);String key=c.optString("key");
      plot(b,categoryName(m,key),totals(c),m,peak,()->drill(year,m,key,"",0,()->backReport(year)));}
    if(offset>0)action(dest,tr("上一页分类","Previous categories"),()->categories(dest,cats,m,year,offset-24));
    if(offset+24<total)action(dest,tr("下一页分类","More categories"),()->categories(dest,cats,m,year,offset+24));
  }
  void drill(boolean year,String m,String category,String bucket,int offset,Runnable back){
    if(a.hidden)return;
    LinearLayout b=a.col();a.full(b,a.txt(tr("读取明细…","Loading entries…"),14,a.SUB,false));
    final String title=category.isEmpty()?(bucket.isEmpty()?metricName(m):bucket+" · "+metricName(m)):categoryName(m,category);
    a.panel(title,b,null,null);
    fetch(request(true,year,m,category,bucket,offset),r->{b.removeAllViews();JSONObject t=totals(r);
      message(b,(bucket.isEmpty()?range(r):bucket)+" · "+nrows(t.optInt("rows"))+" · "+amount(t,m));
      JSONArray rows=arr(r,"rows");for(int i=0;i<rows.length();i++){
        JSONObject v=rows.optJSONObject(i);String k=v.optString("metric"),key=v.optString("groupKey");
        String note=v.optString("note"),name=v.optBoolean("feeOnly")?categoryName(k,key):note.isEmpty()?a.library.title(k,v.optString("cat")):note;
        String src=v.optString("sourceCcy"),nativeValue=src+" "+v.optString("sourceAmount");
        String info=v.optString("day")+" · "+a.name(v.optString("a"))+" · "+nativeValue+(src.equals("CNY")?"":v.isNull("historicalCny")?
          tr(" · 缺记账汇率"," · Missing recorded rate"):" · "+show(v.optLong("historicalCny")));
        if(i>0)a.divider(b);a.full(b,a.line(v.optBoolean("feeOnly")?"transfer":a.library.glyph(k,v.optString("cat")),k.equals("in")?a.MINT:a.SKY,name,info,()->{a.dismiss();ReceiptUi.openEntry(a,v);}));
      }
      if(rows.length()==0)message(b,tr("没有对应流水。","No matching entries."));
      if(offset>=30)action(b,tr("上一页","Previous"),()->drill(year,m,category,bucket,offset-30,back));
      if(offset+rows.length()<t.optInt("rows"))action(b,tr("下一页","Next"),()->drill(year,m,category,bucket,offset+30,back));
      action(b,tr("返回统计","Back to report"),back);
    },why->{b.removeAllViews();message(b,why);action(b,tr("重试","Retry"),()->drill(year,m,category,bucket,offset,back));});
  }
}

