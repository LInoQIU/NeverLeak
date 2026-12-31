package app.neverleak.android;
import android.graphics.Rect;import android.view.*;import android.view.accessibility.AccessibilityNodeInfo;import java.util.*;import static app.neverleak.android.Core.*;
/** Active window accessibility tree, actual accessibility click, keyboard navigation and privacy. Dedicated QA only. */
final class Build54AccessCases {
  static AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){
    if(n==null)return null;CharSequence c=n.getContentDescription(),t=n.getText();if(label.contentEquals(c==null?"":c)||label.contentEquals(t==null?"":t))return n;
    for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo hit=find(n.getChild(i),label);if(hit!=null)return hit;}return null;
  }
  static boolean contains(AccessibilityNodeInfo n,String label){
    if(n==null)return false;if(String.valueOf(n.getContentDescription()).contains(label)||String.valueOf(n.getText()).contains(label))return true;
    for(int i=0;i<n.getChildCount();i++)if(contains(n.getChild(i),label))return true;return false;
  }
  static void go(Build50Smoke t)throws Exception{
    MainActivity a=t.a;if(!t.disposable54||!"app.neverleak.android.alpha".equals(t.getTargetContext().getPackageName()))throw new IllegalStateException("disposable54 only");
    t.ui(()->{t.check(a.byId.isEmpty()&&a.data.optInt("rowCount")==0);FxRates.enable(a,false);});
    t.ui(()->a.save(t.account("qa54acc","QA accessibility",2,"824.36"),"",null));t.await("account is ready",()->!a.saving&&a.data.optLong("total")==82436&&a.addEntry.isShown());
    t.getUiAutomation().waitForIdle(200,5000);AccessibilityNodeInfo add=find(t.getUiAutomation().getRootInActiveWindow(),Lang.t("记一笔"));t.check(add!=null&&add.isClickable()&&add.isEnabled());
    Rect rect=new Rect();add.getBoundsInScreen(rect);t.check(rect.width()>=a.dp(48)&&rect.height()>=a.dp(48));t.check(add.performAction(AccessibilityNodeInfo.ACTION_CLICK));
    t.await("editor opened by accessibility action",()->a.sheet!=null&&t.find(t.top(),Lang.t("完成"))!=null);
    t.getUiAutomation().waitForIdle(200,5000);AccessibilityNodeInfo done=find(t.getUiAutomation().getRootInActiveWindow(),Lang.t("完成"));t.check(done!=null&&done.isEnabled()&&done.isClickable());done.getBoundsInScreen(rect);t.check(rect.height()>=a.dp(48));
    t.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);t.await("Back returns from blank entry without writing",()->a.sheet==null&&a.data.optInt("rowCount")==0);
    t.getUiAutomation().waitForIdle(200,5000);t.check(contains(t.getUiAutomation().getRootInActiveWindow(),"824.36"));
    t.ui(()->a.save(obj("op","hide"),"",null));t.await("privacy applied",()->a.hidden&&!a.saving);t.getUiAutomation().waitForIdle(200,5000);
    AccessibilityNodeInfo hidden=t.getUiAutomation().getRootInActiveWindow();t.check(hidden!=null&&!contains(hidden,"824.36"));
    t.ui(()->a.save(obj("op","hide"),"",null));t.await("privacy restored",()->!a.hidden&&!a.saving);
  }
}

