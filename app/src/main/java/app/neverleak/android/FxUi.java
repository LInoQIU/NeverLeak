package app.neverleak.android;
import static android.view.Gravity.*;
import android.content.Intent;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;

/** Display and offline FX controls. Public quotes refresh only for applicable views. */
final class FxUi {
  static String tr(String zh,String en){return Lang.either(zh,en);}
  static String ccy(JSONObject a){return a==null?"CNY":a.optString("currency","CNY");}
  static String label(Ui a,String c,long minor,boolean code){return (code?(c.equals("CNY")?Lang.cny():c+" "):"")+(a.hidden?"••••":FxCurrency.format(minor,c,true));}
  static String balance(Ui a,JSONObject acc){String c=ccy(acc);return label(a,c,acc.optLong("balance"),!c.equals("CNY"));}
  static String estimate(Forms a,JSONObject acc){String b=FxRates.base(a);return acc.isNull("valuation")?tr("暂无法估算：缺少汇率或金额超出范围","Estimate unavailable: a rate is missing or the amount is out of range"): "≈ "+label(a,b,acc.optLong("valuation"),true);}
  static String total(Forms a){
    JSONObject v=a.data.optJSONObject("valuation");if(v==null)return Lang.cny()+a.cash(a.data.optLong("total"));String b=v.optString("base","CNY");
    if(a.hidden)return b+" ••••";
    JSONArray m=v.optJSONArray("missing");
    if(v.isNull("known") || m!=null && m.length()>0 && m.length()==a.accounts.length())return b+" —";
    return (m!=null&&m.length()>0?"≈ ":"")+label(a,b,v.optLong("known"),true);
  }
  static boolean foreign(Forms a){return a.data!=null && a.data.optBoolean("fxActive");}
  static String time(long t){return t<=0?"—":new SimpleDateFormat("yyyy-MM-dd HH:mm z",Lang.locale()).format(new Date(t));}
  static String status(Forms a,String c){
    if(c.equals("CNY"))return tr("人民币基准汇率","CNY base rate");
    if(!FxRates.manual(a,c).isEmpty())return tr( "手动设置 · ","Set manually · ")+time(FxRates.p(a).getLong("fxManualAt."+c,0));
    if(FxRates.effective(a,c).isEmpty())return tr("无汇率","No rate");
    return (FxRates.stale(a)?tr("汇率已过期 · ","Rate out of date · "):tr("参考汇率 · ","Reference rate · "))+time(FxRates.date(a));
  }
  static void credit(Forms a,LinearLayout l){
    if(!FxRates.usesFeed(a))return;
    TextView t=a.txt("Rates By Exchange Rate API",11,Ui.SKY,false);t.setGravity(START|CENTER_VERTICAL);t.setMinHeight(a.dp(32));
    a.full(l,a.act(t,()->{try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(FxRates.SOURCE)));}catch(Exception e){a.note(FxRates.SOURCE);}}));
  }
  static void valuationNotes(MainActivity a,LinearLayout l){
    JSONObject v=a.data.optJSONObject("valuation");if(v==null)return;
    if(foreign(a)||!FxRates.base(a).equals("CNY")){
      boolean needPublic=needsPublic(a);
      if(needPublic)refreshQuotes(a,false,null);
    }
    JSONArray missing=v.optJSONArray("missing");boolean has=missing!=null&&missing.length()>0;
    if(has){ArrayList<String> names=new ArrayList<>();for(int i=0;i<Math.min(3,missing.length());i++)names.add(a.hidden?"••••":a.name(missing.optString(i)));
      a.hint(l,(Lang.en?"Accounts not included ("+missing.length()+"): ":"未计入总额的账户（"+missing.length()+" 个）：")+String.join(Lang.en?", ":"、",names)+(missing.length()>3?"…":""));}
    if(has)a.full(l,a.chip(tr("查看未计入的账户","View excluded accounts"),false,()->unvalued(a)));
    if(v.optBoolean("overflow"))a.hint(l,tr("总额超出可显示范围，请查看各账户的原币余额。","The total is too large to display. Check each balance in its own currency."));
    if(foreign(a)||!FxRates.base(a).equals("CNY")){
      a.hint(l,tr("总资产按最新可用汇率估算，历史收支按记账时的汇率统计。","Total assets are estimated using the latest available rates. Income and expenses use the rates recorded with each transaction."));
      if(FxRates.stale(a)&&needsPublic(a))a.hint(l,tr("参考汇率已过期，暂用上次保存的汇率。","The reference rates are out of date. The last saved rates are still in use."));
      credit(a,l);
    }
  }
  static boolean needsPublic(MainActivity a){
    String base=FxRates.base(a);for(int i=0;i<a.accounts.length();i++){
      JSONObject acct=a.accounts.optJSONObject(i);String src=ccy(acct);if(acct.optLong("balance")!=0&&!src.equals(base)
        && (FxRates.manual(a,src).isEmpty()||FxRates.manual(a,base).isEmpty()))return true;}return false;
  }
  static String totalTitle(Forms a){JSONObject v=a.data.optJSONObject("valuation");JSONArray m=v==null?null:v.optJSONArray("missing");
    return m!=null&&m.length()>0?tr("部分资产估值","Partial asset estimate"):foreign(a)||!FxRates.base(a).equals("CNY")?tr("当前资产估值","Current valuation"):Lang.t("当前总余额");}
  static void unvalued(MainActivity a){
    LinearLayout l=a.col();JSONArray ids=a.data.optJSONObject("valuation").optJSONArray("missing");String base=FxRates.base(a);
    if(ids!=null)for(int i=0;i<ids.length();i++){JSONObject acct=a.byId.get(ids.optString(i));if(acct==null)continue;String c=ccy(acct);
      String reason=FxRates.effective(a,c).isEmpty()?c:FxRates.effective(a,base).isEmpty()?base:"";
      a.full(l,a.line(a.accountGlyph(acct),a.accountColor(acct),a.hidden?"••••":a.name(acct.optString("id")),
        label(a,c,acct.optLong("balance"),true)+" · "+(reason.isEmpty()?tr("金额超出换算范围","Amount exceeds conversion limit"):tr("缺少汇率 ","No rate: ")+reason),()->menu(a)));}
    a.panel(tr("暂未计入的账户","Accounts not included"),l,null,null);
  }
  static String excludedEntries(int n){
    return Lang.en?(n==1?"1 transaction is":n+" transactions are")+" excluded from the total because no rate was recorded."
        :"有 "+n+" 笔流水未填记账时的汇率，暂未计入合计。";
  }
  static void historyNote(Forms a,LinearLayout l,int missing){
    if(foreign(a)||missing>0||!FxRates.base(a).equals("CNY"))a.hint(l,tr("历史收支以人民币（CNY）统计。","Income and expenses are reported in CNY.")+(missing>0?(Lang.en?" ":"")+excludedEntries(missing):""));
  }
  static String rowSuffix(Forms a,JSONObject r){
    JSONObject f=r.optJSONObject("fx");if(f==null||a.hidden)return "";
    if(r.optString("kind").equals("move"))return f.optLong("fee")>0?" · "+tr("手续费 ","Fee ")+label(a,f.optString("src"),f.optLong("fee"),true):"";
    return r.isNull("postedCny")?"":" · "+tr("入账 ","Posted ")+label(a,"CNY",r.optLong("postedCny"),true);
  }
  static int rowColor(JSONObject r){
    if(r.optBoolean("feeOnly"))return Ui.TEXT;
    String kind=r.optString("kind");
    if("in".equals(kind))return Ui.MINT;
    if(!"move".equals(kind))return Ui.TEXT;
    return r.optJSONObject("fx")!=null || r.optLong("net")==0 ? Ui.PURPLE
        : r.optLong("net")>0 ? Ui.MINT : Ui.TEXT;
  }
  static String rowAmount(Forms a,JSONObject r){
    JSONObject f=r.optJSONObject("fx");long net=r.optLong("net");
    if(f==null)return net==0?(a.hidden?"••••":"⇄ "+Ui.money(r.optLong("value"))):a.signed(net);
    if(a.hidden)return "••••";String src=f.optString("src"),dst=f.optString("dst");
    if(r.optBoolean("feeOnly"))return "−"+label(a,src,f.optLong("fee"),true);
    if(r.optString("kind").equals("move"))return label(a,src,r.optLong("value"),true)+" → "+label(a,dst,f.optLong("received"),true);
    return (r.optString("kind").equals("in")?"+":"−")+label(a,src,r.optLong("value"),true);
  }
  static void choose(Forms a,String title,String selected,Consumer<String> done){
    LinearLayout body=a.col();
    // ISO codes are identifiers, not amounts. Keep all three letters and let names wrap.
    a.columns(body,3,FxCurrency.CODES.length,i->{
      String code=FxCurrency.CODES[i], name=FxCurrency.name(code); boolean on=code.equals(selected);
      LinearLayout cell=a.col();cell.setGravity(CENTER);cell.setSelected(on);
      cell.setBackground(a.box(on?Ui.SELECTED:Ui.FIELD,Ui.FIELD_RADIUS,on?Ui.SKY:Ui.EDGE));
      a.pad(cell,Ui.S8,Ui.S8);cell.setMinimumHeight(a.dp(Ui.HIT));
      TextView iso=a.txt(code,15,on?Ui.SKY:Ui.TEXT,true);iso.setGravity(CENTER);a.full(cell,iso);
      a.space(cell,Ui.S4);
      TextView caption=a.txt(name,12,Ui.SUB,false);caption.setGravity(CENTER);a.full(cell,caption);
      cell.setContentDescription(code+", "+name);
      return a.act(cell,()->{a.closePicker();done.accept(code);});
    },Ui.W,Ui.S8,Ui.S8); // MATCH_PARENT height equalises peers in each wrap-content row.
    a.showPanel(title,body,null,null,null,true);
  }
  static void refreshQuotes(MainActivity a,boolean manual,android.app.Dialog owner){
    if(!FxRates.enabled(a)){if(manual)a.note(tr("汇率联网已关闭。","Online rates are off."));return;}
    if(!FxRates.due(a,manual)){if(manual)a.note(tr("刚刚已尝试更新，请稍后再试。","An update was attempted recently. Please try again later."));return;}
    if(!FxRates.BUSY.compareAndSet(false,true)){if(manual)a.note(tr("正在刷新…","Refresh in progress…"));return;}
    final long gen=FxRates.p(a).getLong("fxGeneration",0);if(manual)a.note(tr("正在更新参考汇率…","Updating reference rates…"));
    new Thread(()->{
      boolean ok=false;try{FxRates.fetch(a.getApplicationContext(),gen,manual);ok=true;}catch(Exception e){
        if(FxRates.enabled(a)&&FxRates.p(a).getLong("fxGeneration",0)==gen)FxRates.p(a).edit().putLong("fxFailed",System.currentTimeMillis()).apply();
      }finally{FxRates.BUSY.set(false);}
      final boolean success=ok;a.runOnUiThread(()->{if(a.isDestroyed()||a.isFinishing()||!a.foreground||a.locked)return;
        if(success)a.refresh(false);
        if(success&&owner!=null&&a.sheet==owner)menu(a);
        if(manual)a.note(success?tr("参考汇率已更新","Reference rates updated"):tr("更新失败，已保存的汇率未变。","Couldn’t update rates. Your saved rates haven’t changed."));
      });
    },"PublicFxQuotes").start();
  }
  static void chooseBase(MainActivity a,Runnable after){
    final String current=FxRates.base(a);
    choose(a,tr("资产显示币种","Display currency"),current,c->{
      if(c.equals(current))return;
      a.confirm(tr("切换资产显示币种？","Switch display currency?"),Lang.en?"Total assets will be shown in "+c+" ("+FxCurrency.name(c)+"). This won’t change account balances in their original currencies, past income and expenses, or budgets.":"总资产将以"+FxCurrency.name(c)+"（"+c+"）显示。账户原币余额、历史收支和预算均不受影响。",
        tr("切换","Switch"),()->{FxRates.p(a).edit().putString("fxBase",c).apply();a.refresh(false);if(after!=null)after.run();});
    });
  }
  static View baseControl(MainActivity a,boolean hero){
    String base=FxRates.base(a);
    LinearLayout b=a.row();b.setGravity(CENTER);
    b.setBackground(new android.graphics.drawable.InsetDrawable(a.box(hero?Theme53.heroFill():Ui.FIELD,hero?16:10,hero?Theme53.heroStroke():Ui.EDGE),0,a.dp(8),0,a.dp(8)));
    // The inset drawable supplies optical height only. Apply content padding AFTER setting it.
    a.pad(b,Ui.S12,0);
    int tint=hero?0xffe7edff:Ui.SKY;
    TextView code=a.txt(base,13,tint,true);code.setGravity(CENTER);a.add(b,code,Ui.H,Ui.H);a.space(b,Ui.S8);a.add(b,a.icon("down",14,tint),14,14);
    b.setMinimumWidth(a.dp(Ui.HIT+Ui.S24));b.setFocusable(true);b.setContentDescription(tr( "切换资产显示币种：","Change display currency: ")+base);
    return a.act(b,()->chooseBase(a,null));
  }
  static void menu(MainActivity a){
    LinearLayout l=a.col();String base=FxRates.base(a);
    a.full(l,a.line("wallet",Ui.SKY,tr("资产显示币种","Display currency"),base+" · "+FxCurrency.name(base),()->chooseBase(a,()->menu(a))));a.divider(l);
    a.full(l,a.line("list",Ui.BLUE,tr("查看与设置汇率","View and set rates"),tr("查看来源、更新时间，或为某个币种输入汇率。","See rate sources and update times, or enter a rate for a currency."),()->quotes(a)));
    a.divider(l);a.full(l,a.line("sync",Ui.PURPLE,tr("离线换算","Offline converter"),tr("换算或交换币种，不会产生流水","Convert amounts or swap currencies without adding a transaction"),()->calc(a)));
    a.label(l,tr("在线参考汇率","Online reference rates"));
    boolean online=FxRates.enabled(a);
    a.full(l,a.line("wave",Ui.SKY,tr("汇率联网","Online reference rates"),online?tr("已开启 · 按需更新","On · Update when needed"):tr("已关闭 · 使用已保存的汇率","Off · Use saved rates"),()->{
      FxRates.enable(a,!online);menu(a);
    }));a.divider(l);
    a.full(l,a.line("load",Ui.BLUE,tr("手动刷新","Refresh now"),FxRates.date(a)==0?tr("每日更新 · 尚未保存参考汇率","Updated daily · No reference rates saved yet"):time(FxRates.date(a))+(FxRates.stale(a)?tr(" · 待更新"," · Update due"):""),()->refreshQuotes(a,true,a.sheet)));
    a.hint(l,"ExchangeRate-API · "+tr("每日更新，仅供参考，不代表实际成交价。","Updated daily. Reference rates may differ from the rate you actually paid."));
    if(FxRates.date(a)>0)a.hint(l,tr( "汇率更新时间：","Rates updated: ")+time(FxRates.date(a))+"\n"+tr("预计下次更新：","Next update expected: ")+time(FxRates.p(a).getLong("fxNext",0)));
    if(FxRates.p(a).getLong("fxFailed",0)>0)a.hint(l,tr("上次更新失败，已保存的汇率仍可使用。","The last update failed. Any previously saved rates are still available."));
    a.hint(l,tr("打开本页或估算外币资产时，应用会按需获取人民币参考汇率。服务方可见 IP 地址，但不会收到你的账本、账户、金额、设备标识或所选币种。离线时仍可使用已保存的汇率或手动输入。","This page and foreign-currency estimates can request public CNY rates. The provider sees your IP address, but not your ledger, accounts, amounts, device ID or selected currencies. Offline, use saved rates or enter your own."));
    credit(a,l);a.panel(tr("汇率与换算","Exchange rates"),l,null,null);refreshQuotes(a,false,a.sheet);
  }
  static void quotes(MainActivity a){
    LinearLayout l=a.col();for(String c:FxCurrency.CODES){String v=FxRates.effective(a,c);if(l.getChildCount()>0)a.divider(l);
      a.full(l,a.line("info",Ui.SKY,c+" · "+FxCurrency.name(c), (v.isEmpty()?"—":"1 "+c+" = "+v+" CNY")+"\n"+status(a,c),c.equals("CNY")?null:()->manual(a,c)));}
    credit(a,l);a.panel(tr("查看与设置汇率","View and set rates"),l,null,null);
  }
  static void manual(MainActivity a,String c){
    LinearLayout l=a.col();String title=tr("留空可使用参考汇率（如有）。","Leave blank to use the reference rate, if available.");a.label(l,title);
    EditText e=decimal(a,"",FxRates.manual(a,c));a.full(l,rateRow(a,e,c,"CNY",title));
    String effective=FxRates.effective(a,c);a.hint(l,(effective.isEmpty()?"—":effective)+" · "+status(a,c));credit(a,l);
    a.panel(c+" · "+tr("手动汇率","Manual rate"),l,Lang.t("保存修改"),()->{try{FxRates.manual(a,c,e.getText().toString());a.refresh(false);quotes(a);}catch(Exception ex){a.note(Lang.error(ex.getMessage()));}});
  }
  // Keep the equation readable after typing; examples are hints, never field values.
  static LinearLayout rateRow(Forms a,EditText e,String from,String to,String role){
    if(e.getParent() instanceof ViewGroup)((ViewGroup)e.getParent()).removeView(e);
    LinearLayout row=a.row();row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);row.setBaselineAligned(false);
    TextView lhs=a.one("1 "+from+" =",14,Ui.TEXT,true),rhs=a.one(to,14,Ui.TEXT,true);
    a.add(row,lhs,Ui.H,48);a.space(row,7);a.grow(row,e,48);a.space(row,7);a.add(row,rhs,Ui.H,48);
    e.setSingleLine(true);e.setTextDirection(View.TEXT_DIRECTION_LTR);e.setGravity(START|CENTER_VERTICAL);e.setHint(FxCurrency.rateHint(from,to));
    final String spoken=role+" · 1 "+from+" = … "+to;
    e.setAccessibilityDelegate(new View.AccessibilityDelegate(){
      @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(host,info);info.setHintText(spoken+" · "+e.getHint());
      }
    });
    return row;
  }
  static EditText decimal(Forms a,String hint,String value){EditText e=a.edit(hint,value,28);e.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);return e;}
  static void calc(MainActivity a){
    final String[] from={"USD"},to={FxRates.base(a)};LinearLayout l=a.col(),buttons=a.row(),rate=a.col();EditText value=decimal(a,tr("原币金额","Source amount"),"1"),direct=decimal(a,"","");
    TextView pair=a.txt(tr("换算方向","Conversion direction"),15,Ui.TEXT,true),result=a.txt("",19,Ui.SKY,true),meta=a.txt("",12,Ui.SUB,false);
    a.full(l,pair);a.space(l,5);a.full(l,buttons);a.space(l,8);a.full(l,value);a.space(l,6);a.full(l,a.txt(tr("本次换算汇率（选填）","Rate for this conversion (optional)"),13,Ui.SUB,true));a.full(l,rate);a.space(l,8);a.full(l,result);a.full(l,meta);
    Runnable redraw=new Runnable(){public void run(){buttons.removeAllViews();rate.removeAllViews();a.full(rate,rateRow(a,direct,from[0],to[0],tr("本次换算汇率","Rate for this conversion")));a.grow(buttons,a.chip(from[0],true,()->choose(a,tr("原币","From"),from[0],c->{from[0]=c;direct.setText("");run();})),44);
      a.space(buttons,4);a.add(buttons,a.chip("⇄",false,()->{String d=direct.getText().toString().trim();if(!d.isEmpty())try{direct.setText(FxRates.math("inverse","rate",d).getString("rate"));}catch(Exception e){a.note(Lang.error(e.getMessage()));return;}String t=from[0];from[0]=to[0];to[0]=t;run();}),50,44);
      a.space(buttons,4);a.grow(buttons,a.chip(to[0],true,()->choose(a,tr("目标币种","To"),to[0],c->{to[0]=c;direct.setText("");run();})),44);result.setText("—");meta.setText(status(a,from[0])+" · "+status(a,to[0]));}};
    redraw.run();a.space(l,8);a.full(l,a.button(tr("试算","Calculate"),true,()->{try{
      String q=direct.getText().toString().trim(),fr=q.isEmpty()?FxRates.effective(a,from[0]):q,tt=q.isEmpty()?FxRates.effective(a,to[0]):"1";
      if(from[0].equals(to[0])){fr="1";tt="1";}if(fr.isEmpty()||tt.isEmpty())throw new IllegalArgumentException("缺少换算汇率");
      JSONObject out=FxRates.math("convert","amount",value.getText().toString(),"from",from[0],"to",to[0],"fromRate",fr,"toRate",tt);
      result.setText(to[0]+" "+out.getString("amount"));
    }catch(Exception e){result.setText("—");a.note(Lang.error(e.getMessage()));}}));credit(a,l);
    a.panel(tr("离线换算","Offline converter"),l,null,null);
  }
  private FxUi(){}
}
