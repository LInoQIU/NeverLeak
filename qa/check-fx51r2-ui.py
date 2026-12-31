"""Host interaction checks for actual production Java callbacks with a lightweight View/Prefs boundary.
Does not simulate Android layout/IME, native accounting, or replace the compiled device instrumentation."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess
root=Path(__file__).resolve().parents[1]
src=root/"app/src/main/java/app/neverleak/android"
def method(s,name):
    i=s.index(name);p=s.index("{",i);d=1;q=p+1
    while d:
        d+=(s[q]=="{")-(s[q]=="}");q+=1
    return s[i:q]
def host(s):
    for pre in ["android.graphics.drawable.","android.util.","android.view.accessibility.","android.widget."]:
        s=s.replace(pre,"")
    return s
fx=(src/"FxUi.java").read_text("utf8");forms=(src/"Forms.java").read_text("utf8");home=(src/"MainActivity.java").read_text("utf8")
assert "FxUi.baseControl(this,true)" in method(home,"void hero()") and "FxUi.baseControl(this,false)" in method(home,"void wallet()")
assert 'chooseBase(a,()->menu(a))' in method(fx,"static void menu(")
assert 'chip("中 / EN"' not in forms and 'fresh?accountPickerArrow():null' in forms and 'View arrow=accountPickerArrow();' in forms
assert 'button(Lang.t("再记"),false,()->submit(true))' in forms and 'new LinearLayout.LayoutParams(0,H,1f)' in forms and 'new LinearLayout.LayoutParams(0,H,editMode?1f:2f)' in forms
assert 'again.setMinHeight(dp(50))' in forms and 'done.setMinHeight(dp(50))' in forms
assert 'FxUi.rateRow(Forms.this,openingFx,c,"CNY",title)' in forms and 'rateRow(a,e,c,"CNY",title)' in method(fx,"static void manual(")
assert 'rateRow(a,direct,from[0],to[0]' in method(fx,"static void calc(")
methods="\n".join(host(method(fx,tag)) for tag in ["static View baseControl(","static void chooseBase(","static void choose(","static LinearLayout rateRow("])
entries=(src/"FxEntryFields.java").read_text("utf8")
entries=entries[entries.index('final class FxEntryFields'):]
h=r'''package app.neverleak.android;
import java.util.*;import java.util.function.*;
class Lang{static boolean en=true;static Locale locale(){return Locale.US;}}
class TypedValue{static int COMPLEX_UNIT_SP;}
class AccessibilityNodeInfo{void setHintText(String t){}}
class InsetDrawable{InsetDrawable(Object b,int a,int c,int d,int e){}}
class View{
 static final int LAYOUT_DIRECTION_LTR=0,TEXT_DIRECTION_LTR=3,IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS=4,VISIBLE=0,GONE=8;
 String desc="";Runnable click;ViewGroup parent;boolean selected;int w,h;Object params;
 void setContentDescription(String s){desc=s;}void setLayoutDirection(int n){} void setTextDirection(int n){} void setGravity(int n){}
 void setMinimumWidth(int n){} void setFocusable(boolean b){}void setBackground(Object o){}void setSelected(boolean b){selected=b;}
 void setImportantForAccessibility(int n){}void setVisibility(int n){}ViewGroup getParent(){return parent;}
 void setAccessibilityDelegate(AccessibilityDelegate d){}static class AccessibilityDelegate{public void onInitializeAccessibilityNodeInfo(View v,AccessibilityNodeInfo n){}}
}
class ViewGroup extends View{
 List<View> kids=new ArrayList<>();
 void add(View v){if(v.parent!=null)throw new IllegalStateException("child already attached");v.parent=this;kids.add(v);}
 void removeView(View v){if(kids.remove(v))v.parent=null;}void removeAllViews(){for(View v:kids)v.parent=null;kids.clear();}
}
class LinearLayout extends ViewGroup{void setBaselineAligned(boolean b){}}
class FrameLayout extends ViewGroup{FrameLayout(Forms c){}static class LayoutParams{int w,h,g;LayoutParams(int w,int h,int g){this.w=w;this.h=h;this.g=g;}}
 void addView(View v,LayoutParams p){v.params=p;add(v);}}
class TextView extends View{String text="",hint="";void setText(String s){text=s;}String getText(){return text;}
 void setAutoSizeTextTypeUniformWithConfiguration(int a,int b,int c,int u){}void setSingleLine(boolean b){}void setHint(String s){hint=s;}String getHint(){return hint;}}
class EditText extends TextView{}class ImageView extends View{}
class JSONObject extends HashMap<String,Object>{
 JSONObject optJSONObject(String k){return get(k) instanceof JSONObject?(JSONObject)get(k):null;}String optString(String k){return String.valueOf(getOrDefault(k,""));}
 long optLong(String k){return get(k) instanceof Number?((Number)get(k)).longValue():0;}}
class Core{static JSONObject obj(Object...kv){JSONObject o=new JSONObject();for(int i=0;i<kv.length;i+=2)put(o,(String)kv[i],kv[i+1]);return o;}
 static void put(JSONObject o,String k,Object v){o.put(k,v);}}
class FxRates{static String value="CNY";static int writes;static String base(Forms a){return value;}static FxRates p(Forms a){return new FxRates();}
 FxRates edit(){return this;}FxRates putString(String k,String v){if(!"fxBase".equals(k))throw new AssertionError(k);value=v;writes++;return this;}void apply(){}
 static String manual(Forms a,String c){return "";}}
class Ui{static final int W=-1,H=-2,TEXT=1,SKY=2,DIM=3,EDGE=4,FIELD=5,SUB=6,SELECTED=7;}
class Forms extends Ui{static final int CENTER=17;LinearLayout panel;Runnable pending;
 int dp(int n){return n;}void pad(View v,int a,int b){}Object box(int a,int b,int c){return null;}void closePicker(){panel=null;}
 LinearLayout row(){return new LinearLayout();}LinearLayout col(){return new LinearLayout();}ImageView icon(String n,int s,int c){return new ImageView();}
 TextView one(String s,int n,int c,boolean b){TextView t=new TextView();t.setText(s);return t;}
 TextView txt(String s,int n,int c,boolean b){return one(s,n,c,b);}TextView number(String s,int n,int c){return one(s,n,c,false);}
 void add(LinearLayout l,View v,int w,int h){l.add(v);v.w=w;v.h=h;}void full(LinearLayout l,View v){add(l,v,W,H);}void grow(LinearLayout l,View v,int h){add(l,v,0,h);}
 void space(LinearLayout b,int n){}<T extends View>T act(T v,Runnable r){v.click=r;return v;}
 void columns(LinearLayout l,int n,int count,IntFunction<View> f,int h){for(int i=0;i<count;i++)l.add(f.apply(i));}
 void showPanel(String t,LinearLayout l,Object x,Object y,Object z,boolean b){panel=l;}
 void accountDivider(LinearLayout l){} void hint(LinearLayout l,String s){}TextView chip(String s,boolean a,Runnable r){return act(one(s,1,1,false),r);}
 ARROW
}
class MainActivity extends Forms{int refreshes;String confirmation;void refresh(boolean b){refreshes++;}void confirm(String t,String d,String yes,Runnable r){confirmation=d;pending=r;}}
class FxUi{static final int CENTER=17,START=1,CENTER_VERTICAL=16; static String tr(String z,String e){return Lang.en?e:z;}
 static EditText decimal(Forms a,String h,String v){EditText e=new EditText();e.setHint(h);e.setText(v);return e;}
 METHODS
}
ENTRIES
public class Probe{
 static void ok(boolean b){if(!b)throw new AssertionError();}
 static void tap(View v){ok(v.click!=null);v.click.run();}static void choose(MainActivity a,String c){
 ok(a.panel.kids.size()==22&&a.panel.kids.get(0).desc.startsWith("CNY,"));
 for(View v:a.panel.kids){ok(v.selected==v.desc.startsWith(FxRates.value+","));if(v.desc.startsWith(c+",")){tap(v);return;}}throw new AssertionError();}
 static void checkDisplayCopy(){
   for(boolean english:new boolean[]{false,true})for(String c:FxCurrency.CODES){
     Lang.en=english;MainActivity app=new MainActivity();FxRates.value=c.equals("USD")?"CNY":"USD";
     int priorWrites=FxRates.writes;String prior=FxRates.value;
     tap(FxUi.baseControl(app,true));choose(app,c);
     String expected=english?"Total assets will be shown in "+c+" ("+FxCurrency.name(c)+"). This won’t change account balances in their original currencies, past income and expenses, or budgets.":"总资产将以"+FxCurrency.name(c)+"（"+c+"）显示。账户原币余额、历史收支和预算均不受影响。";
     ok(expected.equals(app.confirmation)&&FxRates.value.equals(prior)&&FxRates.writes==priorWrites);
     if(!english&&c.equals("CNY"))ok(app.confirmation.equals("总资产将以人民币（CNY）显示。账户原币余额、历史收支和预算均不受影响。"));
     app.pending=null;
   }
   Lang.en=true;FxRates.value="CNY";
 }
 public static void main(String[] args){
 checkDisplayCopy();
 MainActivity a=new MainActivity();View hero=FxUi.baseControl(a,true);ok(hero.desc.endsWith("CNY"));tap(hero);choose(a,"USD");
 a.pending=null;ok(FxRates.writes==0);tap(hero);choose(a,"USD");a.pending.run();ok(FxRates.value.equals("USD")&&a.refreshes==1);
 View wallet=FxUi.baseControl(a,false);ok(wallet.desc.endsWith("USD"));tap(wallet);choose(a,"USD");ok(FxRates.writes==1);
 tap(wallet);choose(a,"CNY");a.pending.run();ok(FxRates.value.equals("CNY")&&a.refreshes==2);
 FrameLayout slot=(FrameLayout)a.accountPickerArrow();FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)slot.kids.get(0).params;ok(p.w==16&&p.h==16&&p.g==17);
 FxEntryFields f=new FxEntryFields(a,Core.obj(),false);f.bind("move","USD","JPY");ok(f.posting.hint.equals("e.g. 6.71")&&f.deal.hint.equals("e.g. 150.25")&&f.posting.text.isEmpty()&&f.deal.text.isEmpty());
 LinearLayout eq=(LinearLayout)f.posting.parent;ok(((TextView)eq.kids.get(0)).text.equals("1 USD =")&&((TextView)eq.kids.get(2)).text.equals("CNY"));
 f.posting.setText("6.12345678");f.received.setText("1500");f.bind("out","JPY","");ok(f.posting.hint.equals("e.g. 0.04")&&f.posting.text.isEmpty());
 f.bind("move","USD","JPY");ok(f.posting.text.equals("6.12345678")&&f.received.text.equals("1500"));
 JSONObject event=Core.obj();f.write(event);ok(event.optString("postingRate").equals("6.12345678")&&event.optString("dealRate").isEmpty()&&event.optString("received").equals("1500"));
 Lang.en=false;f.bind("out","JPY","");ok(f.posting.hint.equals("例如 0.04"));f.write(event);ok(event.optString("postingRate").isEmpty());
 EditText retained=new EditText();retained.setText("2.71828182");FxUi.rateRow(a,retained,"USD","CNY","opening");
 FxUi.rateRow(a,retained,"JPY","CNY","opening");ok(retained.text.equals("2.71828182")&&retained.hint.equals("例如 0.04"));
 System.out.println("PASS: r5 confirmed copy in all 22 currencies and both languages; production base chips/picker/cancel/confirm, 22 ordered cells, 16dp trailing glyph, actual editor bind/blank/eight-digit/draft/write and reparented rate field (host View boundary).");
 }}
'''
h=h.replace('ARROW',host(method(forms,'private View accountPickerArrow(')).replace('private View','View',1)).replace('METHODS',methods).replace('ENTRIES',entries)
with TemporaryDirectory(dir=root/"build",prefix="r2-ui-") as td:
    tmp=Path(td);f=tmp/"Probe.java";f.write_text(h,encoding="utf8")
    subprocess.run(["javac","-J-Xmx128m","-encoding","UTF-8","-d",td,str(f),str(src/"FxCurrency.java")],check=True)
    subprocess.run(["java","-Xmx96m","-cp",td,"app.neverleak.android.Probe"],check=True)
