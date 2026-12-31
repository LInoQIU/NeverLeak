package app.neverleak.android;

import android.text.Layout;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Check the Android text layouts, not just the source strings or accessibility tree. */
final class Build56CurrencyCases {
  static void uncut(Build50Smoke t,TextView label,boolean singleLine){
    Layout l=label.getLayout();t.check(l!=null&&l.getLineCount()>0&&(!singleLine||l.getLineCount()==1));
    int w=label.getWidth()-label.getCompoundPaddingLeft()-label.getCompoundPaddingRight();
    int h=label.getHeight()-label.getCompoundPaddingTop()-label.getCompoundPaddingBottom();
    t.check(w>0&&l.getHeight()<=h+1&&l.getLineEnd(l.getLineCount()-1)==label.length());
    for(int i=0;i<l.getLineCount();i++)
      t.check(l.getEllipsisCount(i)==0&&l.getLineMax(i)<=w+1);
  }
  static void run(Build50Smoke t)throws Exception {
    MainActivity a=t.a;String mode=t.suite.endsWith("En")?"en":"zh";
    t.ui(()->a.chooseLanguage(null));t.tap(mode.equals("en")?"English":"\u7b80\u4f53\u4e2d\u6587");
    t.await("requested language",()->Lang.en==mode.equals("en"));
    String base=FxRates.base(a);
    String desc=FxUi.tr("\u5207\u6362\u8d44\u4ea7\u663e\u793a\u5e01\u79cd\uff1a","Change display currency: ")+base;
    for(int page:new int[]{0,3}){
      t.ui(()->a.go(page));t.await("base control laid out on page "+page,()->{
        // The outgoing page has the same currency control until the async view request returns.
        if(a.previous!=page || a.page!=page)return false;
        View v=t.find(a.root,desc);
        return v instanceof LinearLayout && v.isLaidOut() && v.getWidth()>0
            && ((TextView)((LinearLayout)v).getChildAt(0)).getLayout()!=null;
      });
      t.ui(()->{LinearLayout control=(LinearLayout)t.find(a.root,desc);uncut(t,(TextView)control.getChildAt(0),true);
        t.check(control.getWidth()>=a.dp(72)&&control.getHeight()>=a.dp(Ui.HIT)&&control.getPaddingLeft()>=a.dp(Ui.S12)&&control.getPaddingRight()>=a.dp(Ui.S12));});
      t.tap(desc);t.await("all currency rows measured",()->{View v=t.find(t.top(),"AED, "+FxCurrency.name("AED"));return v!=null&&v.getWidth()>0;});
      t.ui(()->{for(String code:FxCurrency.CODES){
        t.stage="currency cell "+code+" on "+page+" "+mode;
        LinearLayout cell=(LinearLayout)t.find(t.top(),code+", "+FxCurrency.name(code));t.check(cell!=null&&cell.isSelected()==base.equals(code));
        t.stage+=" hit="+cell.getWidth()+"x"+cell.getHeight()+"px min="+a.dp(Ui.HIT)+" clickable="+cell.isClickable();
        t.check(cell.isClickable()&&cell.getHeight()>=a.dp(Ui.HIT)&&cell.getWidth()>=a.dp(Ui.HIT));
        TextView iso=(TextView)cell.getChildAt(0), name=(TextView)cell.getChildAt(2);
        t.check(code.contentEquals(iso.getText())&&FxCurrency.name(code).contentEquals(name.getText()));
        uncut(t,iso,true);uncut(t,name,false);
      }});
      t.shot("b56-currency-"+mode+"-"+page);t.tap(base);t.await("unchanged selected currency",()->a.picker==null&&base.equals(FxRates.base(a)));
    }
  }
  private Build56CurrencyCases(){}
}
