package cn.xiaoyu.ledger;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

// Instrument only the separate preview, on an empty disposable emulator.
public final class EntrySmoke extends Instrumentation {
  MainActivity a;
  Forms.Editor editor;
  String stage;
  boolean wide, device;
  public void onCreate(Bundle args) { super.onCreate(args); device=args!=null && "device".equals(args.getString("suite")); wide=args!=null && "wide".equals(args.getString("suite")); start(); }
  void ui(Runnable r) throws Exception {
    FutureTask<Void> task = new FutureTask<>(r, null);
    runOnMainSync(task);
    task.get(30, TimeUnit.SECONDS);
  }
  void await(String label, BooleanSupplier condition) throws Exception {
    stage = label;
    android.util.Log.i("EntrySmoke", label);
    long until = SystemClock.uptimeMillis() + 60000;
    boolean[] yes = {false};
    while (!yes[0]) {
      SystemClock.sleep(200);
      ui(() -> yes[0] = condition.getAsBoolean());
      if (SystemClock.uptimeMillis() > until) throw new AssertionError(label);
    }
  }
  View find(View v, String text) {
    if (v instanceof TextView && text.contentEquals(((TextView)v).getText())) return v;
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup)v;
      for (int i = 0; i < g.getChildCount(); i++) {
        View hit = find(g.getChildAt(i), text);
        if (hit != null) return hit;
      }
    }
    return null;
  }
  EditText input(View v) {
    if (v instanceof EditText) return (EditText)v;
    if (v instanceof ViewGroup) {
      ViewGroup g=(ViewGroup)v;
      for (int i=0;i<g.getChildCount();i++) {
        EditText field=input(g.getChildAt(i));
        if (field!=null) return field;
      }
    }
    return null;
  }
  View top() {
    Dialog panel = a.picker != null ? a.picker : a.sheet;
    return panel == null ? a.root : panel.getWindow().getDecorView();
  }
  View button(String text) { return buttonFrom(top(), text); }
  View buttonFrom(View root, String text) {
    View v = find(root, text);
    while (v != null && !v.isClickable()) v = v.getParent() instanceof View ? (View)v.getParent() : null;
    return v;
  }
  void tap(String text) throws Exception {
    await(text, () -> button(text) != null);
    ui(() -> { if (!button(text).performClick()) throw new AssertionError(text); });
  }
  void check(boolean b) { if(!b) throw new AssertionError(stage); }
  void shot(String name) throws Exception {
    SystemClock.sleep(1100);
    android.graphics.Bitmap bitmap = getUiAutomation().takeScreenshot();
    if (bitmap != null) sendBitmap(name,bitmap);
  }
  void sendBitmap(String name, android.graphics.Bitmap bitmap) throws Exception {
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
    bitmap.recycle();
    byte[] bytes = out.toByteArray();
    for (int i = 0; i < bytes.length; i += 16384) {
      Bundle part = new Bundle();
      part.putString("chunk", name + " " + android.util.Base64.encodeToString(
          bytes, i, Math.min(bytes.length-i, 16384), android.util.Base64.NO_WRAP));
      sendStatus(1, part);
    }
  }
  void window(int w, int h) throws Exception {
    ui(() -> a.app.setLayoutParams(new FrameLayout.LayoutParams(a.dp(w),a.dp(h))));
    await("layout "+w+"x"+h, () -> a.safeWidth==w && a.safeHeight==h
        && !a.app.isLayoutRequested() && a.scroll.getWidth()==a.layout.master
        && (!a.dual() || a.reader.getWidth()==a.layout.detail));
    ui(() -> {
      // Android doesn't reposition GONE controls. Check the actual visible bottom bar.
      if (a.selecting) {
        check(a.addEntry.getVisibility()==View.GONE && a.dock.getVisibility()==View.GONE);
        check(a.batchBar.getVisibility()==View.VISIBLE && a.batchBar.getRight()<=a.scroll.getRight()
            && a.batchBar.getLeft()>=a.scroll.getLeft());
      } else {
        check(a.addEntry.getVisibility()==View.VISIBLE && a.addEntry.getRight()<=a.scroll.getRight());
        check(a.dock.getVisibility()==View.VISIBLE && a.dock.getLeft()>=a.scroll.getLeft());
      }
      if (a.dual()) check(a.scroll.getRight()<=a.reader.getLeft());
      else check(a.reader.getVisibility()==View.GONE);
    });
  }

  // Draw actual app views at the chosen client size, without system bars or other apps.
  void capture(String name) throws Exception {
    android.graphics.Bitmap[] out = new android.graphics.Bitmap[1];
    ui(() -> {
      out[0] = android.graphics.Bitmap.createBitmap(a.app.getWidth(), a.app.getHeight(),
          android.graphics.Bitmap.Config.ARGB_8888);
      a.app.draw(new android.graphics.Canvas(out[0]));
    });
    sendBitmap(name,out[0]);
  }

  void wideChecks() throws Exception {
    ui(() -> { a.reduce=true; a.refresh(false); });
    String[] names={"早餐","地铁","周末午餐","电影票","家庭聚餐","公交","水果","咖啡","书店","晚餐","茶饮","出租车","超市采购","工资到账"};
    String[] groups={"餐饮","交通","餐饮","娱乐","餐饮","交通","购物","餐饮","学习","餐饮","餐饮","交通","购物","工资"};
    for (int i=0;i<names.length;i++) {
      int n=i;
      ui(() -> a.save(Core.obj("op","row","id","r"+n,"a",n==13?"test1":"test0",
          "b","","day",a.day.toString(),"kind",n==13?"in":"out","cat",groups[n],
          "amount",n==13?"3250000":n==4?"107654321.75":Integer.toString(11+n*3),"note",names[n]),"",null));
      await("insert "+n, () -> !a.saving && a.data.optInt("rowCount")==n+1);
    }
    window(320,740);
    ui(() -> {
      check(a.data.optJSONArray("rows").length()==14);
      check(find(a.body,"早餐")==null && find(a.body,"周末午餐")!=null);
      check(button(a.month.toString().replace('-', '.')).getPaddingLeft()>=a.dp(8));
      check(button(a.month.toString().replace('-', '.')).getHeight()>=a.dp(48));
      TextView value=(TextView)find(a.body,a.cash(a.data.optLong("surplus")));
      check(value!=null && value.getLayout().getEllipsisCount(0)==0);
    });
    capture("narrow");
    window(393,852);
    capture("phone");
    window(720,794);
    ui(() -> check(find(a.right,"早餐")!=null));
    capture("home");
    tap(a.month.toString().replace('-', '.'));
    await("date button", () -> find(top(),"选择月份")!=null);
    ui(() -> a.dismiss());
    tap("设置预算");
    await("budget button", () -> find(top(),"保存预算")!=null);
    ui(() -> a.dismiss());
    ui(() -> a.go(1));
    await("list", () -> find(a.right,"复制到今天")!=null && a.detail.selectedView!=null);
    await("controls", () -> !a.app.isLayoutRequested() && a.detail.selectedView.getWidth()>0);
    ui(() -> {
      check(button("多选").getPaddingLeft()>=a.dp(10));
      check(button("编辑").getPaddingRight()>=a.dp(10));
    });
    capture("controls");
    tap("多选");
    await("batch button", () -> a.selecting);
    ui(() -> a.endBatch());
    tap("周末午餐");
    await("detail", () -> a.detail.entryId.equals("r2") && find(a.right,"周末午餐")!=null && a.sheet==null);
    ui(() -> {
      check(find(a.right,"咖啡")!=null);
      check(buttonFrom(a.right,"咖啡").performClick());
      check(a.detail.entryId.equals("r7"));
      check(buttonFrom(a.right,"周末午餐").performClick());
      check(a.detail.entryId.equals("r2"));
      a.scroll.scrollTo(0,99999);
    });
    await("selected", () -> a.detail.selectedView.getWidth()>0 && a.right.getHeight()>0 && !a.right.isLayoutRequested());
    capture("ledger");
    window(599,780);
    ui(() -> check(!a.dual() && a.detail.entryId.equals("r2")));
    window(600,780);
    ui(() -> check(a.dual() && find(a.right,"周末午餐")!=null));
    capture("threshold");
    window(790,338);
    ui(() -> { a.scroll.scrollTo(0, a.dp(200)); a.reader.scrollTo(0,99999); });
    ui(() -> check(a.scroll.getScrollY()==a.dp(200) && a.reader.getScrollY()>0));
    capture("landscape");
    ui(() -> a.beginBatch("r2"));
    window(360,760);
    window(720,794);
    ui(() -> check(a.selecting && a.selectedCount()==1 && find(a.right,"周末午餐")!=null));
    ui(() -> { a.endBatch(); a.setHinge(a.dp(346),a.dp(370)); });
    await("hinge", () -> a.reader.getLeft()==a.dp(370));
    ui(() -> check(a.scroll.getRight()<=a.dp(346) && a.addEntry.getRight()<a.dp(346)));
    capture("hinge");
    ui(() -> { a.setHinge(0,0); a.go(3); });
    await("accounts", () -> find(a.body,"日常钱包")!=null && find(a.right,"用此账户记账")!=null);
    tap("储蓄卡");
    tap("日常钱包");
    await("wallet", () -> find(a.right,"周末午餐")!=null);
    ui(() -> check(find(a.right,"工资到账")==null));
    window(1080,740);
    await("tablet", () -> find(a.right,"周末午餐")!=null);
    await("tablet layout", () -> !a.reader.isLayoutRequested() && a.right.getHeight()>a.reader.getHeight());
    capture("tablet");
    ui(() -> { a.scroll.scrollTo(0,99999); a.reader.scrollTo(0,0); });
    ui(() -> check(a.scroll.getScrollY()>0 && a.reader.getScrollY()==0));
    ui(() -> a.reader.scrollTo(0,99999));
    ui(() -> check(a.scroll.getScrollY()>0 && a.reader.getScrollY()>0));
    ui(() -> a.go(2));
    await("reports", () -> find(a.right,"点分类看明细")!=null);
    window(840,1000);
    capture("stats");
    ui(() -> a.list("test0", "out", "", true));
    await("filter", () -> a.page==1 && find(a.body,"13 笔流水")!=null);
    tap("周末午餐");
    tap("编辑");
    await("edit", () -> a.sheet!=null && find(top(),"周末午餐")!=null);
    ui(() -> ((EditText)find(top(),"周末午餐")).setText("保留草稿"));
    window(365,795);
    window(720,794);
    ui(() -> {
      check(a.all && a.filter.equals("test0") && a.kind.equals("out"));
      check(find(top(),"保留草稿")!=null);
      a.dismiss();
      a.save(Core.obj("op","hide"),"",null);
    });
    await("privacy", () -> a.hidden && find(a.right,"¥ ••••")!=null);
    ui(() -> check(a.data.optInt("rowCount")==14));
  }

  void displaySize(String size) throws Exception {
    try (java.io.InputStream command = new ParcelFileDescriptor.AutoCloseInputStream(
        getUiAutomation().executeShellCommand("wm size " + size))) {
      while (command.read() != -1) {}
    }
  }

  // Opt in only on a dedicated 720x1560 emulator with 320 dpi.
  void deviceChecks() throws Exception {
    ui(() -> {
      check("goldfish".equals(Build.HARDWARE) || "ranchu".equals(Build.HARDWARE));
      check(a.safeWidth==360 && a.den==2 && a.accounts.length()==2 && a.data.optInt("rowCount")==14);
      a.reduce=false;
      a.list("test0", "out", "", true);
    });
    await("initial list", () -> find(a.body,"13 笔流水")!=null);
    try {
      displaySize("1440x1588");
      await("open", () -> a.dual() && a.safeWidth==720 && a.reader.getWidth()>0);
      await("finish transition", () -> a.reader.getAlpha()==1f && a.reader.getTranslationX()==0f
          && a.scroll.getTranslationX()==0f && (!a.motion() || a.paneMotion!=null));
      tap("周末午餐");
      await("active", () -> find(a.right,"周末午餐")!=null);
      tap("编辑");
      await("editor", () -> a.sheet!=null && find(top(),"周末午餐")!=null);
      ui(() -> ((EditText)find(top(),"周末午餐")).setText("折回外屏"));
      displaySize("reset");
      await("fold", () -> !a.dual() && a.safeWidth==360 && a.sheet!=null && a.sheet.isShowing());
      ui(() -> {
        check(find(top(),"折回外屏")!=null && a.all && a.filter.equals("test0"));
        a.dismiss();
      });
      displaySize("1440x1588");
      await("unfold", () -> a.dual() && find(a.right,"周末午餐")!=null);
      ui(() -> check(a.detail.entryId.equals("r2") && a.data.optInt("matches")==13 && a.all));
    } finally {
      displaySize("reset");
    }
  }

  public void onStart() {
    Bundle result = new Bundle();
    try {
      check(getTargetContext().getPackageName().equals("cn.xiaoyu.ledger.preview34"));
      a = (MainActivity)startActivitySync(new Intent(getTargetContext(), MainActivity.class)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      await("loaded", () -> a.data != null && a.loaded && !a.saving);
      if (device) {
        deviceChecks();
        result.putString("result","PASS");
        finish(Activity.RESULT_OK,result);
        return;
      }
      ui(() -> check(a.accounts.length() == 0 && a.data.optInt("rowCount")==0));
      for (int i=0; i<2; i++) {
        int n=i;
        ui(() -> a.save(Core.obj("op","account","id","test"+n,"name",n==0?"日常钱包":"储蓄卡",
            "amount",n==0?"3600":"2000","day",a.day.toString(),"style",n), "", null));
        await("account "+i, () -> !a.saving && a.accounts.length()==n+1);
      }
      if (wide) {
        wideChecks();
        result.putString("result","PASS");
        finish(Activity.RESULT_OK,result);
        return;
      }
      ui(() -> { a.reduce=true; editor=a.new Editor(null,"test0",false);editor.show(); });
      await("fresh", () -> find(top(),"未选择")!=null && editor.cat.isEmpty());
      ui(() -> {
        check(button("细分分类")!=null);
        editor.amount.setText("36.50");
        editor.noteField.setText("周末午餐");
      });
      shot("entry");
      tap("餐饮");
      await("meal", () -> find(top(),"早餐")!=null);
      shot("meal");
      tap("午餐"); tap("完成");
      ui(() -> check(editor.cat.equals("餐饮·午餐") && button("午餐")==null));
      tap("居家");
      await("house", () -> find(top(),"买房")!=null);
      shot("house");
      ui(() -> a.closePicker());
      ui(() -> check(editor.cat.equals("餐饮·午餐")));
      tap("收入");
      ui(() -> check(editor.cat.isEmpty()));
      tap("转账");
      ui(() -> check(editor.cat.equals("转账") && !editor.from.equals(editor.to)));
      tap("支出");
      ui(() -> check(editor.cat.equals("餐饮·午餐") && editor.noteField.getText().toString().equals("周末午餐")));
      shot("chosen");
      tap("保存这笔账");
      await("save", () -> !a.saving && a.data.optInt("rowCount")==1);
      ui(() -> a.list("", "", "", false));
      await("history", () -> find(top(),"1 笔流水")!=null);
      ui(() -> { if (a.toast != null) a.toast.cancel(); a.monthPicker(); });
      shot("period");
      tap("全部日期");
      await("all dates", () -> a.all && find(top(),"全部日期")!=null);
      ui(() -> { a.query="吃饭"; a.refresh(false); });
      await("related", () -> a.data.optInt("related")==1);
      shot("history");
      tap("仅看原文");
      await("literal", () -> a.literal && a.data.optInt("matches")==0);
      tap("开启关联");
      await("reset", () -> a.data.optInt("matches")==1);
      tap("类型与分类");
      tap("居家");
      await("search", () -> a.picker!=null && input(top())!=null);
      ui(() -> input(top()).setText("maifnag"));
      await("fuzzy", () -> find(top(),"买房")!=null);
      shot("search");
      tap("买房"); tap("完成");
      await("filter", () -> a.category.equals("居家·买房") && a.data.optInt("matches")==0);
      ui(() -> { editor=a.new Editor(null,"test0",false);editor.show();check(editor.cat.isEmpty()); });
      tap("保存这笔账");
      await("required", () -> a.picker!=null && !a.saving && a.data.optInt("rowCount")==1);
      result.putString("result","PASS");
      finish(Activity.RESULT_OK,result);
    } catch(Throwable t) {
      android.util.Log.e("EntrySmoke","Stage "+stage,t);
      result.putString("failure",stage+" "+t);
      finish(Activity.RESULT_CANCELED,result);
    }
  }
}
