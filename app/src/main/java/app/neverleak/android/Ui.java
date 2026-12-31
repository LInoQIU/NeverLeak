package app.neverleak.android;

import static android.view.Gravity.*;
import static android.view.ViewGroup.LayoutParams.*;

import android.animation.*;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.util.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;

abstract class Ui extends Activity {
  static final int W = MATCH_PARENT, H = WRAP_CONTENT;
  // Density-independent rhythm shared by screens and sheets. PanePlan owns responsive OUTER insets.
  static final int S4=4, S8=8, S12=12, S16=16, S24=24, HIT=48;
  static final int FIELD_RADIUS=12, CARD_RADIUS=18, SHEET_RADIUS=22;
  // Render-time UI roles for the single-task activity. Stable catalog colors and book data never use theme-mode IDs.
  static int BG = 0xff151f29,
      PANEL = 0xff1f2c39,
      FIELD = 0xff2b3a49,
      EDGE = 0xff304151,
      TEXT = 0xfff5f9ff,
      SUB = 0xff9caec0,
      DIM = 0xff8a9fb3,
      BLUE = 0xff36a9fa,
      SKY = 0xff60baff,
      MINT = 0xff50d8a0,
      AMBER = 0xffffb65b,
      RED = 0xffff767e,
      PURPLE = 0xffb39aff,
      INK = Color.WHITE,
      ACTION = 0xff229bec,
      BUTTON_PRIMARY = 0xff1573bd, // White normal-sized label: 4.98:1; accent and category colors unchanged.
      SELECTED = 0xff204464;
  // Color belongs to the category, never its position in a filtered list.
  static int expenseColor(String parent) {
    switch (parent) {
      case "餐饮": return 0xffff8425;
      case "交通": return 0xff3978ff;
      case "购物": return 0xfff456b2;
      case "居家": return 0xffac7855;
      case "数字服务": return 0xff737bff;
      case "校园": return 0xfff5ab98;
      case "娱乐": return 0xff9959f4;
      case "健康": return 0xfff34241;
      case "学习": return 0xffffcd28;
      case "人情": return 0xffae2959;
      case "旅行": return 0xff36caff;
      default: return 0xff8796a9;
    }
  }

  static final int[] INCOME_CHART = {
    MINT, 0xff39ad72, 0xff9beabf, 0xff36c792, 0xff71bc72, 0xffc1efad, 0xff4f9e86
  };
  static final String[] STYLES = {"微信", "储蓄卡", "现金", "存折", "钱包", "其他", "支付宝", "信用卡"};
  static final String[] EXAMPLES = {
    "微信 · 零钱", "招商银行 · 工资卡", "随身现金", "工商银行 · 存折", "云闪付 · 日用", "旅行备用金", "支付宝 · 余额", "中信信用卡 · 尾号 0628"
  };
  float den;
  boolean hidden, reduce, entering;
  Dialog sheet, picker;
  Toast toast;

  @Override
  public void onCreate(Bundle b) {
    Theme53.apply(this,Theme53.systemDark(getResources().getConfiguration()));
    setTheme(themeStyle53());
    super.onCreate(b);
    resolveLanguage();
    den = getResources().getDisplayMetrics().density;
    reduce = Vault.prefs(this).getBoolean("reduce", false);
  }

  final int themeStyle53() { return Theme53.style(); }
  final String themeTitle53() { return Theme53.title(Theme53.mode(this)); }
  final void chooseTheme53(Runnable after) { Theme53.choose(this, after); }

  // Do not recreate the Activity, re-open a ledger, or discard an unsaved draft on OS night changes.
  // A system transition while a dialog owns focus is applied once the user closes it.
  final void resolveTheme53(boolean explicit) {
    if (!explicit && (!hasWindowFocus() || (sheet != null && sheet.isShowing())
        || (picker != null && picker.isShowing()))) return;
    if (!Theme53.apply(this, Theme53.systemDark(getResources().getConfiguration()))) return;
    setTheme(themeStyle53());
    Theme53.bars(getWindow(),true);
    if (this instanceof MainActivity) Theme53.refreshChrome((MainActivity)this);
  }

