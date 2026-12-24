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
  ScrollView scroll, reader;
  LinearLayout titleBar, readerTitle, right;
  View seam, dockShade;
  final DetailPane detail = new DetailPane(this);
  int renderId;
  Art.Dock dock;
  final AccountOrder order = new AccountOrder(this);
  ImageView addEntry;
  LinearLayout departing;
  LinearLayout content;
  int previous = 0, accountOffset = 0;
  Tools tools;
 
  @Override
  void resumeBook() {
    super.resumeBook();
    maybeStartEntry();
    tools.updates.onForeground();
  }
  boolean pendingEntry;

  void maybeStartEntry() {
    if (locked || !foreground || data == null || saving) return;
    if (recoveredDraft != null) {
      JSONObject recovered = recoveredDraft;
      recoveredDraft = null;
      if (restoreDraft(recovered)) {
        pendingEntry = false;
        return;
      }
    }
    if (!pendingEntry) return;
    pendingEntry = false;
    if (sheet == null && picker == null && !selecting && activeCount > 0)
      quickEntry("out", true);
  }

  QrSync codes;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    if (state != null) savedDraft = state.getByteArray("entryDraft");
    tools = new Tools(this);
    int start = tools.startPage();
    if (start == 1 || start == 3) page = start;
    pendingEntry = start == 4;
    codes = new QrSync(this);
    FrameLayout scene = new FrameLayout(this);
    app.addView(scene, new FrameLayout.LayoutParams(W, W));
    scene.setBackgroundColor(BG);
    scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setOnDragListener(order);
    scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
    scroll.setFillViewport(true);
    scroll.setClipToPadding(false);
    scene.addView(scroll, new FrameLayout.LayoutParams(W, W, CENTER_HORIZONTAL));
    reader = new ScrollView(this);
    reader.setFillViewport(true);
    reader.setOverScrollMode(View.OVER_SCROLL_NEVER);
    reader.setVerticalScrollBarEnabled(false);
    scene.addView(reader);
    reader.addView(right = col(), new FrameLayout.LayoutParams(W, H));
    scene.addView(titleBar = col());
    scene.addView(readerTitle = col());
    scene.addView(seam = new View(this));
    seam.setBackgroundColor(EDGE);
    reader.setVisibility(View.GONE);
    titleBar.setVisibility(View.GONE);
    readerTitle.setVisibility(View.GONE);
    seam.setVisibility(View.GONE);
    body = content = col();
    content.setGravity(CENTER);
    ImageView logo = new ImageView(this);
    logo.setImageResource(R.drawable.island);
    add(content, logo, 64, 64);
    space(content, 14);
    add(content, txt("NeverLeak", 24, TEXT, true), H, H);
    scroll.addView(body, new FrameLayout.LayoutParams(W, H));
    // Fade the scrolling content before it meets the system gesture handle.
    dockShade = new View(this);
    dockShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        new int[]{alpha(BG, 0), alpha(BG, 210), BG, BG}));
    dockShade.setVisibility(View.GONE);
    app.addView(dockShade);
    dock = new Art.Dock(this, this::go);
    dock.setVisibility(View.GONE);
    app.addView(dock, new FrameLayout.LayoutParams(W, dp(62), BOTTOM | CENTER_HORIZONTAL));
    addEntry = icon("add", 48, Color.WHITE);
    addEntry.setContentDescription("记一笔");
    addEntry.setBackground(gradient(0xff45b5fc, 0xff198ee4, 28, 0x469ddaff));
    addEntry.setElevation(dp(2));
    pad(addEntry, 11, 11);
    act(addEntry, () -> go(4));
    addEntry.setOnLongClickListener(v -> {
      if (saving || data == null || locked) return false;
      LinearLayout actions = col();
      for (int i = 0; i < TYPES.length; i++) {
        String type = TYPES[i];
        if (i > 0) divider(actions);
        full(actions, line(new String[]{"expense", "income", "转账"}[i],
            new int[]{AMBER, MINT, PURPLE}[i], TITLES[i], "", () -> quickEntry(type, false)));
      }
      panel("记一笔", actions, null, null);
      return true;
    });
    addEntry.setVisibility(View.GONE);
    app.addView(addEntry, new FrameLayout.LayoutParams(dp(50), dp(50), BOTTOM | RIGHT));
    batchBar = row();
    batchBar.setBackground(box(PANEL, 99, EDGE));
    batchBar.setElevation(dp(5));
    batchBar.setBaselineAligned(false);
    batchBar.setVisibility(View.GONE);
    app.addView(batchBar, new FrameLayout.LayoutParams(W, dp(56)));
    flow = new CashFlow(this);
    hinge = new Hinge(this);
    app.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          hinge.place();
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
    stopTransition();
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
    forgetUndo();
    pendingEntry = tools.startPage() == 4 && sheet == null && picker == null
        && !saving && !selecting && !locked;
    if (isLocked()) codes.stop();
    hinge.stop();
    super.onStop();
  }

  @Override
  void positionDock() {
    if (layout == null || dock == null) return;
    int span = layout.master;
    FrameLayout.LayoutParams bar = (FrameLayout.LayoutParams) dock.getLayoutParams();
    FrameLayout.LayoutParams fab = (FrameLayout.LayoutParams) addEntry.getLayoutParams();
    fab.width = fab.height = dp(low() ? 48 : 54);
    int gap = dp(low() ? 6 : 9);
    int width = Math.max(1, Math.min(span - dp(20), dp(dual() ? 436 : 392)));
    bar.width = Math.max(1, width - fab.width - gap);
    bar.height = dp(low() ? 50 : bottomSafe >= dp(40) ? 56 : 60);
    bar.bottomMargin = bottomSafe + dp(low() ? 2 : bottomSafe > 0 ? 4 : 10);
    FrameLayout.LayoutParams shade = new FrameLayout.LayoutParams(
        span, bar.height + bar.bottomMargin, BOTTOM | LEFT);
    shade.leftMargin = layout.start;
    dockShade.setLayoutParams(shade);
    bar.gravity = BOTTOM | LEFT;
    bar.leftMargin = layout.start + (span - width) / 2;
    fab.gravity = BOTTOM | LEFT;
    fab.leftMargin = bar.leftMargin + bar.width + gap;
    fab.bottomMargin = bar.bottomMargin + (bar.height - fab.height) / 2;
    reader.setPadding(0, 0, 0, bottomSafe);
    pad(addEntry, low() ? 10 : 12, low() ? 10 : 12);
    FrameLayout.LayoutParams actions = new FrameLayout.LayoutParams(width, bar.height, BOTTOM | LEFT);
    actions.leftMargin = bar.leftMargin;
    actions.bottomMargin = bar.bottomMargin;
    // Equal insets on every side keep the endcaps concentric, including in landscape.
    int inset = low() ? 4 : 7;
    pad(batchBar, inset, inset);
    batchBar.setLayoutParams(actions);
    dock.setLayoutParams(bar);
    addEntry.setLayoutParams(fab);
    if (data != null) {
      showNavigation();
      flow.place();
      if (selecting) flow.update(selectedCount());
    }
  }

  void showNavigation() {
    dockShade.setVisibility(imeVisible ? View.GONE : View.VISIBLE);
    dock.setVisibility(selecting || imeVisible ? View.GONE : View.VISIBLE);
    addEntry.setVisibility(selecting || imeVisible ? View.GONE : View.VISIBLE);
    batchBar.setVisibility(selecting && !imeVisible ? View.VISIBLE : View.GONE);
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

  LinearLayout body;
  int screenW, screenH;
  float lastDensity;

  FrameLayout.LayoutParams bounds(int x, int w, int y, int h) {
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h, TOP | LEFT);
    p.leftMargin = x;
    p.topMargin = y;
    return p;
  }

  void resize(int w, int h) {
    if (w < 1 || h < 1 || (w == screenW && h == screenH && den == lastDensity)) return;
    int oldY = scroll.getScrollY(), oldDetail = dual() ? reader.getScrollY() : 0;
    float scale = lastDensity > 0 ? den / lastDensity : 1;
    // Remember an actual list item, so a fold does not jump to a different transaction
    // when line heights or the summary change at a width breakpoint.
    String anchor = null;
    int anchorGap = 0;
    if (oldY > 0) {
      Rect rect = new Rect();
      for (Map.Entry<String, View> item : detail.rows.entrySet()) {
        View row = item.getValue();
        row.getDrawingRect(rect);
        scroll.offsetDescendantRectToMyCoords(row, rect);
        if (rect.bottom > oldY && rect.top <= oldY + dp(64)) {
          anchor = item.getKey();
          anchorGap = rect.top - oldY;
          break;
        }
      }
    }
    screenW = w;
    screenH = h;
    lastDensity = den;
    safeWidth = Math.round(w / den);
    safeHeight = Math.round(h / den);
    PanePlan oldPlan = layout;
    layout = new PanePlan(w, den, hingeStart, hingeEnd);
    int head = dual() && safeHeight >= 340 ? dp(low() ? 50 : 60) : 0;
    int span = layout.master;
    scroll.setLayoutParams(bounds(layout.start, span, head, W));
    reader.setLayoutParams(bounds(layout.detailStart, layout.detail, head, W));
    titleBar.setLayoutParams(bounds(layout.start, span, 0, head));
    readerTitle.setLayoutParams(bounds(layout.detailStart, layout.detail, 0, head));
    for (LinearLayout bar : new LinearLayout[]{titleBar, readerTitle}) {
      bar.setPadding(layout.inset, 0, layout.inset, 0);
      bar.setGravity(CENTER_VERTICAL);
    }
    seam.setLayoutParams(bounds(layout.detailStart, 1, 0, W));
    positionDock();
    sizeSheet();
    codes.resize();
    if (loaded && data != null && previous == page) {
      render(false);
      restorePosition(Math.round(oldY * scale), Math.round(oldDetail * scale),
          anchor, Math.round(anchorGap * scale));
      if (oldPlan != null && oldPlan.dual() != dual()) transitionPanes();
      else if (paneMotion != null) applyPaneFrame(paneFraction);
    } else {
      stopTransition();
    }
  }

  // Keep the primary pane readable. Animate the live views only, after layout and
  // scroll restoration. Never cache screenshots or draw across a separating hinge.
  android.animation.ValueAnimator paneMotion;
  private boolean openingPane;
  private float paneFraction = 1f;

  private void applyPaneFrame(float t) {
    paneFraction = t;
    float detailPhase = Math.max(0f, (t - .045f) / .955f);
    float reveal = detailPhase * detailPhase * (3f - 2f * detailPhase);
    float settle = 1f - (float)Math.pow(1f - t, 3);
    float remaining = 1f - settle;
    float dx = layout.separated ? 0f : dp(openingPane ? 22 : -9) * remaining;
    if (openingPane) {
      reader.setAlpha(reveal);
      readerTitle.setAlpha(reveal);
      seam.setAlpha(reveal);
      reader.setTranslationX(dx);
      readerTitle.setTranslationX(dx);
      reader.setTranslationY(dp(7) * remaining);
      readerTitle.setTranslationY(dp(7) * remaining);
    }
    // A modest inward settle on the master. Its leading edge never crosses a hinge.
    float lead = openingPane ? 0f : dx;
    scroll.setTranslationX(lead);
    titleBar.setTranslationX(lead);
    scroll.setAlpha(1f - (openingPane ? .055f : .09f) * remaining);
    float lift = dp(5) * remaining;
    dock.setTranslationY(lift);
    addEntry.setTranslationY(lift);
    batchBar.setTranslationY(lift);
  }

  void stopTransition() {
    android.animation.ValueAnimator old = paneMotion;
    if (old == null) return;
    paneMotion = null;
    old.cancel();
    paneFraction = 1f;
    for (View v : new View[]{reader, readerTitle, seam, scroll, titleBar, dock, addEntry, batchBar}) {
      v.setAlpha(1f);
      v.setTranslationX(0);
      v.setTranslationY(0);
    }
  }

  void transitionPanes() {
    stopTransition();
    if (!motion() || locked || !foreground || !app.isShown()) return;
    openingPane = dual();
    final android.animation.ValueAnimator timeline = android.animation.ValueAnimator.ofFloat(0f, 1f);
    paneMotion = timeline;
    timeline.setDuration(openingPane ? 365 : 245);
    timeline.setInterpolator(new android.view.animation.LinearInterpolator());
    timeline.addUpdateListener(frame -> {
      if (paneMotion != timeline) return;
      if (!motion() || locked || !foreground) { stopTransition(); return; }
      applyPaneFrame(frame.getAnimatedFraction());
    });
    timeline.addListener(new android.animation.AnimatorListenerAdapter() {
      @Override public void onAnimationEnd(android.animation.Animator animation) {
        if (paneMotion == timeline) {
          applyPaneFrame(1f);
          paneMotion = null;
        }
      }
    });
    applyPaneFrame(0f);
    app.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      @Override public boolean onPreDraw() {
        app.getViewTreeObserver().removeOnPreDrawListener(this);
        if (paneMotion == timeline) {
          if (!motion() || locked || !foreground || openingPane != dual()) stopTransition();
          else timeline.start();
        }
        return true;
      }
    });
  }

  void restorePosition(int y, int detailY, String anchor, int gap) {
    int ticket = renderId;
    scroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
      public boolean onPreDraw() {
        scroll.getViewTreeObserver().removeOnPreDrawListener(this);
        if (ticket != renderId) return true;
        View row = detail.rows.get(anchor);
        if (row != null) {
          Rect rect = new Rect();
          row.getDrawingRect(rect);
          scroll.offsetDescendantRectToMyCoords(row, rect);
          scroll.scrollTo(0, rect.top - gap);
        } else scroll.scrollTo(0, y);
        if (dual()) {
          if (page == 3 && detailY > 0) detail.restoreAccountY = detailY;
          reader.scrollTo(0, detailY);
        }
        return true;
      }
    });
  }

  @Override
  public void onConfigurationChanged(android.content.res.Configuration c) {
    super.onConfigurationChanged(c);
    app.post(() -> resize(app.getWidth(), app.getHeight()));
  }

  boolean pinned() { return dual() && safeHeight >= 340; }

  void split() {
    reader.setVisibility(dual() ? View.VISIBLE : View.GONE);
    seam.setVisibility(dual() && !layout.separated ? View.VISIBLE : View.GONE);
    titleBar.setVisibility(pinned() ? View.VISIBLE : View.GONE);
    readerTitle.setVisibility(pinned() ? View.VISIBLE : View.GONE);
    titleBar.removeAllViews();
    readerTitle.removeAllViews();
    right.removeAllViews();
    int side = layout == null ? dp(13) : layout.inset;
    int top = pinned() ? dp(4) : dp(low() ? 3 : 6);
    body.setPadding(side, top, side, dp(12));
    right.setPadding(side, top, side, dp(24));
    content = pinned() ? titleBar : body;
    header();
    content = body;
  }

  void nextPane() { if (dual()) content = right; }
  void primary() { content = body; }

  void readerHeader(View line) {
    full(pinned() ? readerTitle : right, line);
    if (!pinned()) space(right, 9);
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
    forgetUndo();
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
    if (page != previous || !motion() || locked) stopTransition();
    int dir = page < previous ? -1 : 1;
    boolean slide = !dual() && animate && motion() && page != previous && body.getWidth() > 0;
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
    ++renderId;
    if (previous != page) detail.reset();
    previous = page;
    entering = animate && motion();
    if (selecting && (page != 1 || !scope.equals(scopeText()))) clearBatch();
    showNavigation();
    markers.clear();
    if (selecting) buildBatchBar();
    flow.place();
    if (dock.selected != page) dock.select(page);
    content = body;
    detail.begin();
    body.removeAllViews();
    content.setGravity(TOP);
    split();
    if (page == 0) home();
    else if (page == 1) history();
    else if (page == 2) reports();
    else wallet();
    scroll.scrollTo(0, 0);
    reader.scrollTo(0, 0);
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

    maybeStartEntry();
    if (budgetAlert) {
      if (!hidden && data.optLong("budget") > 0 && data.optLong("exp") > data.optLong("budget"))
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
      if (paneWidth() >= 284) {
        add(h, logo, 33, 33);
        space(h, 9);
      }
      TextView word = number("NeverLeak", 21, TEXT);
      word.setLetterSpacing(-.038f);
      grow(h, word, 45);
    } else grow(h, one(new String[] {"", "流水", "统计", "账户"}[page], 21, TEXT, true), 48);
    if (page == 3) {
      if (activeCount >= 2) {
        add(h, toolbarAction("转账", "转账", () -> quickEntry("move", false)), H, 48);
        space(h, 6);
      }
      add(h, toolbarAction("add", slim() ? "添加" : "添加账户", () -> account(null)), H, 48);
    } else {
      LinearLayout date = row();
      boolean compact = paneWidth() < 305;
      date.setGravity(CENTER);
      date.setTag("period-selector");
      date.setBackground(new InsetDrawable(box(PANEL, 19, EDGE), 0, dp(5), 0, dp(5)));
      pad(date, compact ? 8 : 11, 0);
      add(date, icon("calendar", 15, SKY), 15, 28);
      space(date, 4);
      String period = all ? "全部日期" : !onDay.isEmpty() ? onDay.replace('-', '.') : month.toString().replace('-', '.');
      date.setContentDescription("选择日期范围，当前" + period);
      TextView caption = opticalCaption(period, TEXT);
      caption.setGravity(CENTER);
      add(date, caption, !onDay.isEmpty() ? 81 : compact ? 56 : 61, 28);
      space(date, 4);
      add(date, icon("down", 16, SUB), 16, 28);
      add(h, act(date, this::monthPicker), H, 48);
    }
    full(content, h);
    if (!pinned()) space(content, 9);
  }

  void section(String title, String action, Runnable fn) {
    boolean asTitle = content == right && right.getChildCount() == 0;
    if (content.getChildCount() != 0) space(content, 19);
    LinearLayout top = row();
    grow(top, txt(title, 17, TEXT, true), 36);
    if (fn != null) {
      LinearLayout l = row();
      add(l, txt(action, 13, SKY, true), H, H);
      space(l, 3);
      add(l, icon("right", 14, SKY), 14, 14);
      l.setGravity(END | CENTER_VERTICAL);
      l.setMinimumWidth(dp(54));
      add(top, act(l, fn), H, 48);
    }
    if (asTitle) readerHeader(top);
    else { full(content, top); space(content, 8); }
  }

  void hero() {
    Art.Sea sea = new Art.Sea(this);
    LinearLayout top = row();
    add(top, txt("当前总余额", 14, 0xffd3daf3, true), H, H);
    space(top, 2);
    ImageView hide = icon(hidden ? "hidden" : "eye", 34, 0xffdce5ff);
    hide.setContentDescription(hidden ? "显示金额" : "隐藏金额");
    pad(hide, 14, 14);
    add(top, act(hide, () -> save(obj("op", "hide"), "", null)), 48, 48);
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
    add(sea, balance, W, 50);
    if (accounts.length() == 0) {
      space(sea, 7);
      LinearLayout c = row();
      pad(c, 12, 7);
      c.setBackground(gradient(0xffcddcff, 0xff95afff, 14, 0xffdeecff));
      add(c, icon("add", 16, 0xff101629), 16, 16);
      space(c, 5);
      add(c, txt("添加第一个账户", 13, 0xff101629, true), H, H);
      add(sea, act(c, () -> account(null)), H, 38);
    }
    space(sea, dual() ? 18 : 9);
    divider(sea);
    space(sea, 11);
    summary(sea);
    full(content, sea);
  }

  void summary(LinearLayout host) {
    LinearLayout values = row();
    long[] sums = {data.optLong("exp"), data.optLong("inc"), data.optLong("surplus")};
    String[] labels = {"支出", "收入", "结余"};
    int[] colors = {0xffffb583, MINT, 0xff95afff};
    // The largest amount determines the layout for all three fields.
    android.text.TextPaint measure = number("", 13, TEXT).getPaint();
    boolean stacked = false;
    for (long value : sums)
      if (measure.measureText(cash(value)) > dp((paneWidth() - 60) / 3f)) stacked = true;
    if (stacked) values.setOrientation(LinearLayout.VERTICAL);
    for (int i = 0; i < 3; i++) {
      LinearLayout part = stacked ? row() : col(), line = row();
      if (!slim()) {
        add(line, icon(new String[] {"expense", "income", "wallet"}[i], 14, colors[i]), 14, 14);
        space(line, 4);
      }
      grow(line, number(month.getMonthValue() + " 月" + labels[i], 12, 0xffbec3d5), 20);
      if (stacked) add(part, line, slim() ? 72 : 92, 32);
      else full(part, line);
      space(part, 3);
      TextView val = number(cash(sums[i]), 17, i == 1 ? MINT : !hidden && i == 2 && sums[i] < 0 ? RED : TEXT);
      if (stacked) {
        val.setGravity(END | CENTER_VERTICAL);
        grow(part, val, 34);
      } else add(part, val, W, 26);
      int k = i;
      act(part, () -> list("", k == 0 ? "out" : k == 1 ? "in" : "", "", false));
      if (stacked) full(values, part);
      else grow(values, part, H);
      if (!stacked && i < 2) space(values, 8);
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
    LinearLayout budgetLine = row();
    budgetLine.setBackground(box(PANEL, 16, EDGE));
    pad(budgetLine, 14, 0);
    int accent = !hidden && budget > 0 && left < 0 ? RED : SKY;
    add(budgetLine, icon("target", 19, accent), 19, 19);
    space(budgetLine, 8);
    add(budgetLine, txt(month.getMonthValue() + " 月预算", 13, SUB, true), H, 52);
    space(budgetLine, 10);
    if (budget > 0 && !hidden && !slim() && money(left).length() <= 9) {
      grow(budgetLine, new Art.Meter(this, expense / (float) budget, accent), 5);
      space(budgetLine, 10);
    }
    TextView remaining = number(budget <= 0 ? "设置预算" : hidden ? cash(left)
        : (left < 0 ? "超出 " : "剩余 ") + cash(Math.abs(left)), 14, accent);
    remaining.setGravity(END | CENTER_VERTICAL);
    grow(budgetLine, remaining, 48);
    space(budgetLine, 3);
    add(budgetLine, icon("right", 15, SUB), 15, 15);
    full(content, act(budgetLine, this::budget));
    if (dual() && activeCount > 0 && safeHeight >= 440) {
      section("账户余额", "管理", () -> go(3));
      LinearLayout box = card();
      for (int i = 0; i < Math.min(3, activeCount); i++) {
        JSONObject a = accounts.optJSONObject(i);
        int style = a.optInt("style");
        if (i > 0) divider(box);
        LinearLayout row = row();
        add(row, tile(SYMBOLS[style], accountColor(a), 33), 33, 33);
        space(row, 9);
        LinearLayout pair = moneyRow(one(name(a.optString("id")), 14, TEXT, true),
            cash(a.optLong("balance")), 16, TEXT);
        pair.setMinimumHeight(dp(56));
        grow(row, pair, H);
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
        empty("本月还没有流水", "点下方的加号记录收支", "记一笔", () -> transaction(null, "", false));
      else {
        entries(true);
        if (data.optInt("matches") > (dual() ? 24 : 12)) {
          space(content, 12);
          full(content, button("查看本月全部 " + data.optInt("matches") + " 笔", false, () -> go(1)));
        }
      }
    }
  }

  void empty(String t, String detail, String action, Runnable work) {
    LinearLayout stack = col();
    pad(stack, 12, low() ? 12 : Math.max(16, Math.min(50, (safeHeight - 620) / 5)));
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
    entries(content, data.optJSONArray("rows"), compact);
  }

  void entries(LinearLayout content, JSONArray rows, boolean compact) {
    LinearLayout card = null;
    String group = "";
    int visible = page == 0 && !dual() ? Math.min(12, rows.length()) : rows.length();
    for (int i = 0; i < visible; i++) {
      JSONObject r = rows.optJSONObject(i);
      String d = r.optString("day");
      if (card == null || !compact && !d.equals(group)) {
        if (!compact) {
          space(content, 15);
          String caption = dateText(d) + "  ·  周"
              + "一二三四五六日".charAt(LocalDate.parse(d).getDayOfWeek().getValue() - 1);
          if (page == 1 && !selecting) flow.group(content, d, caption);
          else full(content, txt(caption, 13, SUB, true));
          space(content, 6);
        }
        card = col();
        if (!compact) {
          card.setBackground(box(PANEL, 17, 0));
          pad(card, 11, 2);
        }
        full(content, card);
        group = d;
      } else insetRule(card);
      String category = r.optString("cat"),
          note = r.optString("note"),
          from = name(r.optString("a")),
          other = r.optString("b");
      String display = library.title(r.optString("kind"), category);
      String title = note.isEmpty() ? display.replace("AI服务","AI 服务") : note;
      boolean related = r.optBoolean("related");
      LinearLayout l = row();
      pad(l, 0, compact ? 9 : 10);
      String rid = r.optString("id");
      if (selecting && !compact) {
        detail.rows.put(rid, l);
        ImageView mark = icon("check", 23, Color.WHITE);
        pad(mark, 4, 4);
        markers.put(rid, mark);
        add(l, mark, 23, 23);
        space(l, 8);
      }
      int iconSize = selecting || slim() ? 34 : dual() ? 41 : 47;
      add(l, tile(library.glyph(r.optString("kind"), category), colorFor(r.optString("kind"), category), iconSize), iconSize, iconSize);
      space(l, 11);
      LinearLayout text = col();
      full(text, note.isEmpty() && category.contains("、") ? txt(title, 16, TEXT, true) : one(title, 16, TEXT, true));
      space(text, 4);
      full(
          text,
          one(
              (related ? "关联 · " : "") + (compact ? dateText(d) + " · " : "")
                  + (!note.isEmpty() ? display.replace("AI服务","AI 服务") + " · " : "")
                  + from
                  + (other.isEmpty() ? "" : " → " + name(other)),
              13,
              related ? SKY : SUB,
              false));
      long net = r.optLong("net");
      String amount = net == 0 ? (hidden ? "••••" : "⇄ " + money(r.optLong("value"))) : signed(net);
      grow(l, moneyRow(text, amount, 16, net == 0 ? PURPLE : net > 0 ? MINT : TEXT), H);
      if (!compact && !selecting) detail.bind(l, r, false);
      else act(l, () -> {
        if (selecting) toggleBatch(rid);
        else if (compact && dual() && page == 1) detail.follow(rid);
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
  CashFlow flow;
  TextView selectAll, deleteBatch;

  String scopeText() {
    return new JSONArray(Arrays.asList(filter, kind, category, query, literal, all, onDay, month.toString())).toString();
  }

  String batchScope() {
    return (filter.isEmpty() ? "全部账户" : name(filter)) + " · " + (all ? "全部日期" : !onDay.isEmpty() ? onDay : monthText())
        + (kind.isEmpty() ? "" : " · " + TITLES[Arrays.asList(TYPES).indexOf(kind)])
        + (category.isEmpty() ? "" : " · " + library.title(kind, category))
        + (query.isEmpty() ? "" : (literal ? " · 原文「" : " · 关联搜索「") + query + "」");
  }

  void clearBatch() {
    selecting = inverse = false;
    marks.clear();
  }

  void redrawAtCurrentPosition() {
    int y = scroll.getScrollY();
    render(false);
    restorePosition(y, 0, null, 0);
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
    if (dual()) detail.batch();
    flow.update(count);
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

  JSONObject batchRequest(String op) {
    JSONObject event = request();
    put(event, "op", op);
    put(event, "inverse", inverse);
    put(event, "count", selectedCount());
    put(event, "ids", new JSONArray(marks));
    return event;
  }

  void previewBatch() {
    int count = selectedCount();
    if (!selecting || saving || count <= 0 || !scope.equals(scopeText())) return;
    JSONObject event = batchRequest("batchPreview");
    String summary = batchScope();
    work(() -> ask(event, EMPTY), report -> {
      if (!selecting || !scope.equals(scopeText())) return;
      int moves = report.optInt("moves");
      JSONObject totals = report.optJSONObject("totals");
      String detail = summary + "。\n\n" + (hidden || totals == null ? "" :
          "支出  " + cash(totals.optLong("expense")) + "\n收入  " + cash(totals.optLong("income")) + "\n\n") + (report.optInt("related") > 0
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
    if (!category.isEmpty()) label = parentCat(category).equals("其他") ? label + " · " + library.title(kind, category) : library.title(kind, category);
    if (category.contains("、")) label = library.name(kind, parentCat(category)) + " · " + detailsOf(category).size() + " 项";
    grow(filters, historyFilter(label, !kind.isEmpty(), this::categoryFilter), H);
    full(content, filters);
    space(content, 10);

    LinearLayout summary = card(), tools = row();
    pad(summary, 14, 5);
    LinearLayout title = col();
    full(title, txt(count + " 笔流水", 15, TEXT, true));
    if (!query.isEmpty()) {
      space(title, 3);
      int related = data.optInt("related");
      String explain = literal ? "仅看原文" : related > 0 ? "含 " + related + " 笔关联匹配" : "已开启关联";
      full(title, txt(explain, 12, SUB, false));
    }
    boolean wrap = !query.isEmpty() && (slim() || paneWidth() < 330);
    if (wrap) {
      full(summary, title);
      space(summary, 4);
      tools.setGravity(END | CENTER_VERTICAL);
    } else grow(tools, title, H);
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
      add(tools, toolbarAction("", "多选", () -> beginBatch(null)), H, 48);
    }
    full(summary, tools);
    if (count > 0) {
      divider(summary);
      space(summary, 6);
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
  }

  void history() {
    int count = data.optInt("matches");
    if (selecting) {
      if (!dual()) {
        full(content, txt(batchScope(), 14, TEXT, true));
        hint(content, "全选包含当前筛选的全部 " + count + " 笔，跨页保留选择。");
      }
    } else historyControls(count);
    if (count == 0) {
      nextPane();
      space(content, 18);
      if (!filter.isEmpty() && all && query.isEmpty() && category.isEmpty() && kind.isEmpty()
          && byId.containsKey(filter)) {
        empty("此账户没有流水", name(filter), "编辑账户", () -> account(byId.get(filter)));
        return;
      }
      if (!onDay.isEmpty()) empty("当天没有符合条件的流水", "保留账户、分类和搜索条件", "查看整月", () -> {
        onDay = "";
        offset = 0;
        refresh(false);
      });
      else if (!all) empty("本月没有符合条件的流水", "保留账户、分类和搜索条件", "跨月查找", () -> {
        all = true;
        offset = 0;
        refresh(false);
      });
      else if (query.isEmpty() && filter.isEmpty() && kind.isEmpty())
        empty("还没有流水", "记录第一笔收支", "记一笔", () -> transaction(null, "", false));
      else empty("没有符合条件的流水", "试试其他关键词或分类", "清除筛选", () -> list("", "", "", true));
      return;
    }
    JSONArray rows = data.optJSONArray("rows");
    if (rows.length() > 0 && !selecting) {
      JSONObject current = detail.choose(rows, 0, rows.length(), false);
      if (dual()) detail.entry(current);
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
      categoryGrid(body, type, current, true, open);
    }
    hint(body, "同一大类可选 3 个细分项，匹配任一项即显示。");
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
    LinearLayout balanceCard = card();
    pad(balanceCard, 16, 10);
    balanceCard.setBackground(gradient(0xff233955, PANEL, 20, EDGE));
    LinearLayout label = row();
    grow(label, txt("当前总余额  ·  CNY", 13, SUB, true), 36);
    add(label, control(hidden ? "hidden" : "eye", hidden ? "显示金额" : "隐藏金额",
        () -> save(obj("op", "hide"), "", null)), 40, 40);
    full(balanceCard, label);
    add(balanceCard, number("¥ " + cash(data.optLong("total")), 30, TEXT), W, 44);
    if (accounts.length() > activeCount)
      full(balanceCard, txt("含已归档账户余额", 12, SUB, false));
    full(content, balanceCard);
    order.rows.clear();
    if (accounts.length() == 0)
      empty("还没有账户", "添加一个账户，开始记录收支。", "添加第一个账户", () -> account(null));
    else if (activeCount > 0) {
      space(content, 15);
      LinearLayout title = row();
      grow(title, txt("我的账户", 17, TEXT, true), 42);
      if (activeCount > 1) add(title, txt("长按拖动排序", 12, SUB, false), H, H);
      full(content, title);
    }
    if (activeCount > 0) {
      final int pageSize = AccountOrder.PAGE;

      if (accountOffset >= activeCount) accountOffset = 0;
      JSONObject current = detail.choose(accounts, accountOffset,
          Math.min(accountOffset + pageSize, activeCount), true);
      if (dual()) detail.account(current);
      LinearLayout card = col();
      for (int i = accountOffset; i < Math.min(accountOffset + pageSize, activeCount); i++) {
        JSONObject a = accounts.optJSONObject(i);
        int style = a.optInt("style");
        if (i != accountOffset) insetRule(card);
        LinearLayout r = row();
        pad(r, 0, 11);
        add(r, tile(SYMBOLS[style], accountColor(a), 43), 43, 43);
        space(r, 11);
        LinearLayout l = col();
        String id = a.optString("id");
        full(l, one(name(id), 15, TEXT, true));
        space(l, 4);
        String flags = (profile.pinned(id) ? "置顶 · " : "")
            + (id.equals(profile.payment()) ? "默认付款 · " : "");
        String descriptor = STYLES[style].equals(a.optString("name")) ?
            a.optString("start") + " 起" : STYLES[style];
        full(l, one(flags + descriptor, 12, flags.isEmpty() ? SUB : SKY, false));
        long total = a.optLong("balance");
        grow(r, moneyRow(l, cash(total), 16, !hidden && total < 0 ? RED : TEXT), H);
        space(r, 4);
        add(r, icon("right", 15, DIM), 15, 15);
        detail.bind(r, a, true);
        order.bind(r, a.optString("id"));
        full(card, r);
      }
      full(content, card);
      if (activeCount > pageSize) {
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
                    + ((activeCount + pageSize - 1) / pageSize),
                13,
                SUB,
                false);
        idx.setGravity(CENTER);
        grow(pager, idx, 44);
        if (accountOffset + pageSize < activeCount)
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
    if (accounts.length() > activeCount) {
      space(content, 10);
      full(content, button("已归档账户  ·  " + (accounts.length() - activeCount), false, this::archiveList));
    }
    if (activeCount == 0) nextPane();
    section("数据与设置", null, null);
    LinearLayout actions = card();
    full(actions, line("sync", BLUE, "跨设备同步", "发送文件或合并另一台手机的改动", tools::syncMenu));
    divider(actions);
    full(actions, line("folder", MINT, "备份与迁移", tools.status(), tools::backupMenu));
    divider(actions);
    full(actions, line("safe", PURPLE, "安全与偏好", isLocked() ? "应用锁已开启 · 启动页面" : "启动页面、应用锁与更新", tools::settings));
    full(content, actions);
  }

  static String share(long value, long total) {
    double percent = total == 0 ? 0 : 100.0 * value / total;
    if (value > 0 && percent < 0.05) return "<0.1%";
    if (value < total && percent >= 99.95) return ">99.9%";
    return String.format(Locale.US, "%.1f%%", percent);
  }

  static String barLabel(long cents) {
    if (cents == 0) return "0";
    if (cents < 100) return "<1";
    if (cents < 999950) return String.valueOf(Math.round(cents / 100.0));
    long unit = cents < 9_999_500_000L ? 1_000_000L
        : cents < 99_995_000_000_000L ? 10_000_000_000L : 100_000_000_000_000L;
    String suffix = unit == 1_000_000L ? "万" : unit == 10_000_000_000L ? "亿" : "万亿";
    double x = cents / (double)unit;
    return (x < 99.95
        ? String.format(Locale.US, "%.1f", x).replaceFirst("[.]0$", "")
        : String.valueOf(Math.round(x))) + suffix;
  }

  void reports() {
    LinearLayout h = card();
    pad(h, 16, 13);
    summary(h);
    space(h, 10);
    divider(h);
    space(h, 10);
    int days = data.optInt("elapsedDays");
    LinearLayout caption = col();
    full(caption, txt("日均支出", 15, TEXT, true));
    space(caption, 3);
    full(caption, txt(days == 0 ? "本月尚未开始" :
        month.getMonthValue() + " 月 1 日至 " + days + " 日 · " + days + " 天", 12, SUB, false));
    full(h, moneyRow(caption, days == 0 ? "—" : cash(data.optLong("dailyAverage")), 22, TEXT));
    full(content, h);
    if (hidden) {
      nextPane();
      space(content, 16);
      empty("金额已隐藏", "显示金额后查看余额曲线和分类", "显示金额", () -> save(obj("op", "hide"), "", null));
      return;
    }
    space(content, 14);
    flow.daily(content);
    nextPane();
    if (!dual()) space(content, 19);
    LinearLayout head = row();
    grow(head, txt("月分类占比", 17, TEXT, true), 40);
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
    if (dual()) readerHeader(head);
    else { full(content, head); space(content, 9); }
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
            inc ? library.color("in", entry.optString(0), INCOME_CHART[i % INCOME_CHART.length]) : colorFor("out", entry.optString(0));
      }
      LinearLayout lead = row();
      pad(lead, 0, 12);
      int ring = slim() ? 76 : 100;
      add(lead, new Art.Ring(this, values, total, colors), ring, ring);
      space(lead, slim() ? 10 : 18);
      LinearLayout details = col();
      full(details, txt(inc ? "总收入" : "总支出", 13, SUB, false));
      space(details, 3);
      TextView categoryTotal = number(cash(total), 22, TEXT);
      categoryTotal.setAutoSizeTextTypeUniformWithConfiguration(8, 22, 1, android.util.TypedValue.COMPLEX_UNIT_DIP);
      add(details, categoryTotal, W, 31);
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
        TextView categoryLabel = one(library.name(inc ? "in" : "out", key), 14, TEXT, true);
        categoryLabel.setMaxWidth(dp(Math.min(160, paneWidth() / 3)));
        add(r, categoryLabel, H, H);
        space(r, 8);
        add(
            r,
            txt(share(values[i], total), 12, SUB, false),
            H,
            H);
        TextView amt = number(cash(values[i]), 15, TEXT);
        amt.setGravity(END | CENTER_VERTICAL);
        amt.setAutoSizeTextTypeUniformWithConfiguration(8, 15, 1, android.util.TypedValue.COMPLEX_UNIT_DIP);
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
      String value = barLabel(series[i]);
      b.setContentDescription(m + (inc ? " 收入 " : " 支出 ") + cash(series[i]));
      TextView amt = number(value, 11, i == 5 ? TEXT : SUB);
      amt.setAutoSizeTextTypeUniformWithConfiguration(7, 11, 1, android.util.TypedValue.COMPLEX_UNIT_DIP);
      amt.setGravity(CENTER);
      add(b, amt, W, 20);
      space(b, 6);
      View bar = new View(this);
      int accent = inc ? MINT : SKY;
      bar.setBackground(gradient(i == 5 ? accent : 0xff436680,
          i == 5 ? (inc ? 0xff269a76 : ACTION) : 0xff294358, 5, 0));
      add(b, bar, 17, 3 + (int) (80 * series[i] / max));
      space(b, 8);
      TextView tick = number(m.getMonthValue() + "月", 12, i == 5 ? accent : SUB);
      tick.setGravity(CENTER);
      add(b, tick, W, 21);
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
    hint(content, "柱图显示约数，点月份查看准确金额。转账不计入收支。");
  }
}
