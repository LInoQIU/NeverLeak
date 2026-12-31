package app.neverleak.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Opt-in on an empty, synthetic, unlocked preview AVD only. Render actual Android views and
 * check the visible ink: XML bounds alone cannot detect glyph-baseline or optical centering. */
final class Build57TypographyCases {
  static boolean ready(View v){return v!=null&&v.isLaidOut()&&!v.isLayoutRequested()&&v.getWidth()>0&&v.getHeight()>0;}
  static View tag(Build50Smoke t,String name){return t.top().findViewWithTag(name);}
  static void laid(Build50Smoke t,String name)throws Exception{t.await("laid out "+name,()->ready(tag(t,name)));}
  static void complete(Build50Smoke t,TextView v){
    Layout l=v.getLayout();t.check(l!=null&&l.getLineCount()>0);
    int k=l.getLineCount()-1;t.check(l.getLineEnd(k)==v.length());
    t.check(l.getHeight()<=v.getHeight()-v.getCompoundPaddingTop()-v.getCompoundPaddingBottom()+1);
    for(int i=0;i<=k;i++)t.check(l.getEllipsisCount(i)==0);
  }
  // Transparent render isolates glyphs from the card background without changing live views:
  // plot captions have no background. For a CTA, match glyph color to avoid counting its fill.
  static Rect ink(TextView v){
    Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
    try{v.draw(new Canvas(b));Rect r=new Rect(b.getWidth(),b.getHeight(),0,0);int text=v.getCurrentTextColor();
      int[] row=new int[b.getWidth()];
      for(int y=0;y<b.getHeight();y++){b.getPixels(row,0,row.length,0,y,row.length,1);
        for(int x=0;x<row.length;x++){int p=row[x];
          if(Color.alpha(p)>=150 && Math.abs(Color.red(p)-Color.red(text))<38 &&
             Math.abs(Color.green(p)-Color.green(text))<38 && Math.abs(Color.blue(p)-Color.blue(text))<38){
            r.left=Math.min(x,r.left);r.right=Math.max(x+1,r.right);r.top=Math.min(y,r.top);r.bottom=Math.max(y+1,r.bottom);}
        }}return r;
    }finally{b.recycle();}
  }
  static void centered(Build50Smoke t,ViewGroup box,TextView v,boolean horizontal,String what){
    complete(t,v);Rect r=ink(v);t.check(!r.isEmpty());
    int[] c=new int[2],p=new int[2];v.getLocationInWindow(c);box.getLocationInWindow(p);r.offset(c[0]-p[0],c[1]-p[1]);
    int deltaY=Math.abs(r.top-(box.getHeight()-r.bottom));
    t.stage=what+" upper="+r.top+" lower="+(box.getHeight()-r.bottom);
    t.check(deltaY<=t.a.dp(3)); // difference of the two gaps, not a per-side allowance
    if(horizontal)t.check(Math.abs(r.left-(box.getWidth()-r.right))<=t.a.dp(4));
  }
  static void run(Build50Smoke t)throws Exception{
    MainActivity a=t.a;
    t.ui(()->{t.check(a.byId.isEmpty()&&!a.hidden);a.chooseLanguage(null);});
    boolean en=t.suite.endsWith("En");t.tap(en?"English":"\u7b80\u4f53\u4e2d\u6587");t.await("language",()->Lang.en==en);
    t.ui(()->a.go(3));laid(t,"empty-action");
    t.ui(()->{TextView c=(TextView)tag(t,"empty-action");complete(t,c);Rect r=ink(c);
      t.check(!r.isEmpty()&&c.getHeight()>=a.dp(a.HIT)&&c.getPaddingLeft()==a.dp(a.S24)&&c.getPaddingRight()==c.getPaddingLeft());
      t.check(Math.abs(r.top-(c.getHeight()-r.bottom))<=a.dp(3)&&Math.abs(r.left-(c.getWidth()-r.right))<=a.dp(4));});
    t.ui(()->a.tools.settings());laid(t,"panel-title-row");
    t.ui(()->{LinearLayout row=(LinearLayout)tag(t,"panel-title-row");TextView title=(TextView)row.getChildAt(0);
      complete(t,title);t.check(row.getPaddingLeft()==0&&row.getPaddingRight()==0&&title.getLeft()==0);
      a.dismiss();a.go(2);});
    // go(2) queues a view read; before it completes there is no clickable report tab.
    // Exercise the same rendered control as a user, after the monthly screen exists.
    String mo=en?"Month":"\u6708\u5ea6", yr=en?"Year":"\u5e74\u5ea6";
    t.await("visible monthly report and actionable year tab",()->{
      View m=t.find(t.top(),mo),y=t.find(t.top(),yr);
      return a.page==2 && !a.stats53.annual && !a.saving && a.sheet==null && a.picker==null
          && a.displayedRequest!=null && a.displayedRequest.optBoolean("daily")
          && ready(m) && m.isShown() && m.isSelected()
          && ready(y) && y.isShown() && y.isEnabled() && y.isClickable() && !y.isSelected()
          && y.getGlobalVisibleRect(new Rect());
    });
    t.tap(yr);
    laid(t,"report-summary");laid(t,"report-plot-row");laid(t,"report-empty");
    t.ui(()->{LinearLayout panel=(LinearLayout)tag(t,"report-summary");
      t.check(panel.getPaddingTop()==a.dp(a.S12)&&panel.getPaddingBottom()==panel.getPaddingTop());
      View legend=tag(t,"report-legend");ViewGroup host=(ViewGroup)legend.getParent();
      int i=host.indexOfChild(legend);View bars=host.getChildAt(i+2);
      t.check(bars.getTop()-legend.getBottom()==a.dp(a.S8));
      int seen=0;
      for(int j=0;j<((ViewGroup)bars).getChildCount();j++){
        View view=((ViewGroup)bars).getChildAt(j);if(!"report-plot-row".equals(view.getTag()))continue;
        LinearLayout row=(LinearLayout)view, words=(LinearLayout)row.getChildAt(0);
        t.check(row.getHeight()>=a.dp(a.HIT));
        if(words.getOrientation()==LinearLayout.HORIZONTAL){
          centered(t,row,(TextView)words.getChildAt(0),false,"annual month "+j);
          centered(t,row,(TextView)words.getChildAt(1),false,"annual amount "+j);
        }else{
          // At large sizes where the amount stacks, both full labels must remain visible;
          // the pair, not each line separately, is centered in its row.
          complete(t,(TextView)words.getChildAt(0));complete(t,(TextView)words.getChildAt(1));
          t.check(Math.abs(words.getTop()-(row.getHeight()-words.getBottom()))<=a.dp(1));
        }seen++;
      }
      t.check(seen==12);LinearLayout empty=(LinearLayout)tag(t,"report-empty");
      t.check(empty.getChildCount()==1&&empty.getPaddingTop()==a.dp(a.S12));
      centered(t,empty,(TextView)empty.getChildAt(0),false,"category empty");});
    t.shot("b57-report-layout-"+(en?"en":"zh"));
  }
}
