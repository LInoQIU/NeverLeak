package app.neverleak.android;

import android.view.*;
import android.widget.*;
import android.graphics.Rect;
import org.json.JSONObject;

/** Run strictly on an explicitly selected, empty disposable preview emulator. */
final class Build56EntryPrefixCases {
  final Build50Smoke t; final MainActivity a;
  Build56EntryPrefixCases(Build50Smoke t){this.t=t;a=t.a;}
  static void run(Build50Smoke t)throws Exception {new Build56EntryPrefixCases(t).run();}
  EditText amount(){return (EditText)t.find(t.top(),Lang.t("\u91d1\u989d"));}
  TextView unit(){return t.top().findViewWithTag(EntryAmountRule.UNIT_TAG);}
  void checkDisplay(String code,String raw)throws Exception{
    t.await("prefix "+code+" input "+raw.length(),()->{
      EditText e=amount();TextView u=unit();
      if(e==null||u==null||!u.isShown()||!code.contentEquals(u.getText())||!raw.contentEquals(e.getText())||
        u.getLabelFor()!=e.getId()||u.getWidth()<1||e.getWidth()<1)return false;
      Rect visible=new Rect();if(!u.getGlobalVisibleRect(visible)||visible.width()!=u.getWidth())return false;
      int[] prefixPos=new int[2],inputPos=new int[2];u.getLocationOnScreen(prefixPos);e.getLocationOnScreen(inputPos);
      return inputPos[0]-prefixPos[0]-u.getWidth()==a.dp(Ui.S8)&&e.getHeight()>=a.dp(48);
    });
  }
  void account(String from,String to)throws Exception{
    t.tap("56 "+from);
    t.await("account picker for "+to,()->a.picker!=null&&t.list(t.top())!=null&&t.find(t.top(),"56 "+to)!=null);
    t.ui(()->{
      ListView list=t.list(t.top());View label=t.find(list,"56 "+to);
      int pos=list.getPositionForView(label);t.check(pos>=0);
      View row=list.getChildAt(pos-list.getFirstVisiblePosition());t.check(row!=null&&list.performItemClick(row,pos,list.getItemIdAtPosition(pos)));
    });
  }
  static boolean allInkFits(TextView v){
    android.text.Layout l=v==null?null:v.getLayout();
    if(l==null||l.getLineCount()<1)return false;
    for(int i=0;i<l.getLineCount();i++)if(l.getEllipsisCount(i)!=0||
      l.getLineLeft(i)<-1||l.getLineRight(i)>v.getWidth()-v.getCompoundPaddingLeft()-v.getCompoundPaddingRight()+1)return false;
    return l.getHeight()<=v.getHeight()-v.getCompoundPaddingTop()-v.getCompoundPaddingBottom()+2;
  }
  void verifyEntryLabels()throws Exception{
    t.await("untruncated heading and inset category labels",()->{
      View v=t.find(t.top(),Lang.t("\u70b9\u9009\u5927\u7c7b\u5373\u53ef\u8bb0\u8d26"));
      if(!(v instanceof TextView)||!allInkFits((TextView)v))return false;
      // The category cell itself is accessibility-labelled; check its actual rendered child Layout.
      int count=0;for(String key:a.library.keys("out","",false)){
        String shown=a.library.name("out",key);View cell=t.find(t.top(),shown);
        if(!(cell instanceof LinearLayout))return false;LinearLayout g=(LinearLayout)cell;TextView label=null;
        for(int i=0;i<g.getChildCount();i++)if(g.getChildAt(i) instanceof TextView)label=(TextView)g.getChildAt(i);
        if(label==null||!allInkFits(label)||g.getPaddingLeft()<a.dp(Ui.S4)||g.getPaddingRight()<a.dp(Ui.S4))return false;
        if(Math.abs(2*label.getLeft()+label.getWidth()-g.getWidth())>1)return false;count++;
      }return count>0;
    });
  }
  void realDeleteHold()throws Exception{
    String[] after={null};int[] mid=new int[2];
    t.ui(()->{EditText e=amount();e.setText("12345678");e.setSelection(1,3);});
    t.tap(Lang.t("\u9000\u683c"));checkDisplay("CNY","145678");
    t.ui(()->{EditText e=amount();e.setText("1234567890123456");e.setSelection(e.length());
      View k=t.find(t.top(),Lang.t("\u9000\u683c"));t.check(k!=null);
      k.requestRectangleOnScreen(new Rect(0,0,k.getWidth(),k.getHeight()),true);});
    t.await("keypad scrolled: full delete target accessible",()->{
      View k=t.find(t.top(),Lang.t("\u9000\u683c"));Rect vis=new Rect();if(!k.getGlobalVisibleRect(vis)||vis.width()<k.getWidth()-1||vis.height()<k.getHeight()-1)return false;
      k.getLocationOnScreen(mid);mid[0]+=k.getWidth()/2;mid[1]+=k.getHeight()/2;return true;
    });
    long down=android.os.SystemClock.uptimeMillis();
    boolean pressed=false;try{
      android.view.MotionEvent ev=android.view.MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,mid[0],mid[1],0);
      ev.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
      try{pressed=t.getUiAutomation().injectInputEvent(ev,true);t.check(pressed);}finally{ev.recycle();}
      android.os.SystemClock.sleep(ViewConfiguration.getLongPressTimeout()+380L);
    }finally{
      if(pressed){android.view.MotionEvent up=android.view.MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,mid[0],mid[1],0);
        up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);try{t.check(t.getUiAutomation().injectInputEvent(up,true));}finally{up.recycle();}}
    }
    t.ui(()->{after[0]=amount().getText().toString();t.check(after[0].length()<=14&&"1234567890123456".startsWith(after[0]));});
    android.os.SystemClock.sleep(240);checkDisplay("CNY",after[0]);
    t.ui(()->{t.check(a.data.optInt("rowCount")==0);amount().setText("");});
  }
  void run()throws Exception{
    t.check(t.disposable54&&t.getTargetContext().getPackageName().equals("app.neverleak.android.alpha"));
    t.ui(()->{t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0);FxRates.enable(a,false);});
    for(String c:new String[]{"CNY","USD","JPY"}){
      String id="prefix56"+c.toLowerCase(java.util.Locale.ROOT);
      t.ui(()->{JSONObject e=t.account(id,"56 "+c,2,"1000");Core.put(e,"currency",c);a.save(e,"",null);});
      t.await("synthetic "+c+" account",()->a.byId.containsKey(id)&&!a.saving);
    }
    t.ui(()->a.transaction(null,"prefix56cny",false));
    checkDisplay("CNY","");verifyEntryLabels();realDeleteHold();t.tap("00");checkDisplay("CNY","00");
    t.tap(Lang.t("\u6536\u5165"));checkDisplay("CNY","00");
    account("CNY","USD");checkDisplay("USD","00");
    t.tap(Lang.t("\u6e05\u7a7a"));t.tap("2");t.tap("+");t.tap("8");checkDisplay("USD","2+8");
    t.tap("=");checkDisplay("USD","10.00");
    t.tap(Lang.t("\u8f6c\u8d26"));checkDisplay("USD","10.00");
    // Destination must not relabel the outgoing amount, even if it differs from valuation CNY.
    t.ui(()->t.check("CNY".equals(FxRates.base(a))));
    t.tap(Lang.t("\u652f\u51fa"));account("USD","JPY");checkDisplay("JPY","10.00");
    t.tap(Lang.t("\u6e05\u7a7a"));checkDisplay("JPY","");t.ui(()->t.check("0".contentEquals(amount().getHint())));
    t.tap("2");t.tap("+");t.tap("8");t.tap("=");checkDisplay("JPY","10");
    t.tap(Lang.t("\u6536\u8d77"));checkDisplay("JPY","10");
    t.ui(()->t.check(amount().performClick()));checkDisplay("JPY","10");
    t.ui(()->{amount().setText("999999999999");amount().setSelection(amount().length());});
    checkDisplay("JPY","999999999999");
    t.ui(()->{View parent=(View)amount().getParent();t.check(amount().getWidth()<=parent.getWidth()&&unit().getWidth()+a.dp(Ui.S8)+amount().getWidth()<=parent.getWidth());});
    t.tap(Lang.t("\u6e05\u7a7a"));t.tap("8");t.tap(Lang.t("\u9910\u996e"));checkDisplay("JPY","8");
    t.tap(Lang.t("\u518d\u8bb0"));t.await("add another after save",()->a.data.optInt("rowCount")==1&&a.sheet!=null&&!a.saving);
    checkDisplay("JPY","");t.ui(()->{t.check(a.byId.get("prefix56jpy").optLong("balance")==992);a.dismiss();});
    t.ui(()->{JSONObject row=a.data.optJSONArray("rows").optJSONObject(0);t.check(row!=null&&row.optLong("value")==8&&"prefix56jpy".equals(row.optString("a")));a.transaction(row,"",false);});
    checkDisplay("JPY","8");t.ui(()->{t.check(FxRates.base(a).equals("CNY")&&a.data.optInt("rowCount")==1);a.dismiss();});
  }
}
