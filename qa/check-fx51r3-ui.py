"""Execute real copy and amount-overlay callbacks against isolated host boundaries, without a ledger, SDK session or network."""
from pathlib import Path
import subprocess,tempfile
root=Path(__file__).resolve().parents[1];j=root/'app/src/main/java/app/neverleak/android'
def method(text,sig):
    n=text.index(sig);i=text.index('{',n);level=1;q=i+1
    while level:level+=(text[q]=='{')-(text[q]=='}');q+=1
    return text[n:q]
forms=(j/'Forms.java').read_text('utf8');main=(j/'MainActivity.java').read_text('utf8');fx=(j/'FxUi.java').read_text('utf8')
assert 'EntryAmountRule.field(Forms.this,amount,amountUnit)' in method(forms[forms.index('class Editor {'):],'void show()')
assert 'FxUi.valuationNotes(this,content)' in method(main,'void hero()') and 'FxUi.valuationNotes(this,content)' in method(main,'void wallet()')
assert 'FxUi.historyNote' not in method(main,'void hero()') and 'FxUi.excludedEntries' in method(main,'void hero()')
for term in ['现值按本机报价估算','历史入账口径','缺汇率的收支不会混入']:assert not any(term in (j/n).read_text('utf8') for n in ['FxUi.java','FxEntryFields.java','Tools.java'])
probe=r'''package app.neverleak.android;
import java.util.*;import android.widget.EditText;import android.graphics.drawable.GradientDrawable;
class LinearLayout{}
class JSONArray{final List<String> ids;JSONArray(String...v){ids=Arrays.asList(v);}int length(){return ids.size();}String optString(int i){return ids.get(i);}}
class JSONObject{JSONArray missing;boolean overflow;JSONObject optJSONObject(String k){return this;}JSONArray optJSONArray(String k){return missing;}boolean optBoolean(String k){return overflow;}}
class Forms{float density=1;boolean foreign,hidden;String base="CNY";JSONObject data=new JSONObject();List<String> hints=new ArrayList<>();
 int dp(float n){return Math.round(n*density);}GradientDrawable box(int tint,int radius,int edge){if(tint!=0xff48596c||radius<=0)throw new AssertionError();return new GradientDrawable();}
 void hint(LinearLayout l,String s){hints.add(s);}}
class MainActivity extends Forms{boolean need,stale;String name(String x){return x;}Object chip(String s,boolean b,Runnable r){return s;}void full(LinearLayout l,Object o){}}
class FxRates{static String base(Forms a){return a.base;}static boolean stale(MainActivity a){return a.stale;}}
class FxUi{static String tr(String z,String e){return Lang.either(z,e);}static boolean foreign(Forms a){return a.foreign;}static boolean needsPublic(MainActivity a){return a.need;}
 static void refreshQuotes(MainActivity a,boolean b,Object o){}static void unvalued(MainActivity a){}static void credit(MainActivity a,LinearLayout l){}
 METHODS
}
public class CopyRuleProbe{
 static void ck(boolean x){if(!x)throw new AssertionError();}
 static int px(float d,float v){return Math.round(d*v);}
 public static void main(String[] args){
   ck(Lang.entries(1).equals("1 笔"));Lang.en=true;ck(Lang.entries(1).equals("1 entry")&&Lang.entries(2).equals("2 entries")&&Lang.accounts(1).equals("1 account"));
   MainActivity a=new MainActivity();LinearLayout l=new LinearLayout();
   for(boolean english:new boolean[]{false,true}){
    Lang.en=english;String exact=english?"Total assets are estimated using the latest available rates. Income and expenses use the rates recorded with each transaction.":"总资产按最新可用汇率估算，历史收支按记账时的汇率统计。";
    a.foreign=false;a.base="CNY";a.need=false;a.stale=false;a.data.missing=null;a.hints.clear();FxUi.valuationNotes(a,l);ck(a.hints.isEmpty());
    a.foreign=true;FxUi.valuationNotes(a,l);ck(a.hints.equals(Collections.singletonList(exact)));
    a.foreign=false;a.base="USD";a.need=true;a.stale=true;a.hidden=false;a.data.missing=new JSONArray("自定义 / Sam");a.hints.clear();FxUi.valuationNotes(a,l);
    ck(a.hints.contains(exact)&&a.hints.size()==3&&a.hints.get(0).contains("自定义 / Sam")&&a.hints.get(2).contains(english?"out of date":"过期"));
    a.hidden=true;a.hints.clear();FxUi.valuationNotes(a,l);ck(a.hints.get(0).contains("••••")&&!a.hints.get(0).contains("Sam"));a.hidden=false;
    a.hints.clear();FxUi.historyNote(a,l,1);ck(a.hints.size()==1&&a.hints.get(0).contains("CNY")&&a.hints.get(0).contains(english?"1 transaction is":"1 笔"));
    ck(FxUi.excludedEntries(2).contains(english?"2 transactions are":"2 笔"));
    ck(Lang.error("汇率必须为正数，最多八位小数").contains("8"));ck(Lang.error("到账金额与所填成交汇率不一致").contains(english?"amount received":"到账金额"));
    ck(Lang.error("文件版本链无效").contains(english?"export":"重新导出"));ck(Lang.error("「自定义 / Sam」不用于翻译").equals("「自定义 / Sam」不用于翻译"));
    ck(Lang.t("恢复备份会替换这台设备上的账本。要保留两边的改动，请取消并选择「跨设备同步」。").contains(english?"replaces":"替换"));
   }
   System.out.println("PASS: bilingual overview/wallet notes, missing/stale states, privacy, singular/plural, error messages and restore warning. Actual Android divider pixels are covered by Build51R4Visual.");
 }}
'''
widget=r'''package android.widget;
import android.graphics.drawable.GradientDrawable;
public class EditText{public int baseline,adds;public Paint paint=new Paint();public Layer layer=new Layer();public int getBaseline(){return baseline;}public Paint getPaint(){return paint;}public Layer getOverlay(){return layer;}
 public static class Paint{public int d;public float descent(){return d;}}public static class Layer{public GradientDrawable g;public void add(GradientDrawable s){g=s;}}
 public interface Listener{void run(Object v,int a,int b,int c,int d,int e,int f,int g,int h);}Listener change;
 public void addOnLayoutChangeListener(Listener l){adds++;change=l;}public void layout(int w,int h){change.run(this,0,0,w,h,0,0,0,0);}}
'''
grad='package android.graphics.drawable;public class GradientDrawable{public int x,y,x2,y2;public void setBounds(int a,int b,int c,int d){x=a;y=b;x2=c;y2=d;}}'
with tempfile.TemporaryDirectory(dir=root/'build',prefix='r3-copy-') as name:
    out=Path(name);inputs=[];methods='\n'.join(method(fx,k)for k in ['static void valuationNotes(','static String excludedEntries(','static void historyNote('])
    for n,body in [('CopyRuleProbe.java',probe.replace('METHODS',methods)),('android/widget/EditText.java',widget),('android/graphics/drawable/GradientDrawable.java',grad)]:
        f=out/n;f.parent.mkdir(exist_ok=True,parents=True);f.write_text(body,'utf8');inputs.append(str(f))
    subprocess.run(['javac','-J-Xmx128m','-encoding','UTF-8','-d',str(out),*inputs,str(j/'Lang.java')],check=True)
    subprocess.run(['java','-Xmx96m','-cp',str(out),'app.neverleak.android.CopyRuleProbe'],check=True)
