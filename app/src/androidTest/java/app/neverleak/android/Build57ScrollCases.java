package app.neverleak.android;

import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

/** Real touch stream in an attached, synthetic fixture. No ledger mutation. */
final class Build57ScrollCases {
  private final Build50Smoke t;
  private final MainActivity a;
  private ScrollView scroller;
  private View target;
  private int taps, picks;
  private int[] loc = new int[2];
  private float w,h;
  Build57ScrollCases(Build50Smoke runner) { t=runner; a=t.a; }

  void mount(boolean fixed, boolean chart) throws Exception {
    t.ui(()->{
      if (scroller!=null) a.app.removeView(scroller);
      taps=0; picks=0;
      scroller=fixed ? new LedgerScrollView(a) : new ScrollView(a);
      scroller.setVerticalScrollBarEnabled(false);
      scroller.setClipToPadding(false);scroller.setFillViewport(true);
      // Keep stretch off in this one test: only actual scrollY counts as scrolling.
      scroller.setOverScrollMode(View.OVER_SCROLL_NEVER);
      scroller.setPadding(0,0,0,a.dp(48));
      LinearLayout body=new LinearLayout(a); body.setOrientation(LinearLayout.VERTICAL);
      body.setMinimumHeight(a.dp(chart ? 440 : 228));
      if (chart) {
        Art.Trend curve=new Art.Trend(a,new long[]{20,30,25,45,38,50,41,36},i->picks++);
        target=curve;body.addView(curve,new LinearLayout.LayoutParams(-1,a.dp(96)));
      } else {
        android.widget.TextView row=new android.widget.TextView(a);
        target=row; row.setText("Synthetic touch target");row.setOnClickListener(v->taps++);
        body.addView(row,new LinearLayout.LayoutParams(-1,a.dp(158)));
      }
      scroller.addView(body,new FrameLayout.LayoutParams(-1,-2));
      FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(a.dp(220),a.dp(244));
      p.leftMargin=a.dp(12);p.topMargin=a.dp(12);
      scroller.setElevation(a.dp(16));scroller.setBackgroundColor(Ui.PANEL);
      a.app.addView(scroller,p);
    });
    t.await("attached gesture fixture",()->scroller.isShown() && scroller.getHeight()==a.dp(244)
      && target.getWidth()>0 && !scroller.isLayoutRequested());
    t.ui(()->{ target.getLocationOnScreen(loc);w=target.getWidth();h=target.getHeight(); });
  }
  void event(long down,int action,float x,float y) {
    MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,loc[0]+x*w,loc[1]+y*h,0);
    try {
      e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
      if (!t.getUiAutomation().injectInputEvent(e,true)) throw new AssertionError("Touch injection rejected");
    } finally { e.recycle(); }
  }
  void stroke(float x,float y,float endX,float endY,int last) {
    long down=SystemClock.uptimeMillis();event(down,MotionEvent.ACTION_DOWN,x,y);
    for(int i=1;i<=8;i++){
      SystemClock.sleep(18);
      event(down,MotionEvent.ACTION_MOVE,x+(endX-x)*i/8f,y+(endY-y)*i/8f);
    }
    SystemClock.sleep(30);event(down,last,endX,endY);t.waitForIdleSync();SystemClock.sleep(150);
  }
  int measuredY() throws Exception {
    int[] y={0};t.ui(()->y[0]=scroller.getScrollY());return y[0];
  }
  void run() throws Exception {
    Build56DockCases.gate(t);
    Bundle m=new Bundle();
    try {
      mount(false,false);
      t.ui(()->{
        int child=scroller.getChildAt(0).getHeight(), outer=scroller.getHeight();
        if(child<=outer-scroller.getPaddingBottom() || child>=outer)
          throw new AssertionError("Fixture did not exercise bottom-padding-only overflow");
        m.putInt("childPx",child);m.putInt("heightPx",outer);m.putInt("bottomPadPx",scroller.getPaddingBottom());
        m.putBoolean("standardCanMove",scroller.canScrollVertically(1));
      });
      stroke(.36f,.76f,.49f,.37f,MotionEvent.ACTION_UP); m.putInt("standardRowScrollPx",measuredY());
      mount(true,false);
      t.ui(()->{if(!scroller.canScrollVertically(1))throw new AssertionError("Wrong padded range");});
      stroke(.36f,.76f,.49f,.37f,MotionEvent.ACTION_UP);
      int pos=measuredY();
      if(pos<=0||taps!=0) throw new AssertionError("Clickable row drag failed: y="+pos+", taps="+taps);
      m.putInt("fixedRowScrollPx",pos);
      mount(true,false);
      long down=SystemClock.uptimeMillis();event(down,MotionEvent.ACTION_DOWN,.45f,.45f);
      SystemClock.sleep(40);event(down,MotionEvent.ACTION_UP,.45f,.45f);t.waitForIdleSync();
      t.await("ordinary row tap remains functional",()->taps==1);
      mount(true,true);stroke(.25f,.82f,.29f,.16f,MotionEvent.ACTION_UP);
      int chartY=measuredY();if(chartY<=0 || picks!=0)throw new AssertionError("Chart vertical axis: y="+chartY+" picks="+picks);
      m.putInt("chartVerticalPx",chartY);
      mount(true,true);stroke(.12f,.52f,.77f,.53f,MotionEvent.ACTION_UP);
      if(measuredY()!=0||picks==0)throw new AssertionError("Chart horizontal scrub lost");
      m.putInt("horizontalPicks",picks);
      mount(true,true);down=SystemClock.uptimeMillis();event(down,MotionEvent.ACTION_DOWN,.16f,.5f);
      event(down,MotionEvent.ACTION_CANCEL,.16f,.5f);t.waitForIdleSync();
      if(picks!=0)throw new AssertionError("Canceled gesture unexpectedly selected a day");
      m.putString("touchChecks","PASS: attached controls, raw pointer, no programmatic scroll");
      t.sendStatus(1,m);
    } finally {t.ui(()->{if(scroller!=null)a.app.removeView(scroller);});}
  }
}
