package app.neverleak.android;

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
  String suite;
  boolean wide, device, order, profile, library;
  public void onCreate(Bundle args) { super.onCreate(args); suite=args==null?"":args.getString("suite",""); library=args!=null && "library".equals(args.getString("suite")); profile=args!=null && "profile".equals(args.getString("suite")); order=args!=null && "order".equals(args.getString("suite")); device=args!=null && "device".equals(args.getString("suite")); wide=args!=null && "wide".equals(args.getString("suite")); start(); }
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
    // On gesture navigation the compact account list can fit without scrolling.
    // Verify its last action clears the dock, then force overflow in both panes.
    ui(() -> {
      a.scroll.scrollTo(0,99999);
      View last = buttonFrom(a.body,"安全与偏好");
      android.graphics.Rect r = new android.graphics.Rect();
      last.getDrawingRect(r);
      a.scroll.offsetDescendantRectToMyCoords(last, r);
      check(r.bottom - a.scroll.getScrollY() <= a.scroll.getHeight() - a.scroll.getPaddingBottom());
      check(!a.scroll.canScrollVertically(1));
    });
    window(1080,540);
    await("two scrollable panes", () -> find(a.right,"周末午餐")!=null &&
        !a.reader.isLayoutRequested() && a.right.getHeight()>a.reader.getHeight());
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

  private void send(long down, int what, int x, int y) {
    MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), what, x, y, 0);
    event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
    try { check(getUiAutomation().injectInputEvent(event, true)); }
    finally { event.recycle(); }
  }

  // Run only on a disposable portrait phone with an empty preview.
  void orderChecks() throws Exception {
    for (int i=2; i<34; i++) {
      int n=i;
      ui(() -> a.save(Core.obj("op","account","id","test"+n,"name","账户"+n,
          "amount","0","day",a.day.toString(),"style",n%8), "", null));
      await("account "+n, () -> !a.saving && a.accounts.length()==n+1);
    }
    ui(() -> { a.reduce=true; a.go(3); });
    await("account list", () -> a.order.rows.size()==32 && a.order.rows.get(31).getHeight()>0);
    int[] pos=new int[2], edge=new int[2];
    String[] source=new String[1];
    ui(() -> {
      source[0]=a.accounts.optJSONObject(31).optString("id");
      View last=a.order.rows.get(31);
      last.getLocationOnScreen(pos);
      a.scroll.getLocationOnScreen(edge);
      edge[1]+=a.scroll.getHeight()-a.scroll.getPaddingBottom()-a.dp(10);
      a.scroll.scrollBy(0,pos[1]+last.getHeight()-edge[1]+a.dp(50));
    });
    waitForIdleSync();
    ui(() -> {
      View last=a.order.rows.get(31);
      last.getLocationOnScreen(pos);
      pos[0]+=last.getWidth()/2;
      pos[1]+=last.getHeight()/2;
    });
    long start=SystemClock.uptimeMillis();
    send(start, MotionEvent.ACTION_DOWN,pos[0],pos[1]);
    SystemClock.sleep(ViewConfiguration.getLongPressTimeout()+300);
    send(start, MotionEvent.ACTION_MOVE,pos[0],edge[1]);
    await("next page", () -> a.accountOffset==32 && a.order.rows.get(1).getHeight()>0);
    ui(() -> {
      View dest=a.order.rows.get(1);
      dest.getLocationOnScreen(pos);
      pos[0]+=dest.getWidth()/2;
      pos[1]+=dest.getHeight()/2;
    });
    send(start, MotionEvent.ACTION_MOVE,pos[0],pos[1]);
    SystemClock.sleep(180);
    send(start, MotionEvent.ACTION_UP,pos[0],pos[1]);
    await("drop", () -> a.accounts.optJSONObject(33).optString("id").equals(source[0]));
    ui(() -> a.refresh(false));
    waitForIdleSync();
    ui(() -> {
      check(a.new Editor(null,"",false).sortedIds().get(33).equals(source[0]));
      a.tools.settings();
    });
    tap("启动页面");
    tap("直接记账");
    ui(() -> check(a.tools.startPage()==4));
    // Instrumentation exits abruptly. Flush pending apply() writes before testing a cold start.
    check(Vault.prefs(a).edit().commit());
  }

  void profileChecks() throws Exception {
    ui(() -> { a.reduce=true; a.go(3); });
    await("wallet ready", () -> a.previous==3 && a.order.rows.size()==2);
    String[] ids=new String[2];
    ui(() -> {
      ids[0]=a.accounts.optJSONObject(0).optString("id");
      ids[1]=a.accounts.optJSONObject(1).optString("id");
      a.details(a.byId.get(ids[1]));
    });
    tap("账户偏好");
    tap("置顶"); tap("默认付款");
    ui(() -> input(top()).setText("0826"));
    tap("保存偏好");
    await("pinned", () -> a.sheet==null && a.accounts.optJSONObject(0).optString("id").equals(ids[1]));
    ui(() -> {
      check(a.name(ids[1]).contains("0826"));
      check(a.new Editor(null,"",false).from.equals(ids[1]));
      a.transaction(null,ids[0],false);
    });
    tap("餐饮"); tap("8"); tap("完成");
    await("saved", () -> a.data.optLong("total")==559200 && button("撤销")!=null);
    tap("撤销");
    await("undo", () -> a.data.optLong("total")==560000 && a.data.optInt("rowCount")==0);
    ui(() -> {
      check(a.new Editor(null,"",false).from.equals(ids[1]));
      a.details(a.byId.get(ids[1]));
    });
    tap("账户偏好"); tap("归档账户"); tap("确认归档");
    await("archived", () -> a.activeCount==1 && a.order.rows.size()==1);
    ui(() -> {
      check(a.data.optLong("total")==560000 && a.byId.size()==2);
      check(a.new Editor(null,"",false).sortedIds().equals(java.util.Collections.singletonList(ids[0])));
      a.details(a.byId.get(ids[1]));
    });
    tap("恢复账户");
    await("restored", () -> a.activeCount==2 && a.order.rows.size()==2);
    ui(() -> {
      check(a.data.optLong("total")==560000 && a.name(ids[1]).contains("0826"));
      a.transaction(null,ids[1],false);
    });
    tap("交通"); tap("3"); tap("完成");
    await("expense", () -> a.data.optLong("total")==559700);
    ui(() -> a.details(a.byId.get(ids[1])));
    tap("账户偏好"); tap("归档账户"); tap("确认归档");
    await("kept balance", () -> a.activeCount==1 && a.data.optLong("total")==559700);
    ui(() -> a.list(ids[1],"","",true));
    await("archived history", () -> a.previous==1 && a.data.optInt("matches")==1);
    ui(() -> {
      check(!a.new Editor(null,"",false).from.equals(ids[1]));
      check(a.new Editor(a.data.optJSONArray("rows").optJSONObject(0),"",false).from.equals(ids[1]));
      a.save(Core.obj("op","hide"),"",null);
    });
    await("mask tail", () -> a.hidden && !a.name(ids[1]).contains("0826"));
    ui(() -> a.save(Core.obj("op","hide"),"",null));
    await("unmask", () -> !a.hidden);
    ui(() -> a.go(3));
    await("list after archive", () -> a.previous==3 && a.order.rows.size()==1);
    ui(() -> a.details(a.byId.get(ids[0])));
    tap("账户偏好"); tap("归档账户"); tap("确认归档");
    await("all archived", () -> a.activeCount==0 && a.order.rows.isEmpty());
    tap("已归档账户  ·  2");
    await("archive chooser", () -> a.picker!=null && find(top(),a.name(ids[1]))!=null);
  }

  View described(View v, String desc) {
    if (desc.equals(v.getContentDescription())) return v;
    if (v instanceof ViewGroup) {
      ViewGroup group = (ViewGroup)v;
      for (int i=0; i<group.getChildCount(); i++) {
        View child = described(group.getChildAt(i), desc);
        if (child != null) return child;
      }
    }
    return null;
  }

  void action(String desc) throws Exception {
    await(desc, () -> described(top(),desc) != null);
    ui(() -> check(described(top(),desc).performClick()));
  }

  void libraryChecks() throws Exception {
    ui(() -> {
      a.reduce=true;
      editor=a.new Editor(null,"test0",false);
      editor.show();
      editor.press("8");
      editor.noteField.setText("合成样例");
    });
    action("新建大类");
    ui(() -> input(top()).setText("宠物"));
    action("图标 健康");
    action("紫");
    shot("category-edit");
    tap("创建分类");
    await("inline root", () -> !a.saving && a.picker==null && editor.cat.startsWith("@"));
    String root=editor.cat;
    action("新建细分");
    ui(() -> {
      check(find(top(),"图标与颜色")==null && described(top(),"紫")==null);
      input(top()).setText("猫粮");
    });
    tap("创建分类");
    await("inline child", () -> a.picker==null && editor.cat.contains("·") && button("猫粮")!=null);
    String cat=editor.cat;
    ui(() -> {
      check(a.library.title("out",cat).equals("宠物·猫粮"));
      check(a.library.glyph("out",cat).equals("健康") && a.colorFor("out",cat)==Ui.PURPLE);
      check(editor.amount.getText().toString().equals("8") && editor.from.equals("test0"));
      check(editor.noteField.getText().toString().equals("合成样例"));
    });
    shot("category-entry");
    tap("完成");
    await("custom expense", () -> a.sheet==null && a.data.optLong("exp")==800);
    ui(() -> a.tools.settings());
    tap("分类管理");
    await("management", () -> button("宠物")!=null);
    shot("category-library");
    int[] from = new int[2], to = new int[2];
    ui(() -> {
      find(top(), "餐饮").getLocationOnScreen(from);
      find(top(), "交通").getLocationOnScreen(to);
      from[0]+=a.dp(20);
      from[1]+=a.dp(24);
      to[1]+=a.dp(24);
    });
    long down=SystemClock.uptimeMillis();
    send(down, MotionEvent.ACTION_DOWN, from[0],from[1]);
    SystemClock.sleep(ViewConfiguration.getLongPressTimeout()+350);
    send(down, MotionEvent.ACTION_MOVE, from[0],to[1]);
    SystemClock.sleep(300);
    send(down, MotionEvent.ACTION_UP, from[0],to[1]);
    await("category drag", () -> a.library.keys("out","",true).get(0).equals("交通"));
    tap("恢复默认排列");
    await("category reset", () -> a.library.keys("out","",true).get(0).equals("餐饮"));
    tap("宠物");
    ui(() -> input(top()).setText("毛孩子"));
    tap("保存分类");
    await("renamed", () -> a.picker==null && button("毛孩子")!=null);
    ui(() -> {
      check(a.library.title("out",cat).equals("毛孩子·猫粮"));
      check(a.data.optJSONArray("rows").optJSONObject(0).optString("cat").equals(cat));
      check(buttonFrom(button("毛孩子"),"隐藏").performClick());
    });
    await("hide root", () -> a.library.hidden("out",root) && button("恢复")!=null);
    ui(() -> check(!a.library.available("out", cat) && a.data.optLong("exp")==800));
    tap("恢复");
    await("unhide", () -> a.library.available("out", cat) && button("毛孩子")!=null);
    tap("简洁");
    ui(() -> { editor=a.new Editor(null,"test0",false); editor.show(); });
    tap("餐饮");
    ui(() -> { check(a.picker==null && button("早餐")==null); a.library.manage("out",""); });
    tap("精细");
    ui(() -> { editor=a.new Editor(null,"test0",false); editor.show(); });
    tap("毛孩子");
    tap("仅记毛孩子");
    ui(() -> { check(editor.cat.equals(root)); a.library.manage("out",""); });
    tap("标准");
    for (String answer : new String[]{"取消","确认合并"}) {
      tap("毛孩子"); tap("合并到其他分类"); tap("其他");
      await("preview", () -> button("确认合并")!=null);
      if (answer.equals("取消")) shot("category-merge");
      tap(answer);
      if (answer.equals("取消")) ui(() -> check(a.data.optJSONArray("rows").optJSONObject(0).optString("cat").equals(cat)));
    }
    await("merge", () -> a.library.hidden("out",root) && !a.saving);
    ui(() -> {
      String path = a.data.optJSONArray("rows").optJSONObject(0).optString("cat");
      check(a.library.title("out",path).equals("其他·猫粮"));
      check(a.data.optLong("exp")==800 && a.data.optInt("rowCount")==1);
      check(Vault.snapshots(a,"library-").size()==1 && Vault.snapshots(a,"merge-").size()==1);
    });
    byte[] previous=Vault.open(Vault.read(Vault.snapshots(a,"merge-").get(0)));
    ui(() -> a.save(Core.obj("op","apply","replace",true), previous, "", null));
    await("snapshot restored", () -> !a.saving && a.data.optJSONArray("rows").optJSONObject(0).optString("cat").equals(cat));
    ui(() -> check(a.data.optLong("exp")==800 && a.library.available("out",cat)
        && a.library.title("out",cat).equals("毛孩子·猫粮")));
  }

  public void onStart() {
    Bundle result = new Bundle();
    try {
      String target = getTargetContext().getPackageName();
      check(target.equals("app.neverleak.android.preview34") || target.equals("app.neverleak.android.alpha"));
      a = (MainActivity)startActivitySync(new Intent(getTargetContext(), MainActivity.class)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      await("loaded", () -> a.data != null && a.loaded && !a.saving);
      if (suite.equals("upgrade49")) {
        ui(() -> {
          JSONObject row=a.data.optJSONArray("rows").optJSONObject(0);
          check(a.accounts.length()==2 && a.data.optInt("rowCount")==1 && a.data.optLong("total")==558812);
          check(row.optString("cat").equals("餐饮·早餐、咖啡") && row.optString("id").equals("old48"));
          check(a.data.optLong("exp")==1188 && a.data.optLong("budget")==60000);
          a.library.manage("out","");
        });
        tap("餐饮");
        ui(() -> input(top()).setText("三餐"));
        tap("保存分类");
        await("rename after upgrade", () -> a.library.title("out","餐饮·早餐、咖啡").equals("三餐·早餐、咖啡"));
        ui(() -> check(a.data.optLong("total")==558812 && a.data.optLong("budget")==60000
            && a.data.optJSONArray("rows").optJSONObject(0).optString("id").equals("old48")));
        result.putString("result","PASS");
        finish(Activity.RESULT_OK,result);
        return;
      }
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
      if (suite.equals("seed48")) {
        ui(() -> a.save(Core.obj("op","row","id","old48","kind","out","a","test0",
            "day",a.day.toString(),"amount","11.88","cat","餐饮·早餐、咖啡"), "", null));
        await("seed row",() -> !a.saving && a.data.optLong("total")==558812);
        ui(() -> a.save(Core.obj("op","budget","id",a.month.toString(),"amount","600"), "", null));
        await("seed budget",() -> !a.saving && a.data.optLong("budget")==60000);
        result.putString("result","PASS");
        finish(Activity.RESULT_OK,result);
        return;
      }
      if (profile || library) {
        if (library) libraryChecks(); else profileChecks();
        result.putString("result","PASS");
        finish(Activity.RESULT_OK,result);
        return;
      }
      if (wide || order) {
        if (order) orderChecks(); else wideChecks();
        result.putString("result","PASS");
        finish(Activity.RESULT_OK,result);
        return;
      }
      ui(() -> { a.reduce=true; editor=a.new Editor(null,"test0",false);editor.show(); });
      await("fresh", () -> find(top(),"点选大类即可记账")!=null && editor.cat.isEmpty());
      ui(() -> {
        check(button("搜索分类")!=null);
        for (String key : new String[]{"3","6","+","0",".","5"}) editor.press(key);
        check(editor.preview.getText().toString().endsWith("36.50"));
        editor.noteField.setText("周末午餐");
      });
      shot("entry");
      tap("餐饮");
      await("meal", () -> find(top(),"早餐")!=null);
      shot("meal");
      ui(() -> check(a.picker==null && editor.cat.equals("餐饮")));
      tap("早餐"); tap("咖啡");
      ui(() -> check(Forms.detailsOf(editor.cat).size()==2));
      tap("咖啡"); tap("早餐");
      tap("更多 ›");
      await("parent", () -> button("仅记餐饮")!=null);
      tap("仅记餐饮");
      ui(() -> check(editor.cat.equals("餐饮")));
      tap("午餐");
      ui(() -> check(editor.cat.equals("餐饮·午餐") && button("午餐")!=null));
      tap("更多 ›");
      ui(() -> input(top()).setText("买房"));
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
      tap("完成");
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
      ui(() -> { editor=a.new Editor(null,"test0",false);editor.show();editor.amount.setText("2");check(editor.cat.isEmpty()); });
      tap("完成");
      await("required", () -> a.picker!=null && !a.saving && a.data.optInt("rowCount")==1);
      ui(() -> { a.closePicker(); a.dismiss(); a.go(0); });
      await("overview", () -> a.previous == 0);
      ui(() -> a.quickEntry("out",true));
      tap("餐饮"); tap("8"); tap("再记");
      await("again", () -> a.sheet!=null && !a.saving && a.data.optInt("rowCount")==2);
      ui(() -> check(a.data.optLong("exp")==4450 && a.data.optJSONArray("rows").optJSONObject(0)!=null));
      tap("交通"); tap("3"); tap("完成");
      await("parent saved", () -> a.sheet==null && a.data.optInt("rowCount")==3);
      ui(() -> a.go(2));
      await("daily average", () -> find(top(),"日均支出")!=null && a.data.optLong("exp")==4750);
      ui(() -> check(a.data.optInt("elapsedDays")==a.day.getDayOfMonth()));
      result.putString("result","PASS");
      finish(Activity.RESULT_OK,result);
    } catch(Throwable t) {
      android.util.Log.e("EntrySmoke","Stage "+stage,t);
      result.putString("failure",stage+" "+t);
      finish(Activity.RESULT_CANCELED,result);
    }
  }
}
