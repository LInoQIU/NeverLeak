package app.neverleak.android;

import android.view.View;
import android.view.WindowInsets;
import android.os.Build;

// Call on the instrumentation UI thread after the main page has settled (no sheet/IME).
// No tap, setting change, access to a ledger, saving or network.
final class Build56DockCases {
  static void gate(Build50Smoke t) {
    if (!t.disposable54 || !"app.neverleak.android.alpha".equals(t.getTargetContext().getPackageName())
        || !(Build.HARDWARE.equals("ranchu") || Build.HARDWARE.equals("goldfish")))
      throw new IllegalStateException("Disposable emulator preview required");
    // Host separately verifies -s emulator-5586, emu avd name == NeverLeakBeta1QA,
    // ro.boot.qemu == 1 and boot_completed before launching this read-only geometry test.
  }
  static void run(Build50Smoke t) throws Exception {
    gate(t);
    MainActivity a=t.a;
    t.await("settled primary dock",() -> a.dock.isShown() && a.addEntry.isShown() &&
        a.dock.getHeight()>0 && !a.dock.isLayoutRequested() && !a.imeVisible &&
        !a.app.isLayoutRequested() && !a.selecting && a.sheet==null && a.picker==null);
    t.ui(() -> a.go(0));
    t.await("home summary measured",() -> a.page==0 && a.root.findViewWithTag("summary-value-2")!=null && !a.app.isLayoutRequested());
    t.ui(() -> checkMonthlySummary(a));
    String[] measured={null};
    t.ui(() -> measured[0]=check(a));
    android.os.Bundle metrics=new android.os.Bundle();
    metrics.putString("dock56",measured[0]+"; width "+a.safeWidth+"dp; fontScale "
        +a.getResources().getConfiguration().fontScale);
    t.sendStatus(1,metrics);
    t.shot("build56-dock-"+a.safeWidth+"dp-"+a.bottomSafe+"px");
  }
  static void checkMonthlySummary(MainActivity a) {
    String[] labels={Lang.t("支出"),Lang.t("收入"),Lang.t("结余")};
    String[] keys={"exp","inc","surplus"};
    String month=Lang.shortMonth(a.month);
    boolean shared=a.root.findViewWithTag("summary-month")!=null;
    for (int i=0;i<3;i++) {
      android.widget.TextView title=a.root.findViewWithTag("summary-label-"+i);
      android.widget.TextView amount=a.root.findViewWithTag("summary-value-"+i);
      String shown=a.cash(a.data.optLong(keys[i]));
      if(!a.hidden && a.data.optInt(i==0?"missingExpense":i==1?"missingIncome":"missingMonth")>0) {
        boolean none=i==2 ? a.data.optLong("exp")==0 && a.data.optLong("inc")==0 : a.data.optLong(keys[i])==0;
        shown=none ? "—" : "≈ "+shown;
      }
      if (title==null || amount==null || !(shared?labels[i]:month+" "+labels[i]).contentEquals(title.getText())
          || !shown.contentEquals(amount.getText())) throw new AssertionError("summary field "+i);
      for (android.widget.TextView t : new android.widget.TextView[]{title,amount}) {
        android.text.Layout l=t.getLayout();
        if(l==null||l.getLineCount()==0||l.getLineEnd(l.getLineCount()-1)!=t.length()
            || l.getLineBottom(l.getLineCount()-1)>t.getHeight()+1)
          throw new AssertionError("summary text clipped: "+t.getTag());
        for(int row=0;row<l.getLineCount();row++)
          if(l.getEllipsisCount(row)!=0 || l.getLineMax(row)>t.getWidth()+1)
            throw new AssertionError("summary ellipsis/width: "+t.getTag());
      }
    }
  }
  static String check(MainActivity a) {
    View dock=a.dock, plus=a.addEntry;
    if (!dock.isShown() || !plus.isShown() || a.selecting || a.imeVisible)
      throw new AssertionError("Main Dock must be visible and at rest");
    int[] p=new int[2], q=new int[2], r=new int[2];
    dock.getLocationOnScreen(p); plus.getLocationOnScreen(q); a.app.getLocationOnScreen(r);
    int safe=0;
    if(Build.VERSION.SDK_INT>=30) {
      WindowInsets insets=a.root.getRootWindowInsets();
      if (insets==null) throw new AssertionError("No actual window insets yet");
      safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()
          |WindowInsets.Type.mandatorySystemGestures()).bottom;
    }
    int bottom=r[1]+a.app.getHeight();
    int clear=bottom - (p[1]+Math.round(a.dock.rail.bottom));
    int plusClear=bottom - (q[1]+plus.getHeight());
    int expected=Math.max(safe,a.dp(Ui.S4));
    if(Math.abs(clear-expected)>1 || Math.abs(plusClear-expected)>1) {
      throw new AssertionError("dock/fab clearance px="+clear+"/"+plusClear+" expected "+expected);
    }
    for(int i=0;i<4;i++){
      View v=a.dock.getChildAt(i);
      if(!v.isClickable() || v.getContentDescription()==null || v.getHeight()<a.dp(Ui.HIT)
          || (a.layout.master>=plus.getWidth()+a.dp(Ui.S8)+2*a.dp(Art.Dock.RAIL_SIDE)+4*a.dp(Ui.HIT)
              && v.getWidth()<a.dp(Ui.HIT))) throw new AssertionError("dock tab target "+i);
    }
    int reserved=a.scroll.getPaddingBottom();
    if(reserved<expected+dock.getHeight()) throw new AssertionError("last-row scroll reserve "+reserved);
    return "Dock clearance "+clear+" px, add "+plusClear+" px, system inset "+safe
        +" px, scroll reserve "+reserved+" px; four click targets verified";
  }
}