  @Override public void onConfigurationChanged(android.content.res.Configuration cfg) {
    super.onConfigurationChanged(cfg);
    resolveTheme53(false);
  }
  @Override public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (focused) resolveTheme53(false);
  }

  String languageMode() { return Vault.prefs(this).getString("appLanguage", "system"); }

  boolean resolveLanguage() {
    boolean next = Lang.useEnglish(languageMode(), android.content.res.Resources.getSystem().getConfiguration().getLocales().get(0));
    boolean changed = next != Lang.en;
    Lang.en = next;
    return changed;
  }

  int dp(float n) {
    return Math.round(den * n);
  }

  int safeWidth, safeHeight;
  int hingeStart, hingeEnd;

  PanePlan layout;

  boolean dual() {
    return layout != null && layout.dual();
  }

  int paneWidth() {
    if (layout == null) return widthDp() - 26;
    int span = dual() ? Math.min(layout.master, layout.detail) : layout.master;
    return Math.round((span - 2 * layout.inset) / den);
  }

  boolean slim() {
    return paneWidth() < 310 || getResources().getConfiguration().fontScale > 1.2f;
  }

  boolean low() {
    return (safeHeight > 0 ? safeHeight : getResources().getConfiguration().screenHeightDp) < 440;
  }

  int widthDp() {
    if (safeWidth > 0) return safeWidth;
    return getResources().getConfiguration().screenWidthDp;
  }

  void scrollFeedback(View scroller) {
    scroller.setOverScrollMode(motion() ? View.OVER_SCROLL_IF_CONTENT_SCROLLS : View.OVER_SCROLL_NEVER);
  }

  boolean motion() {
    return !reduce && ValueAnimator.areAnimatorsEnabled();
  }

  static int alpha(int c, int a) {
    return c & 0xffffff | a << 24;
  }

  static String money(long n) {
    return DisplayAmount57.format(n, true, true, false);
  }

  static String fixed(long n) {
    return DisplayAmount57.format(n, true, false, true);
  }

  String cash(long n) {
    return hidden ? "••••" : (n < 0 ? "−" : "") + money(n);
  }

  String signed(long n) {
    return hidden ? "••••" : (n > 0 ? "+" : "") + cash(n);
  }

  static String uuid() {
    return UUID.randomUUID().toString().replace("-", "");
  }

  void note(String msg) {
    if (toast != null) toast.cancel();
    toast = Toast.makeText(this, msg, Toast.LENGTH_LONG);
    toast.show();
  }

  void tap() {
    getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
  }

  GradientDrawable box(int color, float radius, int line) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(Theme53.surfaceColor(color));
    g.setCornerRadius(dp(radius));
    if (line != 0) g.setStroke(Math.max(1, dp(.75f)), Theme53.surfaceColor(line));
    return g;
  }

  GradientDrawable gradient(int top, int bottom, int radius, int edge) {
    GradientDrawable g =
        new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {Theme53.surfaceColor(top), Theme53.surfaceColor(bottom)});
    g.setCornerRadius(dp(radius));
    if (edge != 0) g.setStroke(Math.max(1, dp(.75f)), edge);
    return g;
  }

  <T extends View> T act(T v, Runnable r) {
    if (r != null) {
      v.setOnClickListener(x -> r.run());
      if (v instanceof TextView || v instanceof ImageView) {
        v.setOnTouchListener(
            (target, e) -> {
              if (!motion()) return false;
              boolean down = e.getActionMasked() == MotionEvent.ACTION_DOWN;
              if (down
                  || e.getActionMasked() == MotionEvent.ACTION_UP
                  || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                float scale = down ? .956f : 1;
                target
                    .animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .setDuration(down ? 95 : 265)
                    .setInterpolator(
                        new android.view.animation.OvershootInterpolator(down ? 0 : 1.48f))
                    .start();
              }
              return false;
            });
      }
      // RippleDrawable may adopt the background inset as padding. Keep the content
      // spacing independent of the visible pill and its larger hit area.
      int left = v.getPaddingLeft(), right = v.getPaddingRight();
      int top = v.getPaddingTop(), bottom = v.getPaddingBottom();
      Drawable base = v.getBackground();
      v.setBackground(
          new RippleDrawable(
              ColorStateList.valueOf(0x248eccff), base, base == null ? box(-1, 14, 0) : null));
      v.setPadding(left, top, right, bottom);
    }
    return v;
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  LinearLayout col() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  LinearLayout row() {
    LinearLayout l = new LinearLayout(this);
    l.setBaselineAligned(false);
    l.setGravity(CENTER_VERTICAL);
    return l;
  }

  LinearLayout card() {
    LinearLayout l = col();
    l.setBackground(box(PANEL, CARD_RADIUS, 0));
    pad(l, S16, S4);
    return l;
  }

  // Center visible ink within the padded area after auto-sizing. Keep multiline,
  // styled and truncated text on Android's normal layout and baseline.
  private final class Caption extends TextView {
    private final Rect ink = new Rect();
    Caption() { super(Ui.this); }

    @Override protected void onDraw(Canvas canvas) {
      Layout layout = getLayout();
      CharSequence text = getText();
      if (layout == null || layout.getLineCount() != 1 || layout.getEllipsisCount(0) != 0
          || !(text instanceof String) || text.length() == 0
          || (getGravity() & VERTICAL_GRAVITY_MASK) != CENTER_VERTICAL) {
        super.onDraw(canvas);
        return;
      }
      String label = (String) text;
      getPaint().getTextBounds(label, 0, label.length(), ink);
      float center = (getHeight() + getCompoundPaddingTop() - getCompoundPaddingBottom()) * .5f;
      int dy = Math.round(center - getBaseline() - ink.exactCenterY());
      if (ink.isEmpty() || Math.abs(dy) > getTextSize() * .18f) dy = 0;
      int saved = canvas.save();
      canvas.translate(0, dy);
      super.onDraw(canvas);
      canvas.restoreToCount(saved);
    }
  }

  TextView txt(String title, float size, int color, boolean bold) {
    TextView v = new Caption();
    v.setTextColor(Theme53.inkColor(color));
    v.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
    v.setText(title);
    v.setGravity(CENTER_VERTICAL);
    v.setIncludeFontPadding(false);
    v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
    if (bold && size >= 17) v.setTypeface(Typeface.DEFAULT_BOLD);
    return v;
  }

  TextView one(String t, float size, int c, boolean b) {
    TextView v = txt(t, size, c, b);
    v.setMaxLines(1);
    v.setHorizontallyScrolling(false);
    v.setEllipsize(TextUtils.TruncateAt.END);
    return v;
  }

  TextView number(String content, float size, int color) {
    TextView v = one(content, size, color, true);
    v.setLetterSpacing(-.025f);
    v.setFontFeatureSettings("tnum");
    v.setAutoSizeTextTypeUniformWithConfiguration(
        10, Math.round(size), 1, TypedValue.COMPLEX_UNIT_SP);
    return v;
  }

  // Measure against this row, not the device width. A narrow reader can be
  // much smaller than half the display after the hinge and card insets.
  LinearLayout moneyRow(View description, String amount, int size, int color) {
    TextView price = number(amount, size, color);
    price.setGravity(END | CENTER_VERTICAL);
    price.setEllipsize(null);
    int maxPx = Math.round(size * getResources().getDisplayMetrics().scaledDensity);
    // Reserve breathing room for font rounding, fallback glyphs and separators.
    int natural = (int) Math.ceil(price.getPaint().measureText(amount)) + dp(8);
    price.setAutoSizeTextTypeUniformWithConfiguration(
        Math.min(dp(6), maxPx - 1), maxPx, 1, TypedValue.COMPLEX_UNIT_PX);
    LinearLayout pair = new LinearLayout(this) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec);
        boolean stack = available < natural + dp(94);
        setOrientation(stack ? VERTICAL : HORIZONTAL);
        LinearLayout.LayoutParams words = (LinearLayout.LayoutParams) description.getLayoutParams();
        words.width = stack ? W : 0;
        words.weight = stack ? 0 : 1;
        LinearLayout.LayoutParams value = (LinearLayout.LayoutParams) price.getLayoutParams();
        value.width = stack ? W : natural;
        value.leftMargin = stack ? 0 : dp(5);
        value.topMargin = stack ? dp(3) : 0;
        super.onMeasure(widthSpec, heightSpec);
      }
    };
    pair.setGravity(CENTER_VERTICAL);
    pair.setBaselineAligned(false);
    full(pair, description);
    pair.addView(price, new LinearLayout.LayoutParams(W, Math.max(dp(24), Math.round(maxPx*1.4f))));
    return pair;
  }

  ImageView icon(String name, int size, int color) {
    ImageView v = new ImageView(this);
    v.setImageResource(Icons.get(name));
    v.setColorFilter(Theme53.inkColor(color));
    v.setScaleType(ImageView.ScaleType.FIT_CENTER);
    v.setMinimumWidth(dp(size));
    v.setMinimumHeight(dp(size));
    return v;
  }

  ImageView tile(String name, int color, int size) {
    ImageView v = icon(name, size, Color.WHITE);
    float[] hsv = new float[3];
    Color.colorToHSV(color, hsv);
    hsv[1] = Math.min(1f, hsv[1] * 1.16f + .08f);
    hsv[2] = Math.min(.99f, hsv[2] + .055f);
    int top = Color.HSVToColor(hsv);
    hsv[2] *= .80f;
    hsv[1] = Math.min(1, hsv[1] + .11f);
    v.setBackground(gradient(top, Color.HSVToColor(hsv), (size + 1) / 2, 0));
    pad(v, Math.round(size * .24f), Math.round(size * .24f));
    return v;
  }

  ImageView control(String name, String desc, Runnable r) {
    ImageView v = icon(name, 40, TEXT);
    v.setContentDescription(desc);
    v.setBackground(box(PANEL, 22, 0));
    pad(v, 10, 10);
    return act(v, r);
  }

  void add(LinearLayout l, View v, int w, int h) {
    l.addView(v, new LinearLayout.LayoutParams(w < 0 ? w : dp(w), h < 0 ? h : dp(h)));
  }

  void full(LinearLayout l, View v) {
    add(l, v, W, H);
  }

  void grow(LinearLayout l, View v, int h) {
    l.addView(v, new LinearLayout.LayoutParams(0, h < 0 ? h : dp(h), 1));
  }

  void space(LinearLayout l, int size) {
    if (size > 0) add(l, new Space(this), size, size);
  }

  void divider(LinearLayout l) {
    View v = new View(this);
    v.setBackgroundColor(EDGE);
    l.addView(v, new LinearLayout.LayoutParams(W, 1));
  }

  TextView button(String t, boolean primary, Runnable r) {
    TextView v = txt(t, primary ? 16 : 14, primary ? INK : SKY, true);
    v.setGravity(CENTER);
    v.setMinHeight(dp(primary ? 50 : 48));
    StateListDrawable state = new StateListDrawable();
    state.addState(new int[]{-android.R.attr.state_enabled}, box(FIELD, primary?25:18, EDGE));
    state.addState(new int[]{android.R.attr.state_focused}, box(primary?BUTTON_PRIMARY:FIELD, primary?25:18, TEXT));
    state.addState(new int[0], box(primary?BUTTON_PRIMARY:FIELD, primary?25:18, 0));
    v.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},new int[]{SUB,primary?INK:SKY}));
    v.setBackground(state);
    pad(v, S12, S8);
    return act(v, r);
  }

  // Keep the 48 dp touch box even when the visible pill is smaller.
  // Gravity centers a font line, which includes its unused descender area.
  // Center the visible glyphs after Android has selected the final auto-size.
  TextView opticalCaption(String label, int tint) {
    TextView v = new Caption();
    v.setText(label);
    v.setGravity(CENTER);
    v.setTextColor(Theme53.inkColor(tint));
    v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    v.setIncludeFontPadding(false);
    v.setMaxLines(1);
    v.setFontFeatureSettings("tnum");
    v.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
    return v;
  }

  LinearLayout toolbarAction(String glyph, String label, Runnable action) {
    LinearLayout cell = row();
    cell.setGravity(CENTER);
    cell.setBackground(new InsetDrawable(box(SELECTED, 18, 0), 0, dp(6), 0, dp(6)));
    pad(cell, 10, 0);
    if (!glyph.isEmpty()) {
      add(cell, icon(glyph, 16, SKY), 16, 16);
      space(cell, 5);
    } else {
      cell.setBackground(new InsetDrawable(box(FIELD, 18, 0), 0, dp(6), 0, dp(6)));
      pad(cell, 14, 0);
    }
    TextView caption = opticalCaption(label, SKY);
    caption.setGravity(CENTER);
    add(cell, caption, Lang.en ? Math.max(34, Math.min(88, 8 * label.length())) : label.length() > 2 ? 60 : 32, 28);
    cell.setContentDescription(label);
    return act(cell, action);
  }

  TextView chip(String t, boolean active, Runnable r) {
    TextView v = one(t, 14, active ? SKY : 0xffc4d3df, true);
    v.setGravity(CENTER);
    v.setMinHeight(dp(38));
    v.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
    pad(v, slim() ? 5 : 9, 0);
    v.setBackground(box(active ? SELECTED : FIELD, 20, 0));
    return act(v, r);
  }

  LinearLayout line(String glyph, int tint, String title, String subtitle, Runnable r) {
    LinearLayout l = row();
    pad(l, 0, S12);
    l.setMinimumHeight(dp(64));
    add(l, tile(glyph, tint, 40), 40, 40);
    space(l, S12);
    LinearLayout t = col();
    full(t, txt(title, 15, TEXT, true));
    if (!subtitle.isEmpty()) {
      space(t, S4);
      full(t, txt(subtitle, 12, SUB, false));
    }
    grow(l, t, H);
    if (r != null) {
      space(l, 8);
      add(l, icon("right", 16, DIM), 16, 16);
    }
    return act(l, r);
  }

  void label(LinearLayout l, String s) {
    space(l, S16);
    full(l, txt(s, 13, SUB, true));
    space(l, S8);
  }

  void hint(LinearLayout l, String s) {
    space(l, S8);
    full(l, hintText(s));
  }

  TextView hintText(String s) {
    TextView v = txt(s, 13, SUB, false);
    v.setLineSpacing(dp(2), 1.08f);
    return v;
  }

  EditText edit(String hint, String value, int length) {
    EditText e = new EditText(this);
    e.setSingleLine(true);
    e.setHint(hint);
    e.setHintTextColor(SUB);
    e.setTextColor(TEXT);
    e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(length)});
    e.setTextSize(16);
    e.setText(value);
    e.setSelection(e.length());
    e.setBackground(box(FIELD, FIELD_RADIUS, 0));
    pad(e, S12, S12);
    e.setMinHeight(dp(HIT));
    e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    e.setSaveEnabled(false);
    return e;
  }

  EditText amount(String value, boolean signed) {
    // Ask for a numerical keyboard without allowing DigitsKeyListener to
    // silently strip a sign, decimal separator or pasted text before validation.
    EditText e = edit("0.00", value, 64);
    e.setFilters(new InputFilter[0]);
    e.setRawInputType(
        InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_FLAG_DECIMAL
            | (signed ? InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
    e.setTextSize(26);
    e.setTypeface(Typeface.DEFAULT_BOLD);
    e.setTextColor(SKY);
    e.setContentDescription(Lang.t("金额"));
    return e;
  }

  String amountText(EditText field) {
    String text = field.getText().toString().trim().replace('−', '-');
    // Only strip grouping in an unambiguous display-formatted value.
    // Otherwise the Rust validator sees the entire original input.
    if (text.length() <= 18 && text.matches("-?[0-9]{1,3}(,[0-9]{3}){1,3}[.][0-9]{2}"))
      return text.replace(",", "");
    return text;
  }

  void focus(EditText e) {
    e.postDelayed(
        () -> {
          if (e.isAttachedToWindow()) {
            e.requestFocus();
            e.setSelection(e.length());
            getSystemService(InputMethodManager.class)
                .showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
          }
        },
        180);
  }

  String isoDate(TextView target) {
    String visible = target.getText().toString();
    return visible.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ? visible : (String) target.getTag();
  }
  void showDate(TextView target, String iso) {
    target.setTag(iso);
    target.setText(Lang.en ? Lang.displayDate(LocalDate.parse(iso)) : iso);
  }
  void date(TextView target) {
    LocalDate day = LocalDate.parse(isoDate(target));
    android.content.res.Configuration config=new android.content.res.Configuration(getResources().getConfiguration());
    config.setLocale(Lang.locale());
    DatePickerDialog p =
        new DatePickerDialog(
            new ContextThemeWrapper(this, themeStyle53()) {{
              applyOverrideConfiguration(config);
            }},
            (a, y, m, d) -> showDate(target,LocalDate.of(y, m + 1, d).toString()),
            day.getYear(),
            day.getMonthValue() - 1,
            day.getDayOfMonth());
    p.getDatePicker().setMaxDate(System.currentTimeMillis());
    secure(p.getWindow());
    p.show();
  }

  boolean isLocked() {
    return Vault.prefs(this).getBoolean("lock", false);
  }

  void secure(Window w) {
    if (w != null && isLocked()) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    Theme53.bars(w,w==getWindow());
  }

  // Custom sheet owners also call this after clearing their dialog reference.
  void interactionFinished() {}

  void closePicker() {
    if (picker != null) {
      picker.dismiss();
      picker = null;
    }
  }

  void dismiss() {
    closePicker();
    if (sheet != null) {
      sheet.dismiss();
      sheet = null;
    }
  }

  // The footer stays reachable with the IME visible. Only the form body scrolls.
  Dialog panel(String title, LinearLayout body, String positive, Runnable submit) {
    return showPanel(title, body, null, positive, submit, false);
  }

  // Secondary panels own a separate window so an open editor keeps its input and focus.
  Dialog showPanel(
      String title, View body, View search, String positive, Runnable submit, boolean secondary) {
    return showPanel(title, body, search, positive, submit, secondary, null);
  }

  Dialog showPanel(String title, View body, View search, String positive, Runnable submit,
      boolean secondary, View footer) {
    return showPanel(title, body, search, positive, submit, secondary, footer, null);
  }

  Dialog showPanel(String title, View body, View search, String positive, Runnable submit,
      boolean secondary, View footer, View heading) {
    if (secondary) closePicker();
    else dismiss();
    Dialog d = new Dialog(this, Theme53.light()?android.R.style.Theme_Material_Light_Dialog_NoActionBar:android.R.style.Theme_Material_Dialog_NoActionBar);
    if (secondary) picker = d;
    else sheet = d;
    LinearLayout frame = col();
    frame.setBackground(box(PANEL, SHEET_RADIUS, 0));
    pad(frame, S16, S12);
    LinearLayout head = col();
    head.setGravity(CENTER_HORIZONTAL);
    View grip = new View(this);
    grip.setBackground(box(0xff526679, 3, 0));
    add(head, grip, 36, 4);
    space(head, S4);
    LinearLayout titleRow = row();
    // The panel already supplies S16 on both sides. Keep its title aligned to its body.
    titleRow.setTag("panel-title-row");
    if (heading == null) {
      TextView caption=txt(title,18,TEXT,true);
      caption.setMaxLines(2);caption.setEllipsize(TextUtils.TruncateAt.END);caption.setGravity(START|CENTER_VERTICAL);
      caption.setMinHeight(dp(48));grow(titleRow,caption,H);
    }
    else {
      d.setTitle(title);
      grow(titleRow, heading, 46);
      space(titleRow, 8);
    }
    ImageView close = control("close", Lang.t("关闭"), d::dismiss);
    // The visible disk remains 34dp with an 18dp glyph; the hit target is 48dp.
    close.setBackground(new RippleDrawable(ColorStateList.valueOf(0x248eccff),
        new InsetDrawable(box(FIELD,20,0),dp(7)),null));
    pad(close,15,15);
    add(titleRow,close,HIT,HIT);
    full(head, titleRow);
    full(frame, head);
    float[] origin = new float[1];
    head.setOnTouchListener(
        (view, event) -> {
          switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
              frame.animate().cancel();
              frame.setAlpha(1f);
              origin[0] = event.getRawY() - frame.getTranslationY();
              break;
            case MotionEvent.ACTION_MOVE:
              frame.setTranslationY(Math.max(0, event.getRawY() - origin[0]));
              break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
              if (event.getActionMasked() == MotionEvent.ACTION_UP
                  && frame.getTranslationY() > dp(60)) d.cancel();
              else if (motion()) frame.animate().translationY(0).setDuration(190).start();
              else frame.setTranslationY(0);
              break;
          }
          return true;
        });
    if (search != null) {
      full(frame, search);
      space(frame, S4);
    }
    space(frame, S4);
    if (body instanceof ListView) {
      frame.addView(body, new LinearLayout.LayoutParams(W, H, 1));
    } else {
      ScrollView scroll = new ScrollView(this);
      scroll.setVerticalScrollBarEnabled(false);
      scrollFeedback(scroll);
      scroll.addView(body, new FrameLayout.LayoutParams(W, H));
      frame.addView(scroll, new LinearLayout.LayoutParams(W, H, 1));
    }
    if (footer != null) full(frame, footer);
    if (positive != null) {
      space(frame, S8);
      full(frame, button(positive, true, submit));
      space(frame, S4);
    }
    d.setCanceledOnTouchOutside(true);
    d.setContentView(frame);
    Window w = d.getWindow();
    secure(w);
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.setDimAmount(secondary && sheet != null ? .32f : .48f);
    w.setWindowAnimations(motion() ? R.style.SheetMotion : 0);
    w.setSoftInputMode(
        WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);

    d.setOnDismissListener(
        x -> {
          if (sheet == d) sheet = null;
          if (picker == d) picker = null;
          interactionFinished();
        });
    d.show();
    sizeSheet();
    if (motion()) {
      frame.setTranslationY(dp(dual() ? 14 : 78));
      frame.setAlpha(.38f);
      frame
          .animate()
          .translationY(0)
          .alpha(1)
          .setInterpolator(new android.view.animation.PathInterpolator(.18f, .87f, .23f, 1f))
          .setDuration(290)
          .start();
    }
    return d;
  }

  void sizeSheet() {
    if (sheet != null) sizeSheet(sheet);
    if (picker != null) sizeSheet(picker);
  }

  void sizeSheet(Dialog dialog) {
    Window w = dialog.getWindow();
    boolean center = widthDp() >= 600;
    WindowManager.LayoutParams p = w.getAttributes();
    p.gravity = center ? CENTER : BOTTOM | CENTER_HORIZONTAL;
    p.y = center ? 0 : dp(6);
    int width = dp(widthDp());
    PanePlan plan = layout == null ? new PanePlan(width, den, 0, 0) : layout;
    p.width = plan.sheetWidth(width, den);
    p.x = plan.sheetOffset(width);
    p.height = H;
    w.setAttributes(p);
  }

  void confirm(String title, String detail, String yes, Runnable action) {
    LinearLayout content = col();
    TextView desc = txt(detail, 15, SUB, false);
    desc.setLineSpacing(dp(3), 1);
    pad(desc, 6, 8);
    full(content, desc);
    space(content, 10);
    boolean stack=widthDp()<340 || getResources().getConfiguration().fontScale>1.25f;
    LinearLayout buttons = stack?col():row();
    TextView cancel=button(Lang.t("取消"),false,this::closePicker);
    if(stack)full(buttons,cancel);else grow(buttons,cancel,H);
    space(buttons, S8);
    TextView ok =
        button(
            yes,
            true,
            () -> {
              closePicker();
              action.run();
            });
    if (yes.contains(Lang.t("删除")) || yes.contains(Lang.t("清空"))) ok.setBackground(box(0xffce4653, 24, 0));
    if(stack)full(buttons,ok);else grow(buttons,ok,H);
    full(content, buttons);
    showPanel(title, content, null, null, null, true);
  }

  LinearLayout option(
      String glyph, int tint, String title, String subtitle, String value, boolean selected) {
    LinearLayout line = row();
    line.setMinimumHeight(dp(subtitle.isEmpty() ? 56 : 68));
    pad(line, 9, 8);
    if (selected) line.setBackground(box(SELECTED, 16, 0));
    line.setSelected(selected);
    int size = subtitle.isEmpty() ? 34 : 42;
    add(line, tile(glyph, tint, size), size, size);
    space(line, 11);
    LinearLayout text = col();
    TextView optionTitle=txt(title,16,TEXT,true); optionTitle.setMaxLines(Lang.en ? 3 : 2); optionTitle.setEllipsize(TextUtils.TruncateAt.END);
    full(text,optionTitle);
    if (!subtitle.isEmpty()) {
      space(text, 4);
      TextView sub=txt(subtitle,13,selected ? Theme53.selectedSubtitle() : SUB,false); sub.setMaxLines(2); sub.setEllipsize(TextUtils.TruncateAt.END); full(text,sub);
    }
    grow(line, value == null ? text : moneyRow(text, value, 15, TEXT), H);
    space(line, 8);
    ImageView check = icon("check", 21, Color.WHITE);
    check.setBackground(box(ACTION, 12, 0));
    pad(check, 3, 3);
    check.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
    if (selected) check.setContentDescription(Lang.t("已选中"));
    add(line, check, 21, 21);
    return line;
  }

  void choose(
      String caption, String[] choices, int current, java.util.function.IntConsumer result) {
    LinearLayout list = col();
    String[] glyphs = {"list", "expense", "income", "转账"};
    int[] colors = {BLUE, AMBER, MINT, PURPLE};
    for (int i = 0; i < choices.length; i++) {
      int k = i;
      full(
          list,
          act(
              option(glyphs[i], colors[i], choices[i], "", null, i == current),
              () -> {
                tap();
                closePicker();
                result.accept(k);
              }));
    }
    showPanel(caption, list, null, null, null, true);
  }

  void columns(
      LinearLayout out, int n, int count, java.util.function.IntFunction<View> f, int height) {
    columns(out, n, count, f, height, 6, 7);
  }

  // A weighted MATCH_PARENT child's natural height cannot size a wrap-content row:
  // the fixed, square horizontal gap would become its only non-matching child.
  // Measure each option at its final width, then give every peer the tallest height.
  private LinearLayout equalOptionRow() {
    LinearLayout row = new LinearLayout(this) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        for (int i = 0; i < getChildCount(); i++) {
          LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) getChildAt(i).getLayoutParams();
          if (lp.weight > 0) lp.height = H;
        }
        super.onMeasure(widthSpec, heightSpec);
        int height = 0;
        for (int i = 0; i < getChildCount(); i++) {
          View child = getChildAt(i);
          if (((LinearLayout.LayoutParams) child.getLayoutParams()).weight > 0)
            height = Math.max(height, child.getMeasuredHeight());
        }
        for (int i = 0; i < getChildCount(); i++) {
          LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) getChildAt(i).getLayoutParams();
          if (lp.weight > 0) lp.height = height;
        }
        super.onMeasure(widthSpec, heightSpec);
      }
    };
    row.setOrientation(LinearLayout.HORIZONTAL);
    row.setBaselineAligned(false);
    row.setGravity(CENTER_VERTICAL);
    return row;
  }

  void columns(LinearLayout out, int n, int count, java.util.function.IntFunction<View> f,
      int height, int columnGap, int rowGap) {
    // Measure the live panel. A picker may stay open across a fold or split-screen drag.
    LinearLayout grid = new LinearLayout(this) {
      int last = -1;
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int available = View.MeasureSpec.getSize(widthSpec);
        float scale = Math.max(1f, getResources().getConfiguration().fontScale);
        int minCell = n == 3 ? 93 : n == 4 ? (Lang.en ? 72 : 62) : n == 6 ? (Lang.en ? 68 : 48) : 50;
        int cols = Math.max(1, Math.min(n, (available + dp(columnGap)) / Math.max(1, dp(minCell * scale + columnGap))));
        if (n == 6 && count == 12 && cols == 5) cols = 4;
        if (cols != last) {
          last = cols;
          removeAllViews();
          for (int i = 0; i < count; i += cols) {
            LinearLayout line = height == W ? equalOptionRow() : row();
            for (int j = 0; j < cols; j++) {
              if (j > 0) space(line, columnGap);
              grow(line, i + j < count ? f.apply(i + j) : new Space(Ui.this), height);
            }
            full(this, line);
            if (i + cols < count) space(this, rowGap);
          }
        }
        super.onMeasure(widthSpec, heightSpec);
      }
    };
    grid.setOrientation(LinearLayout.VERTICAL);
    full(out, grid);
  }
}
