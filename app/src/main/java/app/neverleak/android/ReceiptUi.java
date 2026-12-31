package app.neverleak.android;

import static app.neverleak.android.Ui.*;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;

/** A local ledger reading view, not a payment receipt. All numeric projections are supplied by Rust. */
final class ReceiptUi {
  private ReceiptUi() {}
  private static String tr(String zh,String en){return Lang.either(zh,en);}
  private static String raw(JSONObject o,String k){return o==null||o.isNull(k)?"":o.optString(k,"");}
  private static String money(MainActivity a,String currency,long minor){return FxUi.label(a,currency,minor,true);}
  private static String price(MainActivity a,String c,String value){
    return a.hidden?"••••":value.isEmpty()?"—":c+" "+value;
  }
  private static String rate(MainActivity a,long fixed,String src,String dst) {
    if(a.hidden)return "••••";
    return fixed<=0?tr("未填写","Not recorded"):"1 "+src+" = "+FxCurrency.decimalRate(fixed)+" "+dst;
  }
  private static View perforation(MainActivity a){
    View v=new View(a){
      final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
      @Override protected void onDraw(Canvas canvas){
        pen.setColor(EDGE);pen.setStrokeWidth(Math.max(1,a.dp(1)));
        for(int x=0;x<getWidth();x+=a.dp(10))canvas.drawLine(x,getHeight()/2f,Math.min(x+a.dp(5),getWidth()),getHeight()/2f,pen);
      }
    };
    v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;
  }
  /** Key/value pairs can wrap at either end without truncating currency, note or ID. */
  private static void field(MainActivity a,LinearLayout card,String label,String value,boolean emphasis) {
    if(value==null||value.isEmpty())return;
    LinearLayout line=a.col();a.pad(line,0,S8);
    TextView k=a.txt(label,13,SUB,false),v=a.txt(value,emphasis?17:15,TEXT,emphasis);
    if(emphasis)v.setFontFeatureSettings("tnum");
    a.full(line,k);a.space(line,S4);a.full(line,v);a.full(card,line);
  }
  private static void section(MainActivity a,LinearLayout card,String caption){
    a.space(card,S8);a.add(card,perforation(a),W,1);a.space(card,S12);
    a.full(card,a.txt(caption,13,SKY,true));
  }
  private static LinearLayout paper(MainActivity a,LinearLayout body,String eyebrow,String title,String glyph,int tint,
                                    String amount,int amountColor){
    LinearLayout card=a.card();a.pad(card,S16,S16);
    LinearLayout row=a.row();a.add(row,a.tile(glyph,tint,40),40,40);a.space(row,S12);
    LinearLayout labels=a.col();a.full(labels,a.txt(eyebrow,12,SUB,false));
    a.space(labels,S4);a.full(labels,a.txt(title,18,TEXT,true));a.grow(row,labels,H);a.full(card,row);
    if(!amount.isEmpty()){
      a.space(card,S16);TextView n=a.txt(amount,24,amountColor,true);
      n.setFontFeatureSettings("tnum");n.setGravity(Gravity.START);a.full(card,n);
    }
    a.full(body,card);return card;
  }
  static void entry(MainActivity a,LinearLayout body,JSONObject r) {
    String type=raw(r,"kind"),cat=raw(r,"cat");boolean move="move".equals(type),inc="in".equals(type);
    JSONObject f=r.optJSONObject("fx");
    String src=f==null?"CNY":raw(f,"src"),dst=f==null?"CNY":raw(f,"dst");
    long value=r.optLong("value");
    String title=move?Lang.t("转账"):inc?Lang.t("收入"):Lang.t("支出");
    String headline=(move||a.hidden?"":inc?"+":"−")+money(a,src,value);
    LinearLayout card=paper(a,body,tr("本地账本 · 已入账","Local ledger · Posted"),title,
        a.library.glyph(type,cat),a.colorFor(type,cat),headline,inc?MINT:move?PURPLE:TEXT);
    section(a,card,tr("记账明细","Entry breakdown"));
    if(move) {
      field(a,card,Lang.t("转出账户"),a.name(raw(r,"a")),false);
      field(a,card,Lang.t("转入账户"),a.name(raw(r,"b")),false);
      field(a,card,tr("实际到账","Received"),money(a,dst,f==null?value:f.optLong("received")),true);
      if(f!=null&&f.optLong("fee")>0){
        field(a,card,tr("转账手续费（支出）","Transfer fee (expense)"),money(a,src,f.optLong("fee")),false);
        field(a,card,tr("手续费折合人民币","Fee in CNY"),r.isNull("feeCny")?(a.hidden?"••••":tr("缺少记账时汇率","Missing recorded rate")):money(a,"CNY",r.optLong("feeCny")),false);
      }
      if(f!=null&&!src.equals(dst))field(a,card,tr("成交汇率","Deal rate"),rate(a,f.optLong("deal"),src,dst),false);
    }else{
      field(a,card,Lang.t("账户"),a.name(raw(r,"a")),false);
      field(a,card,Lang.t("分类"),a.library.title(type,cat),false);
    }
    if(f!=null){
      field(a,card,tr("记账时汇率","Recorded rate"),rate(a,f.optLong("cny"),src,"CNY"),false);
      if(!move)field(a,card,tr("历史折合人民币","Historical CNY equivalent"),
        r.isNull("postedCny")?(a.hidden?"••••":tr("缺少记账时汇率，不计入人民币统计","Missing recorded rate; excluded from CNY totals")):money(a,"CNY",r.optLong("postedCny")),false);
    }
    field(a,card,Lang.t("日期"),PlanUi.dateLabel(raw(r,"day")),false);
    String note=raw(r,"note");if(!note.isEmpty())field(a,card,Lang.t("备注"),a.hidden?"••••":note,false);
    JSONObject origin=r.optJSONObject("plan");
    if(origin!=null){
      section(a,card,tr("计划来源","Scheduled origin"));
      field(a,card,tr("来源","Source"),origin.optBoolean("settled")?tr("提前结清","Early settlement"):
          tr("计划期次 ","Occurrence ")+(origin.optLong("index")+1),false);
      field(a,card,tr("约定日期","Scheduled date"),PlanUi.dateLabel(raw(origin,"day")),false);
      if(origin.optLong("fee")>0||origin.optLong("interest")>0){
        field(a,card,tr("不含费用和利息的金额","Amount before fees and interest"),money(a,src,origin.optLong("principal")),false);
        field(a,card,tr("费用","Fees"),money(a,src,origin.optLong("fee")),false);
        field(a,card,tr("利息","Interest"),money(a,src,origin.optLong("interest")),false);
      }
    }
    section(a,card,tr("记录信息","Record info"));
    field(a,card,tr("流水编号","Entry ID"),raw(r,"id"),false);
    if(r.optBoolean("feeOnly"))a.hint(card,tr("此转账因手续费匹配了当前筛选。","The transfer fee matched the current filter."));
    a.hint(card,tr("这是本地账本记录，不是银行或商户的付款凭证。","A local ledger record, not proof of payment from a bank or merchant."));
  }
  static void openEntry(MainActivity a,JSONObject r){
    if(a.saving||a.locked||r==null)return;
    LinearLayout body=a.col();entry(a,body,r);
    a.space(body,S12);a.full(body,a.button(Lang.t("复制到今天"),false,()->a.transaction(r,"",true)));
    if(r.optBoolean("related"))a.hint(body,Lang.t("此流水通过分类别名匹配。"));
    a.panel(tr("流水详情","Entry details"),body,Lang.t("编辑"),()->a.transaction(r,"",false));
  }
  static void plan(MainActivity a,LinearLayout body,JSONObject p){
    boolean inst="installment".equals(raw(p,"kind"));
    String c=raw(p,"currency"),due=raw(p,"nextDue");
    int index=p.optInt("nextIndex",-1);
    LinearLayout card=paper(a,body,PlanUi.kind(inst)+" · "+PlanUi.shownStatus(p),a.hidden?"••••":raw(p,"name"),
        p.optString("icon",inst?"list":"clock"),SKY,"",TEXT);
    field(a,card,Lang.t("账户"),a.name(raw(p,"a")),false);
    field(a,card,Lang.t("分类"),a.library.title("out",raw(p,"cat")),false);
    field(a,card,tr("周期","Frequency"),PlanUi.cycle(p.optInt("every",1),raw(p,"unit")),false);
    field(a,card,tr("记账方式","Posting mode"),p.optBoolean("auto")?tr("自动入账","Automatic posting"):tr("逐期确认","Manual confirmation"),false);
    section(a,card,tr("计划金额 · 非实际流水","Scheduled amounts · Not posted entries"));
    if(inst){
      field(a,card,tr("本金总额","Total principal"),price(a,c,raw(p,"total")),true);
      field(a,card,tr("总费用","Total fees"),price(a,c,raw(p,"fee")),false);
      field(a,card,tr("总利息","Total interest"),price(a,c,raw(p,"interest")),false);
      field(a,card,tr("剩余本金","Remaining principal"),price(a,c,raw(p,"remaining")),true);
    }else{
      field(a,card,tr("每期金额","Price per occurrence"),price(a,c,raw(p,"amount")),true);
      field(a,card,tr("未来 365 天预计","Estimated next 365 days"),price(a,c,raw(p,"annual")),false);
    }
    if(index>=0&&!due.isEmpty()){
      field(a,card,tr("下一期","Next occurrence"),PlanUi.dateLabel(due)+" · "+price(a,c,raw(p,"nextAmount")),false);
      field(a,card,tr("期次","Occurrence"),(index+1)+(inst?" / "+p.optInt("count"):""),false);
    }
    section(a,card,tr("已记入账本","Recorded in ledger"));
    if(inst)field(a,card,tr("已付本金","Principal posted"),price(a,c,raw(p,"paid")),true);
    field(a,card,tr("本年已记支出（当前币种）","Posted this year (current currency)"),price(a,c,raw(p,"actualYear")),true);
    field(a,card,tr("计划编号","Plan ID"),raw(p,"id"),false);
    a.hint(card,tr("计划只在本机生成流水，不会扣款。","Plans create local ledger entries; they do not make payments."));
  }
}
