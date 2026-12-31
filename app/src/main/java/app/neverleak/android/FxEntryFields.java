package app.neverleak.android;

import android.view.View;
import android.widget.*;
import org.json.*;

/** Private in-memory editor draft. Posting snapshots never silently adopt today's public quote. */
final class FxEntryFields {
  final Forms a; final LinearLayout box;JSONObject rates=Core.obj(),legs=Core.obj();
  String src="",dst="",kind="";EditText posting,received,deal,fee;
  FxEntryFields(Forms screen,JSONObject old,boolean copy){
    a=screen;box=a.col();JSONObject f=old.optJSONObject("fx");
    if(f!=null){
      String source=f.optString("src"),target=f.optString("dst");if(!copy&&f.optLong("cny")>0)Core.put(rates,source,FxCurrency.decimalRate(f.optLong("cny")));
      if(old.optString("kind").equals("move"))Core.put(legs,source+"/"+target,Core.obj("received",source.equals(target)?"":FxCurrency.format(f.optLong("received"),target,false),
        "deal",source.equals(target)?"":FxCurrency.decimalRate(f.optLong("deal")),"fee",f.optLong("fee")==0?"":FxCurrency.format(f.optLong("fee"),source,false)));
    }
  }
  static String val(EditText e){return e==null?"":e.getText().toString().trim();}
  void capture(){
    if(posting!=null)Core.put(rates,src,val(posting));
    if(kind.equals("move")&&fee!=null)Core.put(legs,src+"/"+dst,Core.obj("received",val(received),"deal",val(deal),"fee",val(fee)));
  }
  JSONObject draft(){capture();return Core.obj("rates",rates,"legs",legs);}
  void restore(JSONObject d){if(d==null)return;if(d.optJSONObject("rates")!=null)rates=d.optJSONObject("rates");if(d.optJSONObject("legs")!=null)legs=d.optJSONObject("legs");src="";kind="";posting=received=deal=fee=null;}
  void write(JSONObject event){
    capture();
    if(!src.equals("CNY"))Core.put(event,"postingRate",rates.optString(src));
    if(kind.equals("move")){JSONObject p=legs.optJSONObject(src+"/"+dst);if(p!=null){for(String k:new String[]{"received","dealRate","fee"})Core.put(event,k,p.optString(k.equals("dealRate")?"deal":k));}}
  }
  void bind(String k,String source,String target){
    target=k.equals("move")?target:"";
    if(k.equals(kind)&&source.equals(src)&&target.equals(dst))return;
    capture();kind=k;src=source;dst=target;posting=received=deal=fee=null;box.removeAllViews();
    boolean cross=k.equals("move")&&!src.equals(dst), foreign=!src.equals("CNY");
    box.setVisibility(k.equals("move")||foreign?View.VISIBLE:View.GONE);
    if(!foreign&&!k.equals("move"))return;
    a.accountDivider(box);
    LinearLayout inner=a.col();a.pad(inner,12,6);a.full(box,inner);
    if(cross){
      JSONObject leg=legs.optJSONObject(src+"/"+dst);if(leg==null)leg=Core.obj();
      a.full(inner,a.txt(FxUi.tr("跨币转账 · 实际到账或成交汇率至少填一项","Cross-currency transfer · Enter the amount received or the exchange rate"),13,Ui.SKY,true));
      received=FxUi.decimal(a,FxUi.tr( "实际到账 ","Amount received: ")+dst,leg.optString("received"));a.full(inner,received);a.space(inner,4);
      deal=FxUi.decimal(a,"",leg.optString("deal"));a.full(inner,FxUi.rateRow(a,deal,src,dst,FxUi.tr("成交汇率","Exchange rate")));a.space(inner,5);
    }
    if(k.equals("move")){
      JSONObject leg=legs.optJSONObject(src+"/"+dst);String prior=leg==null?"":leg.optString("fee");
      fee=FxUi.decimal(a,FxUi.tr("手续费（选填，转出账户支付） · ","Optional fee paid by source · ")+src,prior);a.full(inner,fee);
    }
    if(foreign){
      a.space(inner,5);a.full(inner,a.txt(FxUi.tr("记账时汇率（选填）","Recorded rate (optional)"),13,Ui.SUB,true));
      posting=FxUi.decimal(a,"",rates.optString(src));a.full(inner,FxUi.rateRow(a,posting,src,"CNY",FxUi.tr("记账时汇率","Recorded rate")));
      String manual=FxRates.manual(a,src);if(!manual.isEmpty()){a.full(inner,a.chip(FxUi.tr("使用已保存的手动汇率 ","Use saved manual rate: ")+manual,false,()->posting.setText(manual)));}
      a.hint(inner,FxUi.tr("不知道汇率也可以记账。补填前，这笔收支不会计入人民币统计；应用不会用今天的参考汇率代填。","You can save the transaction without a rate. It won’t count toward CNY totals until you add one. Today’s reference rate won’t be filled in for you."));
    }
  }
}
