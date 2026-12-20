package cn.xiaoyu.ledger;

import static android.view.Gravity.*;
import static cn.xiaoyu.ledger.Core.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;

public final class MainActivity extends Forms {
  ScrollView scroll;
  Art.Dock dock;
  ImageView addEntry;
  LinearLayout departing;
  LinearLayout content;
  int previous = 0, accountOffset = 0;
  Tools tools;
 
  @Override
  void resumeBook() {
    super.resumeBook();
    tools.updates.onForeground();
  }
  QrSync codes;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    tools = new Tools(this);
    codes = new QrSync(this);
    FrameLayout scene = new FrameLayout(this);
    app.addView(scene, new FrameLayout.LayoutParams(W, W));
    scene.setBackgroundColor(BG);
    scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
    scroll.setFillViewport(true);
    scroll.setClipToPadding(false);
    scene.addView(scroll, new FrameLayout.LayoutParams(W, W, CENTER_HORIZONTAL));
    body = content = col();
    content.setGravity(CENTER);
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.island);
    add(content, logo, 64, 64);
    space(content, 14);
    add(content, txt("NeverLeak", 24, TEXT, true), H, H);
    scroll.addView(body, new FrameLayout.LayoutParams(W, H));
    dock = new Art.Dock(this, this::go);
    dock.setVisibility(View.GONE);
    app.addView(dock, new FrameLayout.LayoutParams(W, dp(62), BOTTOM | CENTER_HORIZONTAL));
    addEntry = icon("add", 48, Color.WHITE);
    addEntry.setContentDescription("记一笔");
    addEntry.setBackground(gradient(0xff45b5fc, 0xff198ee4, 28, 0x469ddaff));
    addEntry.setElevation(dp(2));
    pad(addEntry, 11, 11);
    act(addEntry, () -> go(4));
    addEntry.setVisibility(View.GONE);
    app.addView(addEntry, new FrameLayout.LayoutParams(dp(50), dp(50), BOTTOM | RIGHT));
    batchBar = row();
    batchBar.setBackground(box(PANEL, 99, EDGE));
    batchBar.setElevation(dp(5));
    batchBar.setBaselineAligned(false);
    batchBar.setVisibility(View.GONE);
    app.addView(batchBar, new FrameLayout.LayoutParams(W, dp(56)));
    hinge = new Hinge(this);
    app.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          if ((r - l) > 0 && (b - t) > 0) resize(r - l, b - t);
        });
  }

  Hinge hinge;

  @Override
  public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
    super.onRequestPermissionsResult(request, permissions, grants);
    if (request == QrSync.PERMISSION && grants.length > 0) {
      onceVisible(
          () -> {
            if (grants[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
              codes.startScan();
            else note("没有相机权限，仍可通过加密文件同步");
          });
    }
  }

  @Override
  public void onPause() {
    if (codes != null) codes.pause();
    super.onPause();
  }

  @Override
  public void onResume() {
    super.onResume();
    if (codes != null && !locked) codes.resume();
  }

  @Override
  public void onDestroy() {
    if (codes != null) codes.stop();
    super.onDestroy();
  }

  @Override
  protected void onStart() {
    super.onStart();
    hinge.start();
  }

  @Override
  public void onStop() {
    if (isLocked()) codes.stop();
    hinge.stop();
    super.onStop();
  }

  void setHinge(int x, int end) {
    if (end == hingeEnd && x == hingeStart) return;
    hingeStart = x;
    hingeEnd = end;
    if (app.getWidth() > 0) {
      screenW = 0;
      resize(app.getWidth(), app.getHeight());
    }
  }

  LinearLayout body, left, right;
  int screenW, screenH;
  float lastDensity;

  void resize(int w, int h) {
    if (w == screenW && h == screenH && den == lastDensity) return;
    screenW = w;
    screenH = h;
    lastDensity = den;
    int oldY = scroll.getScrollY();
    if (hingeEnd > 0 && (w - hingeEnd < dp(274) || hingeStart < dp(274))) hingeEnd = hingeStart = 0;
    safeWidth = Math.round(w / den);
    safeHeight = Math.round(h / den);
    FrameLayout.LayoutParams sheetSize = (FrameLayout.LayoutParams) scroll.getLayoutParams();
    sheetSize.width = Math.min(w, dp(dual() ? 1190 : 620));
    FrameLayout.LayoutParams bar = (FrameLayout.LayoutParams) dock.getLayoutParams();
    // Let the list draw behind the controls and scroll the final row clear of them.
    boolean separated = dual() && hingeEnd > 0;
    int span = separated ? hingeStart : w;
    FrameLayout.LayoutParams fab = (FrameLayout.LayoutParams) addEntry.getLayoutParams();
    fab.width = fab.height = dp(low() ? 46 : 54);
    int gap = dp(8);
    int width = Math.min(span - dp(20), dp(dual() ? 436 : 392));
    bar.width = Math.max(1, width - fab.width - gap);
    bar.height = dp(low() ? 50 : 62);
    bar.bottomMargin = dp(low() ? 2 : 7);
    bar.gravity = BOTTOM | LEFT;
    bar.leftMargin = (span - width) / 2;
    fab.gravity = BOTTOM | LEFT;
    fab.leftMargin = bar.leftMargin + bar.width + gap;
    fab.bottomMargin = bar.bottomMargin + (bar.height - fab.height) / 2;
    scroll.setPadding(0, 0, 0, bar.height + bar.bottomMargin + dp(4));
    scroll.setLayoutParams(sheetSize);
    FrameLayout.LayoutParams actions = new FrameLayout.LayoutParams(width, bar.height, BOTTOM | LEFT);
    actions.leftMargin = bar.leftMargin;
    actions.bottomMargin = bar.bottomMargin;
    // Equal insets on every side keep the endcaps concentric, including in landscape.
    int inset = low() ? 4 : 7;
    pad(batchBar, inset, inset);
    batchBar.setLayoutParams(actions);
    dock.setLayoutParams(bar);
    addEntry.setLayoutParams(fab);
    sizeSheet();
    if (loaded && data != null) {
      render(false);
      scroll.post(() -> scroll.scrollTo(0, oldY));
    }
  }

  @Override
  public void onConfigurationChanged(android.content.res.Configuration c) {
    super.onConfigurationChanged(c);
    app.post(() -> resize(app.getWidth(), app.getHeight()));
  }

  void split() {
    if (!dual()) return;
    LinearLayout panes = row();
    panes.setGravity(TOP);
    left = col();
    right = col();
    int margin = body.getPaddingLeft() + (screenW - scroll.getLayoutParams().width) / 2;
    if (hingeEnd > 0 && hingeStart - margin > dp(250) && screenW - hingeEnd - margin > dp(250)) {
      panes.addView(left, new LinearLayout.LayoutParams(hingeStart - margin - dp(12), H));
      panes.addView(
          new Space(this), new LinearLayout.LayoutParams(hingeEnd - hingeStart + dp(24), 1));
    } else {
      grow(panes, left, H);
      space(panes, widthDp() > 840 ? 38 : 26);
    }
    grow(panes, right, H);
    full(body, panes);
    content = left;
  }

  void nextPane() {
    if (dual()) content = right;
  }

  void primary() {
    if (dual()) content = left;
  }

  @Override
  void picked(int request, Intent i) {
    tools.picked(request, i);
  }

  @Override
  void recovery(String msg) {
    content.removeAllViews();
    pad(content, 24, 22);
    content.setGravity(CENTER);
    add(content, tile("safe", AMBER, 64), 64, 64);
    space(content, 18);
    add(content, txt("账本未能打开", 20, TEXT, true), H, H);
    hint(content, msg + "。已暂停写入，请勿卸载。可重试或从加密备份恢复。");
    space(content, 18);
    full(content, button("重新读取", true, this::openBook));
    space(content, 8);
    full(content, button("从文件恢复", false, () -> tools.pick(true)));
    space(content, 8);
    full(content, button("查看本机快照", false, tools::snapshots));
  }

  @Override
  void go(int target) {
    if (!loaded || data == null || saving) {
      dock.select(page);
      return;
    }
    if (selecting) return;
    if (target == 4) {
      transaction(null, "", false);
      return;
    }
    if (target == page) {
      scroll.smoothScrollTo(0, 0);
      return;
    }
    reset();
    accountOffset = 0;
    page = target;
    refresh(true);
  }

  @Override
  void render(boolean animate) {
    if (data == null) return;
    int dir = page < previous ? -1 : 1;
    boolean slide = animate && motion() && page != previous && body.getWidth() > 0;
    finishSlide();
    if (slide) {
      departing = body;
      int y = departing.getTop() - scroll.getScrollY();
      scroll.removeView(departing);
      departing.offsetTopAndBottom(y - departing.getTop());
      scroll.getOverlay().add(departing);
      body = col();
      scroll.scrollTo(0, 0);
      scroll.addView(body, new FrameLayout.LayoutParams(W, H));
    }
    previous = page;
    entering = animate && motion();
    if (selecting && (page != 1 || !scope.equals(scopeText()))) clearBatch();
    dock.setVisibility(selecting ? View.GONE : View.VISIBLE);
    addEntry.setVisibility(selecting ? View.GONE : View.VISIBLE);
    batchBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
    markers.clear();
    if (selecting) buildBatchBar();
    if (dock.selected != page) dock.select(page);
    content = body;
    left = right = null;
    body.removeAllViews();
    content.setGravity(TOP);
    int margin = dp(widthDp() < 345 ? 10 : widthDp() < 760 ? 13 : 25);
    content.setPadding(margin, dp(low() ? 3 : dual() ? 15 : 6), margin, dp(12));
    header();
    split();
    if (page == 0) home();
    else if (page == 1) history();
    else if (page == 2) reports();
    else wallet();
    scroll.scrollTo(0, 0);
    content = body;
    entering = false;
    if (slide) {
      float dx = dir * scroll.getWidth();
      body.setTranslationX(dx);
      LinearLayout exit = departing;
      android.view.animation.PathInterpolator easing =
          new android.view.animation.PathInterpolator(.18f, .79f, .22f, 1f);
      exit.animate()
          .translationX(-dx)
          .setDuration(300)
          .setInterpolator(easing)
          .withEndAction(
              () -> {
                if (departing == exit) {
                  scroll.getOverlay().remove(exit);
                  departing = null;
                }
              })
          .start();
      body.animate().translationX(0).setDuration(300).setInterpolator(easing).start();
    }

    if (budgetAlert) {
      if (data.optLong("budget") > 0 && data.optLong("exp") > data.optLong("budget"))
        note(month.getMonthValue() + " 月支出已超出预算");
      budgetAlert = false;
    }
  }

  void finishSlide() {
    if (departing != null) {
      departing.animate().cancel();
      scroll.getOverlay().remove(departing);
      departing = null;
    }
    body.animate().cancel();
    body.setTranslationX(0);
  }

  void header() {
    if (selecting) {
      LinearLayout top = row();
      grow(top, one("选择流水", 21, TEXT, true), 46);
      add(top, chip("取消", false, this::endBatch), 70, 40);
      full(content, top);
      return;
    }
    LinearLayout h = row();
    if (page == 0) {
      ImageView logo = new ImageView(this);
      logo.setImageResource(R.drawable.island);
      if (widthDp() >= 315) {
        add(h, logo, 33, 33);
        space(h, 9);
      }
      TextView word = number("NeverLeak", 21, TEXT);
      word.setLetterSpacing(-.038f);
      grow(h, word, 45);
    } else grow(h, one(new String[] {"", "流水", "统计", "账户"}[page], 21, TEXT, true), 48);
    {
      LinearLayout date = row();
      pad(date, widthDp() < 350 ? 7 : 11, 6);
      date.setBackground(box(PANEL, 20, 0));
      if (widthDp() >= 378 && getResources().getConfiguration().fontScale <= 1.15f) {
        add(date, icon("calendar", 15, SKY), 15, 15);
        space(date, 6);
      }
      String period = all ? "全部日期" : month.toString().replace('-', '.');
      date.setContentDescription("选择日期范围，当前" + period);
      add(date, number(period, 13, TEXT), 60, 24);
      space(date, 4);
      add(date, icon("down", 13, SUB), 13, 13);
      add(h, act(date, this::monthPicker), H, 42);
    }
    full(content, h);
    space(content, 9);
  }

  void section(String title, String action, Runnable fn) {
    if (content.getChildCount() != 0) space(content, 19);
    LinearLayout top = row();
    grow(top, txt(title, 17, TEXT, true), 36);
    if (fn != null) {
      LinearLayout l = row();
      add(l, txt(action, 13, SKY, true), H, H);
      space(l, 3);
      add(l, icon("right", 14, SKY), 14, 14);
      add(top, act(l, fn), H, 38);
    }
    full(content, top);
    space(content, 8);
  }

  void hero() {
    Art.Sea sea = new Art.Sea(this);
    LinearLayout top = row();
    add(top, txt("当前总余额", 14, 0xffd3daf3, true), H, H);
    space(top, 2);
    ImageView hide = icon(hidden ? "hidden" : "eye", 34, 0xffdce5ff);
    hide.setContentDescription(hidden ? "显示金额" : "隐藏金额");
    pad(hide, 8, 8);
    add(top, act(hide, () -> save(obj("op", "hide"), "", null)), 34, 34);
    grow(top, new Space(this), 1);
    TextView currency = txt("CNY", 11, 0xffe7edff, true);
    currency.setLetterSpacing(.12f);
    currency.setBackground(box(0x26b2cbff, 9, 0x50bdd9ff));
    pad(currency, 9, 4);
    add(top, currency, H, H);
    full(sea, top);
    long total = data.optLong("total");
    String str = "¥ " + cash(total);
    TextView balance = number(str, paneWidth() < 320 ? 35 : paneWidth() >= 440 ? 48 : 41, TEXT);
    SpannableString text = new SpannableString(str);
    text.setSpan(new RelativeSizeSpan(.65f), 0, 1, 0);
    text.setSpan(new ForegroundColorSpan(0xffc4d6ff), 0, 1, 0);
    if (str.contains("."))
      text.setSpan(new RelativeSizeSpan(.68f), str.indexOf('.'), str.length(), 0);
    balance.setText(text);
    add(sea, balance, W, 54);
    if (accounts.length() == 0) {
      space(sea, 7);
      LinearLayout c = row();
      pad(c, 12, 7);
      c.setBackground(gradient(0xffcddcff, 0xff95afff, 14, 0xffdeecff));
      add(c, icon("add", 16, 0xff101629), 16, 16);
      space(c, 5);
      add(c, txt("添加第一个账户", 13, 0xff101629, true), H, H);
      add(sea, act(c, () -> account(null)), H, 38);
    } else {
      boolean transfer = page == 3 && accounts.length() >= 2;
      String title = page == 3 ? (transfer ? "账户间转账" : "添加账户") : accounts.length() + " 个账户";
      LinearLayout sub = row();
      if (transfer) {
        add(sub, icon("转账", 16, 0xffb0c6ff), 16, 16);
        space(sub, 6);
      }
      add(sub, txt(title, 13, 0xffb0c6ff, true), H, H);
      space(sub, 3);
      add(sub, icon("right", 15, 0xffb0c6ff), 15, 15);
      add(
          sea,
          act(
              sub,
              () -> {
                if (page != 3) go(3);
                else if (transfer) {
                  Editor move = new Editor(null, "", false);
                  move.type = "move";
                  move.cat = "转账";
                  move.show();
                } else account(null);
              }),
          H,
          34);
    }
    space(sea, dual() ? 23 : 12);
    divider(sea);
    space(sea, 14);
    summary(sea);
    full(content, sea);
  }

  void summary(LinearLayout host) {
    LinearLayout values = row();
    long[] sums = {data.optLong("exp"), data.optLong("inc"), data.optLong("surplus")};
    String[] labels = {"支出", "收入", "结余"};
    int[] colors = {0xffffb583, MINT, 0xff95afff};
    for (int i = 0; i < 3; i++) {
      LinearLayout part = col(), line = row();
      if (!slim()) {
        add(line, icon(new String[] {"expense", "income", "wallet"}[i], 14, colors[i]), 14, 14);
        space(line, 4);
      }
      grow(line, number(month.getMonthValue() + " 月" + labels[i], 12, 0xffbec3d5), 20);
      full(part, line);
      space(part, 3);
      TextView val = number(cash(sums[i]), 17, i == 1 ? MINT : i == 2 && sums[i] < 0 ? RED : TEXT);
      add(part, val, W, 26);
      int k = i;
      grow(values, act(part, () -> list("", k == 0 ? "out" : k == 1 ? "in" : "", "", false)), H);
      if (i < 2) space(values, 8);
    }
    full(host, values);
  }

  LinearLayout welcomeAction(String glyph, int color, String title, String subtitle, Runnable action) {
    LinearLayout item = line(glyph, color, title, subtitle, action);
    item.setMinimumHeight(dp(54));
    pad(item, 0, 7);
    return item;
  }

  void home() {
    hero();
    space(content, 13);
    long budget = data.optLong("budget"), expense = data.optLong("exp"), left = budget - expense;
    LinearLayout group = card();
    pad(group, 15, 13);
    LinearLayout l = row();
    add(l, tile("target", budget > 0 && left < 0 ? RED : BLUE, 39), 39, 39);
    space(l, 11);
    LinearLayout body = col();
    LinearLayout line = row();
    add(line, txt(month.getMonthValue() + " 月预算", 14, TEXT, true), H, H);
    space(line, 7);
    TextView rest =
        one(
            budget == 0 ? "设置预算" : (left < 0 ? "已超出 " : "还可用 ") + cash(Math.abs(left)),
            13,
            left < 0 && budget > 0 ? RED : SKY,
            true);
    rest.setGravity(END | CENTER_VERTICAL);
    rest.setAutoSizeTextTypeUniformWithConfiguration(
        9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    grow(line, rest, 24);
    full(body, line);
    if (budget > 0) {
      space(body, 7);
      add(
          body,
          new Art.Meter(this, hidden ? 0 : expense / (float) budget, left < 0 ? RED : BLUE),
          W,
          6);
    } else {
      space(body, 3);
      full(body, txt("设置每月可用金额", 12, SUB, false));
    }
    grow(l, body, H);
    space(l, 9);
    add(l, icon("right", 15, DIM), 15, 15);
    full(group, l);
    full(content, act(group, this::budget));
    if (dual() && accounts.length() > 0 && safeHeight >= 600) {
      section("账户余额", "管理", () -> go(3));
      LinearLayout box = card();
      for (int i = 0; i < Math.min(3, accounts.length()); i++) {
        JSONObject a = accounts.optJSONObject(i);
        int style = a.optInt("style");
        if (i > 0) divider(box);
        LinearLayout row = row();
        add(row, tile(SYMBOLS[style], TINTS[style], 33), 33, 33);
        space(row, 9);
        grow(row, one(a.optString("name"), 14, TEXT, true), 56);
        TextView v = number(cash(a.optLong("balance")), 16, TEXT);
        v.setGravity(CENTER_VERTICAL | END);
        grow(row, v, 52);
        full(box, act(row, () -> details(a)));
      }
      full(content, box);
    }
    nextPane();
    if (accounts.length() == 0) {
      section("开始记账", null, null);
      LinearLayout c = card();
      full(c, welcomeAction("scan", PURPLE, "扫码快速同步", "扫描另一台手机上的加密同步码", codes::request));
      divider(c);
      full(c, welcomeAction("sync", MINT, "从旧手机迁移", "导入加密账本或旧版备份", () -> tools.pick(true)));
      divider(c);
      full(c, welcomeAction("clock", BLUE, "补记以前的账", "按开始日的余额建立账户", () -> account(null)));
      full(content, c);
    } else {
      section("最近流水", "全部流水", () -> go(1));
      if (data.optInt("matches") == 0)
        empty("本月还没有流水", "点右下角的加号记录收支", "记一笔", () -> transaction(null, "", false));
      else entries(true);
    }
  }

  void empty(String t, String detail, String action, Runnable work) {
    LinearLayout stack = col();
    pad(stack, 12, low() ? 12 : Math.max(28, Math.min(124, safeHeight / 7)));
    stack.setGravity(CENTER);
    add(stack, tile("list", BLUE, 65), 65, 65);
    space(stack, 11);
    add(stack, txt(t, 16, TEXT, true), H, H);
    space(stack, 6);
    add(stack, txt(detail, 13, SUB, false), H, H);
    space(stack, 14);
    TextView cta = button(action, true, work);
    pad(cta, 22, 6);
    cta.setMinHeight(dp(43));
    add(stack, cta, H, H);
    full(content, stack);
  }

  void insetRule(LinearLayout list) {
    View line = new View(this);
    line.setBackgroundColor(alpha(EDGE, 150));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(W, 1);
    p.leftMargin = dp(58);
    list.addView(line, p);
  }

  void entries(boolean compact) {
    JSONArray rows = data.optJSONArray("rows");
    LinearLayout card = null;
    String group = "";
    for (int i = 0; i < rows.length(); i++) {
      JSONObject r = rows.optJSONObject(i);
      String d = r.optString("day");
      if (card == null || !compact && !d.equals(group)) {
        if (!compact) {
          space(content, 15);
          full(
              content,
              txt(
                  dateText(d)
                      + "  ·  周"
                      + "一二三四五六日".charAt(LocalDate.parse(d).getDayOfWeek().getValue() - 1),
                  13,
                  SUB,
                  true));
          space(content, 9);
        }
        card = col();
        full(content, card);
        group = d;
      } else insetRule(card);
      String category = r.optString("cat"),
          note = r.optString("note"),
          from = name(r.optString("a")),
          other = r.optString("b");
      String title = note.isEmpty() ? category : note;
      boolean related = r.optBoolean("related");
      LinearLayout l = row();
      pad(l, 0, 9);
      String rid = r.optString("id");
      if (selecting && !compact) {
        ImageView mark = icon("check", 23, Color.WHITE);
        pad(mark, 4, 4);
        markers.put(rid, mark);
        add(l, mark, 23, 23);
        space(l, 8);
      }
      int iconSize = selecting ? 34 : 47;
      add(l, tile(parentCat(category), colorFor(r.optString("kind"), category), iconSize), iconSize, iconSize);
      space(l, 11);
      LinearLayout text = col();
      full(text, one(title, 16, TEXT, true));
      space(text, 4);
      full(
          text,
          one(
              (related ? "关联 · " : "") + (compact ? dateText(d) + " · " : "")
                  + (!note.isEmpty() ? category + " · " : "")
                  + from
                  + (other.isEmpty() ? "" : " → " + name(other)),
              13,
              related ? SKY : SUB,
              false));
      grow(l, text, H);
      space(l, 5);
      long net = r.optLong("net");
      TextView amount =
          one(
              net == 0 ? (hidden ? "••••" : "⇄ " + money(r.optLong("value"))) : signed(net),
              16,
              net == 0 ? PURPLE : net > 0 ? MINT : TEXT,
              true);
      amount.setLetterSpacing(-.02f);
      amount.setGravity(END | CENTER_VERTICAL);
      if (amount.getText().length() > 10 || getResources().getConfiguration().fontScale > 1.25f) {
        amount = number(amount.getText().toString(), 15, net == 0 ? PURPLE : net > 0 ? MINT : TEXT);
        amount.setGravity(END | CENTER_VERTICAL);
        add(l, amount, slim() ? 111 : 142, 32);
      } else add(l, amount, H, 32);
      act(l, () -> {
        if (selecting) toggleBatch(rid);
        else transaction(r, "", false);
      });
      if (!compact && !selecting) l.setOnLongClickListener(v -> {
        beginBatch(rid);
        return true;
      });
      full(card, l);
    }
  }

  // Explicit IDs normally; after Select All, store only exceptions across pages.
  boolean selecting, inverse;
  String scope = "";
  final Set<String> marks = new HashSet<>();
  final Map<String, ImageView> markers = new HashMap<>();
  LinearLayout batchBar;
  TextView selectAll, deleteBatch;

  String scopeText() {
    return new JSONArray(Arrays.asList(filter, kind, category, query, literal, all, month.toString())).toString();
  }

  String batchScope() {
    return (filter.isEmpty() ? "全部账户" : name(filter)) + " · " + (all ? "全部日期" : monthText())
        + (kind.isEmpty() ? "" : " · " + TITLES[Arrays.asList(TYPES).indexOf(kind)])
        + (category.isEmpty() ? "" : " · " + category)
        + (query.isEmpty() ? "" : (literal ? " · 原文「" : " · 关联搜索「") + query + "」");
  }

  void clearBatch() {
    selecting = inverse = false;
    marks.clear();
  }

  void redrawAtCurrentPosition() {
    int y = scroll.getScrollY();
    render(false);
    scroll.post(() -> scroll.scrollTo(0, y));
  }

  void beginBatch(String id) {
    if (saving || page != 1 || selecting || displayedRequest == null
        || !displayedRequest.toString().equals(request().toString())) return;
    clearBatch();
    selecting = true;
    scope = scopeText();
    if (id != null) marks.add(id);
    redrawAtCurrentPosition();
  }

  void endBatch() {
    if (saving) return;
    clearBatch();
    redrawAtCurrentPosition();
  }

  @Override public void onBackPressed() {
    if (!locked && selecting) endBatch();
    else super.onBackPressed();
  }

  int selectedCount() {
    return inverse ? data.optInt("matches") - marks.size() : marks.size();
  }

  void toggleBatch(String id) {
    if (saving || !selecting) return;
    if (!marks.add(id)) marks.remove(id);
    updateBatch();
  }

  TextView batchAction(String label, boolean destructive, Runnable action) {
    TextView v = one(label, destructive ? 15 : 13, destructive ? RED : SUB, destructive);
    v.setGravity(CENTER);
    pad(v, 6, 0);
    v.setAutoSizeTextTypeUniformWithConfiguration(
        9, destructive ? 15 : 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    v.setBackground(box(destructive ? 0xff482d39 : FIELD, 99, 0));
    return act(v, action);
  }

  void buildBatchBar() {
    batchBar.removeAllViews();
    selectAll = batchAction("全选", false, () -> {
      if (saving) return;
      inverse = selectedCount() != data.optInt("matches");
      marks.clear();
      updateBatch();
    });
    add(batchBar, selectAll, 74, W);
    space(batchBar, 6);
    deleteBatch = batchAction("删除", true, this::previewBatch);
    grow(batchBar, deleteBatch, W);
    space(batchBar, 6);
    add(batchBar, batchAction("取消", false, this::endBatch), 74, W);
  }

  void updateBatch() {
    int count = selectedCount();
    selectAll.setText(count == data.optInt("matches") ? "取消全选" : "全选");
    deleteBatch.setText("删除 · " + count + " 笔");
    deleteBatch.setEnabled(count > 0);
    deleteBatch.setAlpha(count > 0 ? 1 : .46f);
    for (Map.Entry<String, ImageView> item : markers.entrySet()) {
      ImageView mark = item.getValue();
      boolean checked = inverse != marks.contains(item.getKey());
      mark.setImageAlpha(checked ? 255 : 0);
      mark.setBackground(box(checked ? ACTION : FIELD, 13, checked ? ACTION : DIM));
      mark.setContentDescription(checked ? "已选中" : "未选中");
      mark.setSelected(checked);
    }
  }

  void previewBatch() {
    int count = selectedCount();
    if (!selecting || saving || count <= 0 || !scope.equals(scopeText())) return;
    JSONObject event = request();
    put(event, "op", "batchPreview");
    put(event, "inverse", inverse);
    put(event, "count", count);
    put(event, "ids", new JSONArray(marks));
    String summary = batchScope();
    work(() -> ask(event, EMPTY), report -> {
      if (!selecting || !scope.equals(scopeText())) return;
      int moves = report.optInt("moves");
      String detail = summary + "。\n\n" + (report.optInt("related") > 0
           ? "其中 " + report.optInt("related") + " 笔为关联结果，请核对后再删除。\n" : "") + (moves > 0 ? "包含 " + moves
          + " 笔转账，两边账户余额都会同时调整。\n" : "")
          + "仅删除选中的流水，保留账户。删除前会保存本机快照，恢复快照会替换整本账。";
      put(event, "op", "batchDelete");
      put(event, "proof", report.optString("proof"));
      confirm("删除 " + count + " 笔流水？", detail, "确认删除", () ->
        save(event, "已删除 " + count + " 笔流水", () -> {
          clearBatch();
          offset = 0;
        }));
    }, this::note);
  }

  View historyFilter(String caption, boolean active, Runnable choose) {
    LinearLayout cell = row();
    pad(cell, slim() ? 10 : 14, 0);
    cell.setBackground(box(active ? SELECTED : FIELD, 15, 0));
    cell.setSelected(active);
    grow(cell, one(caption, 14, active ? SKY : SUB, active), 44);
    space(cell, 4);
    add(cell, icon("down", 15, active ? SKY : SUB), 15, 15);
    return act(cell, choose);
  }

  void historyControls(int count) {
    LinearLayout bar = row();
    bar.setBackground(box(FIELD, 22, 0));
    bar.setPadding(dp(14), 0, dp(query.isEmpty() ? 14 : 0), 0);
    add(bar, icon("search", 19, SUB), 19, 19);
    space(bar, 9);
    grow(bar, one(query.isEmpty() ? "搜索备注、账户、分类或金额" : query,
                  14, query.isEmpty() ? SUB : TEXT, false), 46);
    if (!query.isEmpty()) {
      ImageView clear = icon("close", 18, SUB);
      clear.setContentDescription("清空搜索");
      pad(clear, 13, 13);
      add(bar, act(clear, () -> {
        query = "";
        literal = false;
        offset = 0;
        refresh(false);
      }), 44, 44);
    }
    full(content, act(bar, this::search));
    space(content, 9);
    LinearLayout filters = row();
    grow(filters, historyFilter(filter.isEmpty() ? "全部账户" : name(filter),
                                !filter.isEmpty(), this::selectAccount), H);
    space(filters, 8);
    String label = kind.isEmpty() ? "类型与分类" : TITLES[Arrays.asList(TYPES).indexOf(kind)];
    if (!category.isEmpty()) label = parentCat(category).equals("其他") ? label + " · " + category : category;
    grow(filters, historyFilter(label, !kind.isEmpty(), this::categoryFilter), H);
    full(content, filters);
    space(content, 10);

    LinearLayout summary = card(), tools = row();
    pad(summary, 14, 9);
    LinearLayout title = col();
    full(title, txt(count + " 笔流水", 15, TEXT, true));
    if (!query.isEmpty()) {
      space(title, 3);
      int related = data.optInt("related");
      String explain = literal ? "仅看原文" : related > 0 ? "含 " + related + " 笔关联匹配" : "已开启关联";
      full(title, txt(explain, 12, SUB, false));
    }
    grow(tools, title, H);
    if (!query.isEmpty()) {
      space(tools, 4);
      add(tools, chip(literal ? "开启关联" : "仅看原文", literal, () -> {
        literal = !literal;
        offset = 0;
        refresh(false);
      }), slim() ? 72 : 82, 40);
    }
    if (count > 0) {
      space(tools, 6);
      add(tools, chip("多选", false, () -> beginBatch(null)), slim() ? 54 : 62, 40);
    }
    full(summary, tools);
    if (count > 0) {
      space(summary, 8);
      divider(summary);
      space(summary, 10);
      LinearLayout totals = row();
      boolean stack = slim() || getResources().getConfiguration().fontScale > 1.25f
          || (!hidden && Math.max(data.optLong("income"), data.optLong("expense")) >= 1000000000L);
      if (stack) totals.setOrientation(LinearLayout.VERTICAL);
      for (String key : new String[]{"expense", "income"}) {
        boolean income = key.equals("income");
        if (income) space(totals, stack ? 4 : 12);
        LinearLayout item = stack ? row() : col();
        TextView caption = txt(income ? "收入" : "支出", 12, SUB, false);
        TextView value = number(cash(data.optLong(key)), 19, income ? MINT : TEXT);
        if (stack) {
          add(item, caption, H, H);
          space(item, 8);
          value.setGravity(END | CENTER_VERTICAL);
          grow(item, value, 30);
          full(totals, item);
        } else {
          full(item, caption);
          add(item, value, W, 30);
          grow(totals, item, H);
        }
      }
      full(summary, totals);
      if (!filter.isEmpty() || dual()) {
        space(summary, 5);
        full(summary, txt((filter.isEmpty() ? "净变动  " : "含转账净变动  ")
            + signed(data.optLong("net")), 13, SKY, true));
      }
    }
    full(content, summary);
    nextPane();
  }

  void history() {
    int count = data.optInt("matches");
    if (selecting) {
      full(content, txt(batchScope(), 14, TEXT, true));
      hint(content, "全选包含当前筛选的全部 " + count + " 笔，跨页保留选择。");
      nextPane();
    } else historyControls(count);
    if (count == 0) {
      space(content, 18);
      if (!filter.isEmpty() && all && query.isEmpty() && category.isEmpty() && kind.isEmpty()
          && byId.containsKey(filter)) {
        empty("此账户没有流水", name(filter), "编辑账户", () -> account(byId.get(filter)));
        return;
      }
      if (!all) empty("本月没有符合条件的流水", "保留账户、分类和搜索条件", "跨月查找", () -> {
        all = true;
        offset = 0;
        refresh(false);
      });
      else if (query.isEmpty() && filter.isEmpty() && kind.isEmpty())
        empty("还没有流水", "记录第一笔收支", "记一笔", () -> transaction(null, "", false));
      else empty("没有符合条件的流水", "试试其他关键词或分类", "清除筛选", () -> list("", "", "", true));
      return;
    }
    entries(false);
    if (selecting) updateBatch();
    if (count > 40 || offset > 0) {
      LinearLayout pager = row();
      space(content, 15);
      if (offset > 0)
        grow(
            pager,
            button(
                "上一页",
                false,
                () -> {
                  offset = Math.max(0, offset - 40);
                  refresh(false);
                }),
            44);
      TextView v = txt((offset / 40 + 1) + " / " + ((count + 39) / 40), 13, SUB, false);
      v.setGravity(CENTER);
      grow(pager, v, H);
      if (offset + 40 < count)
        grow(
            pager,
            button(
                "下一页",
                false,
                () -> {
                  offset += 40;
                  refresh(false);
                }),
            44);
      full(content, pager);
    }
  }

  void filterBy(String type, String key) {
    dismiss();
    kind = type;
    category = key;
    offset = 0;
    refresh(false);
  }

  void categoryFilter() {
    LinearLayout body = col();
    String[] labels = {"全部", "支出", "收入", "转账"};
    columns(body, 4, 4, i -> {
      String type = i == 0 ? "" : TYPES[i-1];
      return chip(labels[i], category.isEmpty() && kind.equals(type), () -> filterBy(type, ""));
    }, 42);
    for (String type : new String[]{"out","in"}) {
      String current = kind.equals(type) ? category : "";
      java.util.function.Consumer<String> open = group ->
          pickDetail(type, group, current, true, key -> filterBy(type, key));
      full(body, categoryHeading(type.equals("out") ? "支出分类" : "收入分类", () -> open.accept("")));
      categoryGrid(body, type, current, open);
    }
    hint(body, "点分类可查看整类流水，也可以选择细分项。");
    panel("筛选流水", body, null, null);
  }

  void search() {
    LinearLayout l = col();
    EditText e = edit("输入关键词", query, 100);
    full(l, e);
    Runnable submit =
        () -> {
          query = e.getText().toString().trim();
          literal = false;
          offset = 0;
          dismiss();
          refresh(false);
        };
    e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    e.setOnEditorActionListener(
        (v, i, event) -> {
          submit.run();
          return true;
        });
    panel("搜索流水", l, "查找", submit);
    focus(e);
  }

  void selectAccount() {
    List<String> ids = new ArrayList<>();
    ids.add("");
    for (int i = 0; i < accounts.length(); i++) ids.add(accounts.optJSONObject(i).optString("id"));
    accountChooser(
        "按账户筛选",
        ids,
        filter,
        i -> {
          filter = ids.get(i);
          offset = 0;
          refresh(false);
        });
  }

  void wallet() {
    hero();
    nextPane();
    section("我的账户", "添加账户", () -> account(null));
    if (accounts.length() > 0) {
      final int pageSize = 32;
      if (accountOffset >= accounts.length()) accountOffset = 0;
      LinearLayout card = col();
      for (int i = accountOffset; i < Math.min(accountOffset + pageSize, accounts.length()); i++) {
        JSONObject a = accounts.optJSONObject(i);
        int style = a.optInt("style");
        if (i != accountOffset) insetRule(card);
        LinearLayout r = row();
        pad(r, 0, 14);
        add(r, tile(SYMBOLS[style], TINTS[style], 47), 47, 47);
        space(r, 11);
        LinearLayout l = col();
        full(l, one(a.optString("name"), 15, TEXT, true));
        space(l, 4);
        full(l, one(STYLES[style] + " · " + a.optString("start") + " 起", 12, SUB, false));
        grow(r, l, H);
        space(r, 7);
        long total = a.optLong("balance");
        TextView v = number(cash(total), 16, total < 0 ? RED : TEXT);
        v.setGravity(END | CENTER_VERTICAL);
        add(r, v, Math.min(158, (int) (paneWidth() * .35f)), 29);
        space(r, 4);
        add(r, icon("right", 15, DIM), 15, 15);
        full(card, act(r, () -> details(a)));
      }
      full(content, card);
      if (accounts.length() > pageSize) {
        space(content, 12);
        LinearLayout pager = row();
        if (accountOffset > 0)
          grow(
              pager,
              button(
                  "上一页",
                  false,
                  () -> {
                    accountOffset -= pageSize;
                    render(false);
                  }),
              44);
        TextView idx =
            txt(
                (accountOffset / pageSize + 1)
                    + " / "
                    + ((accounts.length() + pageSize - 1) / pageSize),
                13,
                SUB,
                false);
        idx.setGravity(CENTER);
        grow(pager, idx, 44);
        if (accountOffset + pageSize < accounts.length())
          grow(
              pager,
              button(
                  "下一页",
                  false,
                  () -> {
                    accountOffset += pageSize;
                    render(false);
                  }),
              44);
        full(content, pager);
      }
    }
    primary();
    section("数据与设置", null, null);
    LinearLayout actions = card();
    full(actions, line("sync", BLUE, "跨设备同步", "发送文件或合并另一台手机的改动", tools::syncMenu));
    divider(actions);
    full(actions, line("folder", MINT, "备份与迁移", tools.status(), tools::backupMenu));
    divider(actions);
    full(actions, line("safe", PURPLE, "安全与偏好", isLocked() ? "应用锁已开启 · 动效与更新" : "应用锁、动效与更新", tools::settings));
    full(content, actions);
  }

  void reports() {
    LinearLayout h = card();
    pad(h, 14, 15);
    summary(h);
    full(content, h);
    if (hidden) {
      space(content, 16);
      empty("金额已隐藏", "显示金额后查看余额曲线和分类", "显示金额", () -> save(obj("op", "hide"), "", null));
      return;
    }
    space(content, 14);
    LinearLayout trend = card();
    pad(trend, 15, 15);
    LinearLayout line = row();
    grow(line, txt("每日余额", 16, TEXT, true), 28);
    TextView date = txt("", 12, SKY, true);
    add(line, date, H, H);
    full(trend, line);
    TextView n = number("", 24, TEXT);
    add(trend, n, W, 35);
    int days =
        month.equals(YearMonth.now()) ? LocalDate.now().getDayOfMonth() : month.lengthOfMonth();
    long[] vals = new long[days];
    for (int i = 0; i < days; i++) vals[i] = data.optJSONArray("curve").optLong(i);
    java.util.function.IntConsumer focus =
        i -> {
          date.setText((i + 1) + " 日 · 日末");
          n.setText("¥ " + cash(vals[i]));
        };
    focus.accept(days - 1);
    add(trend, new Art.Trend(this, vals, focus), W, dual() ? 154 : 110);
    space(trend, 7);
    full(trend, txt("滑动查看每天的账户合计，含起始余额", 12, SUB, false));
    full(content, trend);
    nextPane();
    if (!dual()) space(content, 19);
    LinearLayout head = row();
    grow(head, txt("分类占比", 17, TEXT, true), 40);
    boolean inc = metric.equals("in");
    add(
        head,
        chip(
            "支出",
            !inc,
            () -> {
              metric = "out";
              refresh(false);
            }),
        62,
        37);
    space(head, 6);
    add(
        head,
        chip(
            "收入",
            inc,
            () -> {
              metric = "in";
              refresh(false);
            }),
        62,
        37);
    full(content, head);
    space(content, 9);
    JSONArray cats = data.optJSONArray("categories");
    long total = data.optLong(inc ? "inc" : "exp");
    if (cats.length() == 0) {
      LinearLayout l = card();
      pad(l, 15, 20);
      full(l, txt(inc ? "本月暂无收入" : "本月暂无支出", 14, SUB, false));
      full(content, l);
    } else {
      LinearLayout panel = card();
      long[] values = new long[cats.length()];
      int[] colors = new int[values.length];
      for (int i = 0; i < values.length; i++) {
        JSONArray entry = cats.optJSONArray(i);
        values[i] = entry.optLong(1);
        colors[i] =
            inc ? INCOME_CHART[i % INCOME_CHART.length] : colorFor("out", entry.optString(0));
      }
      LinearLayout lead = row();
      pad(lead, 0, 12);
      add(lead, new Art.Ring(this, values, total, colors), 100, 100);
      space(lead, 18);
      LinearLayout details = col();
      full(details, txt(inc ? "总收入" : "总支出", 13, SUB, false));
      space(details, 3);
      add(details, number(cash(total), 22, TEXT), W, 31);
      space(details, 5);
      full(details, txt("点分类看明细", 12, SUB, false));
      grow(lead, details, H);
      full(panel, lead);
      for (int i = 0; i < values.length; i++) {
        String key = cats.optJSONArray(i).optString(0);
        divider(panel);
        LinearLayout r = row();
        View dot = new View(this);
        dot.setBackground(box(colors[i], 5, 0));
        add(r, dot, 9, 9);
        space(r, 9);
        add(r, txt(key, 14, TEXT, true), H, H);
        space(r, 8);
        add(
            r,
            txt(String.format(Locale.US, "%.1f%%", 100.0 * values[i] / total), 12, SUB, false),
            H,
            H);
        TextView amt = number(cash(values[i]), 15, TEXT);
        amt.setGravity(END | CENTER_VERTICAL);
        grow(r, amt, 44);
        space(r, 5);
        add(r, icon("right", 15, SUB), 15, 15);
        full(panel, act(r, () -> list("", metric, key, false)));
      }
      full(content, panel);
    }
    primary();
    section(inc ? "近六个月收入" : "近六个月支出", null, null);
    LinearLayout bars = row();
    bars.setGravity(BOTTOM);
    bars.setBackground(box(PANEL, 17, EDGE));
    pad(bars, 9, 16);
    long max = 1;
    long[] series = new long[6];
    for (int i = 0; i < 6; i++) {
      series[i] = data.optJSONArray("history").optJSONArray(i).optLong(inc ? 1 : 0);
      max = Math.max(max, series[i]);
    }
    for (int i = 0; i < 6; i++) {
      YearMonth m = month.minusMonths(5 - i);
      LinearLayout b = col();
      b.setGravity(CENTER_HORIZONTAL);
      String value =
          series[i] >= 1000000
              ? String.format(Locale.US, "%.1f万", series[i] / 1000000.0)
              : String.valueOf(Math.round(series[i] / 100.0));
      TextView amt = number(value, 11, SUB);
      amt.setGravity(CENTER);
      add(b, amt, W, 20);
      space(b, 6);
      View bar = new View(this);
      bar.setBackground(gradient(i == 5 ? SKY : 0xff436680, i == 5 ? ACTION : 0xff294358, 5, 0));
      add(b, bar, 17, 3 + (int) (80 * series[i] / max));
      space(b, 8);
      add(b, txt(m.getMonthValue() + "月", 12, i == 5 ? SKY : SUB, false), H, H);
      if (m.getYear() >= 1900)
        act(
            b,
            () -> {
              month = m;
              refresh(true);
            });
      grow(bars, b, H);
    }
    full(content, bars);
    hint(content, "柱图按元取整。点月份切换统计，转账不计入收支。");
  }
}
