package cn.xiaoyu.ledger;

import static android.view.Gravity.*;
import static cn.xiaoyu.ledger.Core.*;

import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;

abstract class Forms extends Session {
  final CategoryLibrary library = new CategoryLibrary(this);
  boolean budgetAlert;
  static final String[] TYPES = {"out", "in", "move"}, TITLES = {"支出", "收入", "转账"};

  void accountChooser(
      String title, List<String> ids, String current, java.util.function.IntConsumer result) {
    boolean payment = title.equals("默认付款账户");
    ListView list = new ListView(this);
    list.setDivider(null);
    list.setOverScrollMode(View.OVER_SCROLL_NEVER);
    list.setSelector(box(alpha(BLUE, 32), 16, 0));
    list.setDrawSelectorOnTop(true);
    list.setVerticalScrollBarEnabled(true);
    class Accounts extends BaseAdapter {
      final ArrayList<Integer> matches = new ArrayList<>();

      void search(String input) {
        String query = input.trim().toLowerCase(Locale.ROOT);
        matches.clear();
        for (int i = 0; i < ids.size(); i++) {
          String id = ids.get(i);
          JSONObject a = byId.get(id);
          String name =
              id.isEmpty() ? payment ? "沿用上次选择" : "全部账户" : name(id) + " " + STYLES[a.optInt("style")];
          if (name.toLowerCase(Locale.ROOT).contains(query)) matches.add(i);
        }
        notifyDataSetChanged();
      }

      public int getCount() {
        return Math.max(1, matches.size());
      }

      public Integer getItem(int i) {
        return matches.isEmpty() ? -1 : matches.get(i);
      }

      public long getItemId(int i) {
        return getItem(i);
      }

      public boolean areAllItemsEnabled() {
        return false;
      }

      public boolean isEnabled(int pos) {
        return !matches.isEmpty();
      }

      public View getView(int pos, View convert, ViewGroup parent) {
        if (matches.isEmpty()) {
          TextView empty = txt("没有找到相关账户", 15, SUB, false);
          empty.setGravity(CENTER);
          pad(empty, 12, 22);
          return empty;
        }
        String id = ids.get(getItem(pos));
        boolean selected = current.equals(id);
        if (id.isEmpty() && payment)
          return option("wallet", SKY, "沿用上次选择", "不固定付款账户", null, selected);
        if (id.isEmpty())
          return option(
              "wallet",
              BLUE,
              "全部账户",
              accounts.length() + " 个账户 · 总余额",
              cash(data.optLong("total")),
              selected);
        JSONObject a = byId.get(id);
        int style = a.optInt("style");
        return option(
            SYMBOLS[style],
            accountColor(a),
            name(id),
            STYLES[style] + (profile.archived(id) ? " · 已归档" :
                profile.payment().equals(id) ? " · 默认付款" : ""),
            cash(a.optLong("balance")),
            selected);
      }
    }
    Accounts adapter = new Accounts();
    adapter.search("");
    list.setAdapter(adapter);
    list.setOnItemClickListener(
        (parent, row, pos, key) -> {
          if (key < 0) return;
          tap();
          closePicker();
          result.accept((int) key);
        });
    EditText search = null;
    if (ids.size() >= 7) {
      search = edit("搜索名称、类型或尾号", "", 48);
      search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
      search.addTextChangedListener(
          new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            public void afterTextChanged(android.text.Editable s) {
              adapter.search(s.toString());
              list.setSelection(0);
            }
          });
    }
    showPanel(title, list, search, null, null, true);
    list.setSelection(Math.max(0, ids.indexOf(current) - (low() ? 0 : 2)));
  }

  String name(String id) {
    JSONObject a = byId.get(id);
    if (a == null) return "未选择";
    String tail = profile.account(id).optString("tail");
    return a.optString("name") + (hidden || tail.isEmpty() ? "" : " · " + tail);
  }

  int accountColor(JSONObject item) {
    int color = profile.account(item.optString("id")).optInt("color");
    return color == 0 ? TINTS[item.optInt("style")] : color;
  }

  void persistProfile(LocalProfile next, String message) {
    if (!profile.readable) { note("无法读取原有偏好，未覆盖"); return; }
    work(() -> {
      next.write(this);
      return next;
    }, updated -> {
      profile = updated;
      dismiss();
      refresh(false);
      note(message);
    }, this::note);
  }

  void setArchive(JSONObject a, boolean archived) {
    String id = a.optString("id");
    JSONObject item = profile.account(id);
    JSONObject updated = obj("tail", item.optString("tail"), "color", item.optInt("color"),
        "pin", false, "archived", archived);
    boolean wasDefault = profile.payment().equals(id);
    persistProfile(profile.change(id, updated, false), archived
        ? wasDefault ? "已归档，已取消默认付款账户" : "账户已归档" : "账户已恢复");
  }

  private void noActiveAccount() {
    if (accounts.length() == 0) {
      account(null);
      return;
    }
    LinearLayout actions = col();
    full(actions, line("folder", SKY, "恢复账户", "从已归档账户中选择", this::archiveList));
    divider(actions);
    full(actions, line("add", SKY, "添加账户", "创建新的记账账户", () -> account(null)));
    panel("所有账户都已归档", actions, null, null);
  }

  void archiveList() {
    List<String> ids = new ArrayList<>();
    for (int i = activeCount; i < accounts.length(); i++)
      ids.add(accounts.optJSONObject(i).optString("id"));
    accountChooser("已归档账户", ids, "", i -> details(byId.get(ids.get(i))));
  }

  void choosePayment() {
    if (activeCount == 0) { note("请先添加或恢复一个账户"); return; }
    List<String> ids = new ArrayList<>();
    ids.add("");
    for (int i = 0; i < activeCount; i++) ids.add(accounts.optJSONObject(i).optString("id"));
    accountChooser("默认付款账户", ids, profile.payment(), i -> {
      String id = i == 0 ? profile.payment() : ids.get(i);
      if (id.isEmpty()) return;
      persistProfile(profile.change(id, profile.account(id), i > 0), "已更新默认付款设置");
    });
  }

  private EditText tailField(String value) {
    EditText tail = edit("选填，最多 4 位数字", value, 4);
    tail.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    tail.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
    return tail;
  }

  void preferences(JSONObject a) {
    String id = a.optString("id");
    JSONObject item = profile.account(id);
    LinearLayout body = col();
    full(body, one(a.optString("name"), 16, TEXT, true));
    space(body, 12);
    EditText tail = tailField(item.optString("tail"));
    full(body, accountField("账户尾号", tail, null));
    space(body, 12);
    int[] color = {item.optInt("color")};
    int[] palette = {0, BLUE, 0xffad89ff, 0xffec839c, 0xffffac52, 0xff3bcbac, 0xff58bbd8, 0xff8c9bb5};
    String[] names = {"跟随类型", "蓝", "紫", "粉", "橙", "青", "天蓝", "灰"};
    LinearLayout colors = col();
    full(body, colors);
    boolean[] flags = {profile.pinned(id), profile.payment().equals(id)};
    LinearLayout options = row();
    space(body, 12);
    full(body, options);
    Runnable redraw = new Runnable() {
      public void run() {
        colors.removeAllViews();
        columns(colors, 4, palette.length, i -> {
          int tint = i == 0 ? TINTS[a.optInt("style")] : palette[i];
          boolean chosen = palette[i] == color[0];
          LinearLayout cell = col();
          cell.setGravity(CENTER);
          cell.setBackground(box(chosen ? alpha(tint, 42) : FIELD, 14, chosen ? tint : 0));
          cell.setSelected(chosen);
          cell.setContentDescription(names[i] + (chosen ? "，已选择" : ""));
          add(cell, tile(SYMBOLS[a.optInt("style")], tint, 32), 32, 32);
          return act(cell, () -> { color[0] = palette[i]; run(); });
        }, 50);
        options.removeAllViews();
        for (int n = 0; n < 2; n++) {
          int k = n;
          if (n != 0) space(options, 8);
          TextView option = chip(k == 0 ? "置顶" : "默认付款", flags[k], () -> {
            flags[k] = !flags[k];
            run();
          });
          option.setSelected(flags[k]);
          if (flags[k]) option.setBackground(box(SELECTED, 22, SKY));
          grow(options, option, 48);
        }
      }
    };
    redraw.run();
    hint(body, "第一种颜色跟随账户类型。偏好仅保存在本机，临时改选付款账户不会改变默认设置。");
    space(body, 10);
    full(body, accountAction("folder", "归档账户", SUB, () ->
        confirm("归档此账户？", "当前余额 " + cash(a.optLong("balance"))
            + " 仍计入总资产。历史流水保留，新记账时隐藏此账户，置顶和默认付款将取消。",
            "确认归档", () -> setArchive(a, true))));
    panel("账户偏好", body, "保存偏好", () -> {
      String digits = tail.getText().toString();
      if (!digits.matches("[0-9]{0,4}")) { note("请输入最多 4 位数字"); return; }
      persistProfile(profile.change(id, obj("tail", digits, "color", color[0], "pin", flags[0]),
          flags[1]), "账户偏好已保存");
    });
  }

  String dateText(String d) {
    LocalDate x = LocalDate.parse(d);
    return x.equals(day)
        ? "今天"
        : x.equals(day.minusDays(1))
            ? "昨天"
            : (x.getYear() == day.getYear() ? "" : x.getYear() + "年")
                + x.getMonthValue()
                + "月"
                + x.getDayOfMonth()
                + "日";
  }

  String monthText() {
    return month.getYear() + " 年 " + month.getMonthValue() + " 月";
  }

  void list(String acc, String type, String cat, boolean anytime) {
    dismiss();
    reset();
    filter = acc;
    kind = type;
    category = cat;
    all = anytime;
    page = 1;
    refresh(true);
  }

  static final int FIRST_YEAR = 1900, LAST_YEAR = 2099;

  void chooseMonth(YearMonth value, boolean everything) {
    onDay = "";
    month = value;
    all = everything;
    offset = 0;
    dismiss();
    refresh(true);
  }

  void monthPicker() {
    LinearLayout layout = col(), top = row(), grid = col();
    class CalendarPanel {
      int year = Math.max(FIRST_YEAR, Math.min(LAST_YEAR, month.getYear()));
      boolean years;
      int yearPage;
      final TextView title = chip("", false, () -> { years = !years; yearPage = FIRST_YEAR + (year - FIRST_YEAR) / 20 * 20; draw(); });
      final ImageView left = control("left", "上一年", () -> step(-1));
      final ImageView right = control("right", "下一年", () -> step(1));

      int start() { return yearPage; }
      boolean can(int d) {
        return years ? (d < 0 ? start() > FIRST_YEAR : start() + 20 <= LAST_YEAR)
                     : (d < 0 ? year > FIRST_YEAR : year < LAST_YEAR);
      }
      void step(int d) {
        if (!can(d)) return;
        if (years) yearPage += d * 20;
        else year += d;
        draw();
      }
      void arrow(ImageView icon, int d) {
        boolean enabled = can(d);
        icon.setEnabled(enabled);
        icon.setClickable(enabled);
        icon.setAlpha(enabled ? 1f : .28f);
        icon.setBackground(box(FIELD, 24, 0));
        icon.setContentDescription((d < 0 ? "上" : "下") + (years ? "一组年份" : "一年"));
      }
      TextView cell(String text, boolean selected, boolean current, Runnable click) {
        TextView item = chip(text, selected, click);
        item.setSelected(selected);
        item.setTextColor(selected ? Color.WHITE : current ? SKY : TEXT);
        item.setBackground(box(selected ? 0xff216da6 : FIELD, 15,
            selected ? alpha(SKY, 144) : current ? alpha(SKY, 160) : 0));
        return item;
      }
      void draw() {
        arrow(left, -1);
        arrow(right, 1);
        title.setText(years ? start() + " – " + (start() + 19) : year + " 年");
        android.graphics.drawable.Drawable arrow = getDrawable(Icons.get("down")).mutate();
        arrow.setTint(SKY);
        arrow.setBounds(0, 0, dp(16), dp(16));
        title.setCompoundDrawables(null, null, years ? null : arrow, null);
        title.setPadding(dp(years ? 8 : 24), 0, dp(8), 0);
        title.setContentDescription(years ? "返回月份" : year + " 年，选择年份");
        title.setTextColor(SKY);
        title.setBackground(box(alpha(BLUE, 24), 22, 0));
        title.setAutoSizeTextTypeUniformWithConfiguration(11, 17, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        YearMonth now = YearMonth.now();
        boolean exact = page != 1 || (!all && onDay.isEmpty());
        grid.removeAllViews();
        if (years) {
          int base = start();
          columns(grid, 4, 20, i -> {
            int y = base + i;
            return cell(Integer.toString(y), y == year, y == now.getYear(),
                () -> { year = y; years = false; draw(); });
          }, 46);
        } else {
          int shown = year;
          columns(grid, 3, 12, i -> {
            YearMonth m = YearMonth.of(shown, i + 1);
            TextView v = cell((i + 1) + " 月", exact && m.equals(month), m.equals(now),
                () -> chooseMonth(m, false));
            v.setContentDescription(shown + " 年 " + (i + 1) + " 月" + (m.equals(now) ? "，本月" : ""));
            return v;
          }, 48);
        }
      }
    }
    CalendarPanel c = new CalendarPanel();
    space(layout, 6);
    add(top, c.left, 46, 46);
    space(top, 12);
    grow(top, c.title, 46);
    space(top, 12);
    add(top, c.right, 46, 46);
    full(layout, top);
    space(layout, 14);
    full(layout, grid);
    c.draw();
    LinearLayout footer = col();
    space(footer, 14);
    divider(footer);
    space(footer, 12);
    LinearLayout shortcuts = row();
    if (page == 1) {
      grow(shortcuts, chip("全部日期", all, () -> chooseMonth(month, true)), 48);
      space(shortcuts, 10);
    }
    grow(shortcuts, button("回到本月", true, () -> chooseMonth(YearMonth.now(), false)), 48);
    full(footer, shortcuts);
    space(footer, 4);
    showPanel(page == 1 ? "日期范围" : "选择月份", layout, null, null, null, false, footer);
  }

  void budget() {
    long old = data.optLong("budget");
    LinearLayout body = col();
    label(body, "支出上限 · 元");
    EditText value = amount(old == 0 ? "" : fixed(old), false);
    full(body, value);
    hint(body, "按所有账户本月支出计算。转账不占预算。");
    if (old > 0) {
      space(body, 13);
      full(
          body,
          button(
              "移除预算", false, () -> save(obj("op", "delete", "id", "b/" + month), "预算已移除", null)));
    }
    panel(
        monthText() + "预算",
        body,
        "保存预算",
        () ->
            save(
                obj("op", "budget", "id", month.toString(), "amount", amountText(value)),
                "预算已更新",
                null));
    focus(value);
  }

  // Base the two-column layout on the actual sheet, including split-screen and fold changes.
  LinearLayout accountField(String title, TextView value, View trailing) {
    TextView label = txt(title, 14, SUB, false);
    value.setId(View.generateViewId());
    label.setLabelFor(value.getId());
    value.setGravity(START | CENTER_VERTICAL);
    value.setMinimumHeight(dp(52));
    value.setIncludeFontPadding(false);
    value.setBackground(null);
    pad(value, 0, 8);
    LinearLayout controls = row();
    controls.setBaselineAligned(false);
    grow(controls, value, H);
    if (trailing != null) add(controls, trailing, 48, 48);
    LinearLayout field = new LinearLayout(this) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        float scale = getResources().getConfiguration().fontScale;
        boolean stack = MeasureSpec.getSize(widthSpec) < dp(278 * Math.max(1f, scale));
        setOrientation(stack ? VERTICAL : HORIZONTAL);
        LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) label.getLayoutParams();
        l.width = stack ? W : dp(80 * Math.max(1f, scale));
        l.topMargin = stack ? dp(10) : 0;
        LinearLayout.LayoutParams c = (LinearLayout.LayoutParams) controls.getLayoutParams();
        c.width = stack ? W : 0;
        c.weight = stack ? 0 : 1;
        super.onMeasure(widthSpec, heightSpec);
      }
    };
    field.setGravity(CENTER_VERTICAL);
    field.setBaselineAligned(false);
    field.setPadding(dp(14), 0, dp(trailing == null ? 14 : 4), 0);
    full(field, label);
    full(field, controls);
    return field;
  }

  LinearLayout accountAction(String glyph, String title, int color, Runnable action) {
    LinearLayout item = row();
    item.setMinimumHeight(dp(50));
    pad(item, 14, 9);
    add(item, icon(glyph, 20, color), 20, 20);
    space(item, 10);
    grow(item, txt(title, 15, color == RED ? RED : TEXT, true), H);
    add(item, icon("right", 15, DIM), 15, 15);
    return act(item, action);
  }

  void accountDivider(LinearLayout group) {
    View rule = new View(this);
    rule.setBackgroundColor(alpha(TEXT, 24));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(W, 1);
    p.setMargins(dp(14), 0, dp(14), 0);
    group.addView(rule, p);
  }

  void account(JSONObject original) {
    boolean fresh = original == null;
    JSONObject existing = fresh ? obj() : original;
    String key = existing.optString("id", uuid());
    int[] style = {existing.optInt("style", 0)};
    LinearLayout body = col(), swatches = col();
    space(body, 6);
    full(body, txt("账户类型", 13, SUB, true));
    space(body, 7);
    full(body, swatches);
    space(body, 14);
    LinearLayout fields = col();
    fields.setBackground(box(FIELD, 15, 0));
    fields.setClipToOutline(true);
    full(body, fields);
    EditText name = edit("例如 " + EXAMPLES[style[0]], existing.optString("name"), 28);
    name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
    full(fields, accountField("账户名称", name, null));
    Runnable redraw =
        new Runnable() {
          public void run() {
            name.setHint("例如 " + EXAMPLES[style[0]]);
            swatches.removeAllViews();
            int[] order = {0, 6, 1, 7, 3, 2, 4, 5};
            columns(
                swatches,
                4,
                8,
                index -> {
                  int n = order[index];
                  boolean chosen = n == style[0];
                  LinearLayout l = col();
                  l.setGravity(CENTER);
                  l.setBackground(
                      box(chosen ? alpha(TINTS[n], 26) : FIELD, 14, chosen ? TINTS[n] : EDGE));
                  add(l, icon(SYMBOLS[n], 22, TINTS[n]), 22, 22);
                  space(l, 5);
                  TextView type = one(STYLES[n], 12, chosen ? TEXT : SUB, chosen);
                  type.setGravity(CENTER);
                  type.setAutoSizeTextTypeUniformWithConfiguration(8, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
                  add(l, type, W, 19);
                  return act(
                      l,
                      () -> {
                        style[0] = n;
                        run();
                      });
                },
                64);
          }
        };
    redraw.run();
    accountDivider(fields);
    TextView date = number(existing.optString("start", day.toString()), 16, TEXT);
    date.setTypeface(Typeface.DEFAULT);
    ImageView calendar = icon("calendar", 20, SKY);
    pad(calendar, 14, 14);
    full(fields, act(accountField("开始日期", date, calendar), () -> date(date)));
    accountDivider(fields);
    EditText value = amount(fresh ? "" : fixed(existing.optLong("base")), true);
    value.setTextSize(18);
    value.setContentDescription("起始余额，单位元");
    value.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    TextView plus = txt("±", 21, SKY, true);
    plus.setGravity(CENTER);
    plus.setBackground(box(Color.TRANSPARENT, 24, 0));
    plus.setContentDescription("切换余额正负号");
    act(plus, () -> {
      String str = amountText(value);
      value.setText(str.startsWith("-") ? str.substring(1) : "-" + str);
      value.setSelection(value.length());
    });
    full(fields, accountField("起始余额", value, plus));
    EditText tail = fresh && profile.readable ? tailField("") : null;
    if (tail != null) {
      accountDivider(fields);
      full(fields, accountField("本机尾号", tail, null));
      value.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
    }
    name.setNextFocusForwardId(value.getId());
    name.setNextFocusDownId(value.getId());
    TextView help = txt("填写开始日首笔流水前的余额（元）。\n负债可填负数，留空按 0 计算。", 12, SUB, false);
    help.setLineSpacing(dp(2), 1f);
    help.setPadding(dp(4), dp(8), dp(4), dp(3));
    full(body, help);
    if (!fresh) {
      space(body, 11);
      LinearLayout actions = col();
      actions.setBackground(box(FIELD, 15, 0));
      actions.setClipToOutline(true);
      full(actions, accountAction("list", "管理关联流水", SKY, () -> list(key, "", "", true)));
      accountDivider(actions);
      full(actions, accountAction("trash", "删除账户", RED,
          () -> confirm("删除账户？", "有关联流水时无法删除。可先在「管理关联流水」中批量处理。",
              "删除", () -> save(obj("op", "delete", "id", "a/" + key),
                  profile.payment().equals(key) ? "账户已删除，请重新选择默认付款账户" : "账户已删除",
                  () -> {
                    reset();
                    if (profile.readable) updateLocal(profile.change(key, null, false), "账户已删除，本机偏好清理失败");
                  }))));
      full(body, actions);
    }
    panel(
        fresh ? "添加账户" : "编辑账户",
        body,
        fresh ? "创建账户" : "保存修改",
        () -> {
          String start = date.getText().toString();
          String digits = tail == null ? "" : tail.getText().toString();
          if (!digits.matches("[0-9]{0,4}")) { note("尾号仅支持数字"); return; }
          save(
              obj(
                  "op",
                  "account",
                  "name",
                  name.getText().toString(),
                  "id",
                  key,
                  "amount",
                  amountText(value),
                  "day",
                  start,
                  "style",
                  style[0]),
              fresh ? "账户已创建" : "账户已更新",
              () -> {
                if (fresh) {
                  if (!digits.isEmpty()) updateLocal(profile.change(key, obj("tail", digits), false),
                      "账户已创建，尾号未能保存");
                  reset();
                  onDay = "";
                  month = YearMonth.from(LocalDate.parse(start));
                  if (page != 3) page = 0;
                }
              });
        });
  }

  void details(JSONObject a) {
    String id = a.optString("id");
    LinearLayout body = col();
    label(body, STYLES[a.optInt("style")] + "  ·  当前余额  ·  CNY");
    full(body, number(cash(a.optLong("balance")), 31, TEXT));
    hint(body, a.optString("start") + " 起　期初余额 " + cash(a.optLong("base")));
    space(body, 10);
    full(body, line("list", BLUE, "账户流水", "全部日期 · 支持多选删除", () -> list(id, "", "", true)));
    divider(body);
    if (profile.archived(id)) {
      hint(body, "已归档 · 余额仍计入总资产");
      panel(name(id), body, "恢复账户", () -> setArchive(a, false));
      return;
    }
    if (activeCount > 1) {
      full(body, line("转账", PURPLE, "转出", "转到另一个账户", () -> transferFrom(id)));
      divider(body);
    }
    full(body, line("edit", MINT, "编辑账户", "名称、类型、起始日与余额", () -> account(a)));
    divider(body);
    full(body, line("wallet", PURPLE, "账户偏好", "置顶、默认付款、尾号、颜色与归档", () -> preferences(a)));
    panel(name(id), body, "用此账户记账", () -> transaction(null, id, false));
  }

  // Income and expenses both have an "其他" category. Resolve the type first.
  int colorFor(String kind, String category) {
    if ("in".equals(kind)) return library.color(kind, category, MINT);
    if ("move".equals(kind)) return PURPLE;
    return library.color(kind, category, expenseColor(parentCat(category)));
  }

  static String parentCat(String key) {
    int pos = key.indexOf('·');
    return pos < 0 ? key : key.substring(0, pos);
  }

  static List<String> detailsOf(String key) {
    int pos = key.indexOf('·');
    return pos < 0 ? Collections.emptyList() : Arrays.asList(key.substring(pos + 1).split("、"));
  }

  static boolean matchesCategory(String filter, String value) {
    return filter.isEmpty() || filter.equals(parentCat(value)) ||
        (parentCat(filter).equals(parentCat(value)) &&
         !Collections.disjoint(detailsOf(filter), detailsOf(value)));
  }

  LinearLayout categoryHeading(String title, Runnable search) {
    LinearLayout line = row();
    grow(line, one(title, 13, SUB, true), 42);
    LinearLayout button = row();
    pad(button, 8, 0);
    add(button, icon("search", 16, SKY), 16, 16);
    space(button, 5);
    add(button, one("搜索分类", 13, SKY, true), H, 42);
    add(line, act(button, search), H, 42);
    return line;
  }

  void categoryGrid(LinearLayout host, String type, String selected, boolean filtering,
                    java.util.function.Consumer<String> choose) {
    List<String> groups = library.keys(type, "", filtering);
    columns(host, 6, groups.size(), i -> {
      String group = groups.get(i);
      String shown = library.name(type, group);
      boolean active = group.equals(parentCat(selected));
      int tint = colorFor(type, group);
      LinearLayout cell = col();
      cell.setGravity(CENTER);
      cell.setSelected(active);
      cell.setContentDescription(shown + (active ? "，已选中" : ""));
      cell.setBackground(box(active ? alpha(tint, 40) : FIELD, 14, active ? tint : 0));
      add(cell, icon(library.glyph(type, group), 21, tint), 21, 21);
      space(cell, 4);
      TextView label = one(shown, 12, active ? TEXT : SUB, active);
      label.setGravity(CENTER);
      label.setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
      add(cell, label, W, 19);
      return act(cell, () -> choose.accept(group));
    }, 54);
  }

  void pickDetail(String type, String group, String current, boolean filtering,
                  java.util.function.Consumer<String> done) {
    String direction = type.equals("out") ? "支出" : "收入";
    EditText field = edit("搜索全部" + direction + "分类、别名或拼音", "", 40);
    field.setTextSize(14);
    field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    LinearLayout searchBar = row();
    searchBar.setBackground(box(FIELD, 15, 0));
    field.setBackground(null);
    grow(searchBar, field, H);
    ImageView clear = control("close", "清空搜索", () -> field.setText(""));
    clear.setVisibility(View.GONE);
    add(searchBar, clear, 44, 44);
    // Keep the search field still as results change. The window can shrink for the IME.
    ListView list = new ListView(this) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int max = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED
            ? dp(460) : MeasureSpec.getSize(heightSpec);
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(Math.min(dp(460), max), MeasureSpec.EXACTLY));
      }
    };
    list.setDivider(null);
    list.setSelector(android.R.color.transparent);
    list.setOverScrollMode(View.OVER_SCROLL_NEVER);
    LinearLayout head = col();
    full(head, searchBar);
    TextView summary = number("", 13, SKY);
    summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    pad(summary, 4, 0);
    add(head, summary, W, 34);
    class Results extends BaseAdapter {
      final ArrayList<java.util.function.Supplier<View>> lines = new ArrayList<>();
      int generation;
      String status = "正在加载分类…";
      Dialog window;

      public int getCount() { return Math.max(1, lines.size()); }
      public Object getItem(int pos) { return pos; }
      public long getItemId(int pos) { return pos; }
      // Rows contain their own buttons. Disabling adapter rows would also disable result taps.
      public View getView(int pos, View recycled, ViewGroup parent) {
        if (!lines.isEmpty()) return lines.get(pos).get();
        TextView message = txt(status, 14, SUB, false);
        message.setGravity(CENTER);
        pad(message, 10, 30);
        return message;
      }
      // Draft stays private until Done. Searching, scrolling or closing cannot
      // mutate the editor or the active ledger filter.
      String root = group.isEmpty() ? parentCat(current) : group;
      final Set<String> chosen = new TreeSet<>();
      final TextView apply = button("完成", true, this::confirmChoice);
      Results() { if (root.equals(parentCat(current))) chosen.addAll(detailsOf(current)); }
      String key() {
        return chosen.isEmpty() ? root : root + "·" + String.join("、", chosen);
      }
      boolean marked(String option) {
        return root.equals(parentCat(option)) && (option.equals(root)
            ? chosen.isEmpty() : chosen.contains(option.substring(option.indexOf('·')+1)));
      }
      void updateSummary() {
        apply.setEnabled(!root.isEmpty());
        apply.setAlpha(root.isEmpty() ? .45f : 1f);
        String shown = library.name(type, root);
        apply.setSingleLine();
        apply.setEllipsize(android.text.TextUtils.TruncateAt.END);
        apply.setText(root.isEmpty() || !chosen.isEmpty() ? "完成" : (filtering ? "全部" : "仅记") + shown);
        summary.setText(root.isEmpty() ? "同一大类下最多选 3 项" : chosen.isEmpty()
            ? (filtering ? "全部" + shown : shown + " · 不细分")
            : shown + "   " + chosen.size() + "/3   " + library.title(type, key()).substring(shown.length()+1).replace("AI服务", "AI 服务"));
      }
      void confirmChoice() {
        if (picker != window || !window.isShowing()) return;
        if (root.isEmpty()) { note("请选择分类"); return; }
        String choice = key();
        closePicker();
        done.accept(choice);
      }
      void commit(String option) {
        if (picker != window || !window.isShowing() || lines.isEmpty()) return;
        String target = parentCat(option);
        if (!root.equals(target)) {
          chosen.clear();
          root = target;
        }
        if (target.equals(option)) chosen.clear();
        else {
          String name = option.substring(option.indexOf('·') + 1);
          if (!chosen.remove(name)) {
            if (chosen.size() == 3) { note("最多选择 3 项，请先取消一项"); return; }
            chosen.add(name);
          }
        }
        tap();
        updateSummary();
        notifyDataSetChanged();
      }
      View result(JSONArray item, boolean browsing) {
        String root = item.optString(0), section = item.optString(1), name = item.optString(2);
        boolean whole = section.equals("-");
        String key = whole ? root : root + "·" + name;
        String shown = library.name(type, root);
        String title = whole ? (filtering ? "全部" + shown : "不细分 · " + shown)
            : library.name(type, key).replace("AI服务", "AI 服务");
        String sub = whole ? (filtering ? "包括未细分和所有细分" : "仅记录大类")
            : shown + " · " + section;
        return act(option(library.glyph(type, key), colorFor(type, key), title, browsing ? "" : sub,
                          null, marked(key)), () -> commit(key));
      }
      void display(JSONArray items, boolean browsing) {
        lines.clear();
        status = "没有匹配的分类，试试更短的词或拼音";
        for (int i = 0; i < items.length();) {
          JSONArray item = items.optJSONArray(i);
          String section = item.optString(1);
          if (!browsing || section.equals("-")) {
            lines.add(() -> result(item, browsing));
            i++;
            continue;
          }
          int start = i;
          while (i < items.length() && items.optJSONArray(i).optString(1).equals(section)) i++;
          int size = i - start;
          lines.add(() -> {
            LinearLayout part = col();
            label(part, section);
            int n = group.equals("数字服务") && size % 2 == 0 ? (paneWidth() >= 420 ? 4 : 2) : 3;
            columns(part, n, size, index -> {
              String name = items.optJSONArray(start + index).optString(2);
              String key = group + "·" + name;
              boolean active = marked(key);
              TextView v = chip(library.name(type, key).replace("AI服务", "AI 服务"), active, () -> commit(key));
              v.setSelected(active);
              pad(v, 4, 4);
              if (active) {
                int tint = colorFor(type, key);
                v.setBackground(box(alpha(tint, 42), 18, tint));
                v.setTextColor(TEXT);
              }
              return v;
            }, 46);
            space(part, 5);
            return part;
          });
        }
        notifyDataSetChanged();
        list.setSelection(0);
      }
      void search(String text) {
        int ticket = ++generation;
        clear.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        String term = text.trim();
        lines.clear();
        status = "正在查找…";
        if (term.isEmpty() && group.isEmpty()) {
          lines.add(() -> {
            LinearLayout roots = col();
            label(roots, direction + "分类");
            categoryGrid(roots, type, key(), filtering, target -> pickDetail(type, target, key(), filtering, done));
            return roots;
          });
          notifyDataSetChanged();
          return;
        }
        notifyDataSetChanged();
        field.postDelayed(() -> {
          if (ticket != generation || picker != window) return;
          WORK.execute(() -> {
            try {
              JSONArray items = ask(obj("op", "pickCategory", "filtering", filtering, "kind", type, "group", group, "q", term),
                                    EMPTY).getJSONArray("items");
              runOnUiThread(() -> {
                if (ticket == generation && picker == window) display(items, term.isEmpty());
              });
            } catch (Exception error) {
              runOnUiThread(() -> {
                if (ticket != generation || picker != window) return;
                status = "分类加载失败，请关闭后重试";
                notifyDataSetChanged();
              });
            }
          });
        }, term.isEmpty() ? 0 : 90);
      }
    }
    Results results = new Results();
    if (!filtering) {
      String create = group.isEmpty() ? "新建大类" : "新建细分";
      add(searchBar, control("add", create, () -> {
        Set<String> prior = new TreeSet<>(results.chosen);
        if (!group.isEmpty() && group.equals(results.root) && prior.size() == 3) {
          note("最多选择 3 项，请先取消一项");
          return;
        }
        library.edit(type, group, "", key -> {
          if (group.isEmpty() || !group.equals(results.root)) done.accept(key);
          else {
            prior.addAll(detailsOf(key));
            done.accept(group + "·" + String.join("、", prior));
          }
        });
      }), 44, 44);
    }
    list.setItemsCanFocus(true);
    list.setAdapter(results);
    field.addTextChangedListener(new android.text.TextWatcher() {
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
      public void onTextChanged(CharSequence s, int start, int before, int count) {}
      public void afterTextChanged(android.text.Editable s) { results.search(s.toString()); }
    });
    field.setOnEditorActionListener((v, action, event) -> {
      getSystemService(android.view.inputmethod.InputMethodManager.class)
          .hideSoftInputFromWindow(field.getWindowToken(), 0);
      return true;
    });
    results.window = showPanel(group.isEmpty() ? "搜索" + direction + "分类" : library.name(type, group) + "细分",
                               list, head, null, null, true, results.apply);
    results.updateSummary();
    results.search("");
    if (group.isEmpty()) focus(field);
  }

  void transaction(JSONObject existing, String chosen, boolean copy) {
    if ((existing == null || copy) && activeCount == 0) {
      noActiveAccount();
      return;
    }
    if (copy && (!active(existing.optString("a")) ||
        "move".equals(existing.optString("kind")) && !active(existing.optString("b")))) {
      note("请先恢复已归档账户，再复制流水");
      return;
    }
    new Editor(existing, chosen, copy).show();
  }

  void transferFrom(String id) {
    Editor editor = new Editor(null, id, false);
    editor.type = "move";
    editor.cat = "转账";
    editor.show();
  }

  void quickEntry(String type, boolean today) {
    if (activeCount == 0) {
      noActiveAccount();
      return;
    }
    if (type.equals("move") && activeCount < 2) {
      note("请先添加第二个账户");
      return;
    }
    Editor editor = new Editor(null, "", false);
    editor.type = type;
    editor.cat = type.equals("move") ? "转账" : "";
    if (type.equals("out") && active(profile.payment()) && (today || !active(filter)))
      editor.from = profile.payment();
    editor.today = today;
    editor.show();
  }

  private Editor openEditor;
  private View undoBar;

  @Override public void onSaveInstanceState(android.os.Bundle state) {
    super.onSaveInstanceState(state);
    Editor e = openEditor;
    if (saving || e == null || sheet == null || e.window != sheet || !sheet.isShowing() || e.editMode) return;
    if (e.amount.length() == 0 && e.noteField.length() == 0 && e.cat.isEmpty()) return;
    JSONObject draft = obj("type", e.type, "cat", e.cat, "a", e.from, "b", e.to,
        "date", e.date.getText().toString(), "note", e.noteField.getText().toString(),
        "expression", e.amount.getText().toString());
    try {
      if (draft.toString().length() <= 4096)
        state.putByteArray("entryDraft", Vault.seal(draft.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (Exception failed) {
      // Never put plaintext form contents into the system bundle.
      state.remove("entryDraft");
    }
  }

  boolean restoreDraft(JSONObject draft) {
    String from = draft.optString("a"), to = draft.optString("b"), type = draft.optString("type");
    if (!active(from) || type.equals("move") && !active(to)) {
      note("草稿账户已不可用，请重新选择");
      return false;
    }
    Editor e = new Editor(null, from, false);
    e.type = type;
    e.to = to;
    e.cat = draft.optString("cat");
    if (!library.available(type, e.cat)) {
      e.cat = "";
      note("原分类不可用，请重新选择分类");
    }
    e.show();
    e.date.setText(draft.optString("date"));
    e.noteField.setText(draft.optString("note"));
    e.amount.setText(draft.optString("expression"));
    e.amount.setSelection(e.amount.length());
    return true;
  }

  @Override void forgetUndo() {
    if (undoBar == null) return;
    if (undoBar.getParent() instanceof ViewGroup) ((ViewGroup)undoBar.getParent()).removeView(undoBar);
    undoBar = null;
  }

  private void offerUndo(String id, String when, LinearLayout footer) {
    forgetUndo();
    LinearLayout bar = row();
    bar.setBackground(box(0xff284257, 19, EDGE));
    pad(bar, 14, 0);
    grow(bar, one("已记账  ·  " + when, 13, TEXT, true), 48);
    add(bar, chip("撤销", true, () -> {
      if (bar != undoBar || saving || locked || !foreground) return;
      work(() -> {
        Core.save(getApplicationContext(), obj("op", "delete", "id", "r/" + id), EMPTY);
        return true;
      }, ok -> {
        refresh(false);
        note("已撤销这笔流水");
      }, this::note);
    }), 72, 40);
    undoBar = bar;
    if (footer == null) {
      int span = layout.master;
      FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(Math.min(span - dp(28), dp(360)),
          dp(50), BOTTOM | LEFT);
      params.leftMargin = layout.start + (span - params.width) / 2;
      params.bottomMargin = bottomSafe + dp(low() ? 62 : 79);
      app.addView(bar, params);
    } else footer.addView(bar, 0, new LinearLayout.LayoutParams(W, dp(50)));
    if (motion()) {
      bar.setAlpha(0);
      bar.animate().alpha(1).setDuration(150).start();
    }
    app.postDelayed(() -> { if (undoBar == bar) forgetUndo(); }, 5000);
  }

  private void rememberCategory(String type, String cat) {
    if (!profile.readable || type.equals("move")) return;
    updateLocal(profile.remember(type, cat), "最近分类未能保存，流水已入账");
  }

  private void updateLocal(LocalProfile next, String failure) {
    profile = next;
    WORK.execute(() -> {
      try { next.write(this); }
      catch (Exception failed) {
        runOnUiThread(() -> onceVisible(() -> note(failure)));
      }
    });
  }

  class Editor {
    Dialog window;
    LinearLayout footer;
    final JSONObject old;
    final boolean editMode, copy;
    String id, from, to, cat, type;
    final Map<String, String> drafts = new HashMap<>();
    EditText amount, noteField;
    TextView date, preview;
    boolean today, explicitSource;
    LinearLayout body = col(), modes = row(), categories = col(), accountsRow = col();

    Editor(JSONObject existing, String chosen, boolean repeat) {
      old = existing == null ? obj() : existing;
      copy = repeat;
      editMode = existing != null && !copy;
      explicitSource = existing != null || active(chosen) || active(filter);
      id = editMode ? old.optString("id") : uuid();
      String def = Vault.prefs(Forms.this).getString("recent", "");
      if (!active(def)) def = accounts.optJSONObject(0).optString("id");
      type = old.optString("kind", kind.isEmpty() ? "out" : kind);
      if (!editMode && type.equals("move") && activeCount < 2) type = "out";
      if (type.equals("out") && active(profile.payment())) def = profile.payment();
      from = old.optString("a", active(chosen) ? chosen : active(filter) ? filter : def);
      to = old.optString("b");
      cat = type.equals("move") ? "转账" : old.optString("cat");
    }

    String when() {
      if (today) return LocalDate.now().toString();
      if (!copy && !onDay.isEmpty() && !LocalDate.parse(onDay).isAfter(LocalDate.now())) return onDay;
      if (copy || all || page == 3 || !month.isBefore(YearMonth.now()))
        return LocalDate.now().toString();
      String start = byId.get(from).optString("start");
      return start.compareTo(month.atDay(1).toString()) > 0 ? start : month.atDay(1).toString();
    }

    void show() {
      LinearLayout amountLine = row();
      amount = amount(old.has("value") ? fixed(old.optLong("value")) : "", false);
      amount.setShowSoftInputOnFocus(false);
      amount.setBackgroundColor(0);
      amount.setGravity(CENTER);
      amount.setTextSize(29);
      pad(amount, 3, 0);
      amount.setSingleLine(true);
      amount.setHint("¥ 0.00");
      amount.setCursorVisible(amount.length() > 0);
      grow(amountLine, amount, 52);
      preview = number("", 15, SKY);
      preview.setGravity(END | CENTER_VERTICAL);
      add(amountLine, preview, slim() ? 96 : 116, 44);
      full(body, categories);
      LinearLayout fields = col();
      fields.setBackground(box(FIELD, 15, 0));
      fields.setClipToOutline(true);
      full(body, fields);
      full(fields, accountsRow);
      accountDivider(fields);
      date = number(editMode ? old.optString("day") : when(), 14, TEXT);
      date.setTypeface(Typeface.DEFAULT);
      LinearLayout meta = row(), dayLine = row();
      pad(dayLine, 12, 0);
      add(dayLine, icon("calendar", 17, SKY), 17, 17);
      space(dayLine, 7);
      add(dayLine, date, 90, 48);
      add(meta, act(dayLine, () -> date(date)), H, 48);
      noteField = edit("添加备注", old.optString("note"), 100);
      noteField.setBackgroundColor(0);
      noteField.setSingleLine(true);
      noteField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
      noteField.setTextSize(14);
      noteField.setGravity(END | CENTER_VERTICAL);
      grow(meta, noteField, 48);
      full(fields, meta);
      space(body, 8);
      keypad();
      if (editMode) {
        space(body, 12);
        LinearLayout extras = col();
        extras.setBackground(box(FIELD, 15, 0));
        extras.setClipToOutline(true);
        full(extras, accountAction("calendar", "复制到今天", SKY, () -> transaction(old, "", true)));
        accountDivider(extras);
        full(extras, accountAction("trash", "删除流水", RED, () ->
            confirm("删除这笔流水？", "相关余额和统计会同时更新。同步时会保留删除记录。",
                    "确认删除", () -> save(obj("op", "delete", "id", "r/" + id),
                                           "流水已删除", () -> offset = 0))));
        full(body, extras);
      }
      redraw();
      footer = col();
      LinearLayout actions = row();
      space(footer, 8);
      amount.addTextChangedListener(new android.text.TextWatcher() {
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        public void onTextChanged(CharSequence s, int start, int before, int count) {}
        public void afterTextChanged(android.text.Editable s) { updatePreview(); }
      });
      updatePreview();
      if (!editMode) {
        add(actions, button("再记", false, () -> submit(true)), 92, 50);
        space(actions, 8);
      }
      grow(actions, button(editMode ? "保存修改" : "完成", true, () -> submit(false)), 50);
      full(footer, actions);
      window = showPanel(editMode ? "编辑流水" : copy ? "复制到今天" : "记一笔",
          body, amountLine, null, null, false, footer, modes);
      openEditor = this;
      window.setOnDismissListener(d -> {
        if (sheet == window) sheet = null;
        if (openEditor == this) openEditor = null;
      });
      amount.requestFocus();
      amount.setSelection(amount.length());
    }

    void hideKeyboard() {
      getSystemService(android.view.inputmethod.InputMethodManager.class)
          .hideSoftInputFromWindow(amount.getWindowToken(), 0);
    }

    void keypad() {
      String[][] labels = {
        {"7","8","9","÷","⌫"}, {"4","5","6","×","清空"},
        {"1","2","3","−","="}, {".","0","00","+","收起"}
      };
      LinearLayout pad = col();
      for (String[] line : labels) {
        LinearLayout keys = row();
        for (String key : line) {
          if (keys.getChildCount() > 0) space(keys, 5);
          boolean digit = Character.isDigit(key.charAt(0)) || key.equals(".");
          TextView v = txt(key, key.length() > 1 ? 14 : 21, digit ? TEXT : SKY, true);
          v.setGravity(CENTER);
          v.setBackground(box(digit ? FIELD : SELECTED, 12, 0));
          if (key.equals("⌫")) v.setContentDescription("退格");
          grow(keys, act(v, () -> {
            if (key.equals("收起")) {
              pad.setVisibility(View.GONE);
              hideKeyboard();
              amount.setHint("点此输入金额");
            } else press(key);
          }), 48);
          if (key.equals("⌫")) v.setOnLongClickListener(view -> {
            Runnable repeat = new Runnable() {
              @Override public void run() {
                if (!view.isPressed() || !view.isAttachedToWindow() || locked || !foreground
                    || window != sheet || amount.length() == 0) return;
                press("⌫");
                view.postDelayed(this, 75);
              }
            };
            repeat.run();
            return true;
          });
        }
        if (pad.getChildCount() > 0) space(pad, 5);
        full(pad, keys);
      }
      full(body, pad);
      amount.setOnClickListener(v -> {
        hideKeyboard();
        pad.setVisibility(View.VISIBLE);
        amount.setHint("¥ 0.00");
      });
    }

    void press(String key) {
      hideKeyboard();
      int start = Math.max(0, Math.min(amount.getSelectionStart(), amount.getSelectionEnd()));
      int end = Math.max(start, Math.max(amount.getSelectionStart(), amount.getSelectionEnd()));
      if (key.equals("清空")) amount.setText("");
      else if (key.equals("⌫")) {
        amount.getText().delete(start == end ? Math.max(0, start - 1) : start, end);
      } else if (key.equals("=")) {
        try {
          amount.setText(fixed(Calculator.evaluate(amountText(amount))));
          amount.setSelection(amount.length());
        } catch (IllegalArgumentException ex) { note(ex.getMessage()); }
      } else if (amount.length() - (end - start) + key.length() <= 64) {
        amount.getText().replace(start, end, key);
      } else note("算式过长");
    }

    void updatePreview() {
      amount.setCursorVisible(amount.length() > 0);
      String text = amountText(amount);
      boolean expression = text.matches(".*[+×÷-].*");
      preview.setVisibility(expression ? View.VISIBLE : View.GONE);
      try {
        preview.setText("=  ¥ " + fixed(Calculator.evaluate(text)));
      } catch (IllegalArgumentException error) {
        preview.setText("…");
      }
    }

    void redraw() {
      modes.removeAllViews();
      categories.removeAllViews();
      accountsRow.removeAllViews();
      for (int i = 0; i < 3; i++) {
        int k = i;
        if (i > 0) space(modes, 6);
        grow(
            modes,
            chip(
                TITLES[i],
                type.equals(TYPES[i]),
                () -> {
                  if (k == 2 && sortedIds().size() < 2) {
                    note("请先在账户页添加第二个账户");
                    return;
                  }
                  if (!type.equals(TYPES[k])) {
                    drafts.put(type, cat);
                    type = TYPES[k];
                    if (!explicitSource && type.equals("out") && active(profile.payment()))
                      from = profile.payment();
                    cat = type.equals("move") ? "转账" : drafts.getOrDefault(type, "");
                    redraw();
                  }
                }),
            42);
      }
      if (type.equals("move")) {
        if (to.isEmpty() || from.equals(to))
          for (String k : sortedIds()) {
            if (!k.equals(from)) {
              to = k;
              break;
            }
          }
        hint(categories, "转账只调整两边余额，不计入收入和支出。");
        space(categories, 12);
        selector("转出账户", true);
        accountDivider(accountsRow);
        selector("转入账户", false);
      } else {
        categoryGrid(categories, type, cat, false, group -> {
          if (!group.equals(parentCat(cat))) {
            cat = group;
            redraw();
            if (library.mode() == 2) chooseDetail(group);
          } else chooseDetail(group);
        });
        shortcuts();
        selector("账户", true);
      }
    }

    void shortcuts() {
      String root = parentCat(cat);
      if (root.isEmpty()) {
        JSONArray recent = new JSONArray(), history = profile.recent(type);
        for (int i=0; i<history.length(); i++)
          if (library.available(type, history.optString(i))) recent.put(history.optString(i));
        if (recent.length() == 0 || hidden) {
          LinearLayout heading = categoryHeading("点选大类即可记账", () -> chooseDetail(""));
          add(heading, control("add", "新建大类", this::createRoot), 44, 44);
          add(categories, heading, W, 48);
          return;
        }
        LinearLayout strip = row(), options = row();
        HorizontalScrollView scroller = new HorizontalScrollView(Forms.this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(options);
        add(options, txt("最近", 12, SUB, true), H, 48);
        for (int i = 0; i < recent.length(); i++) {
          String value = recent.optString(i);
          space(options, 6);
          add(options, chip(library.title(type, value), false, () -> { cat = value; redraw(); }), H, 36);
        }
        grow(strip, scroller, 48);
        add(strip, control("search", "搜索分类", () -> chooseDetail("")), 44, 44);
        add(strip, control("add", "新建大类", this::createRoot), 44, 44);
        full(categories, strip);
        return;
      }
      Set<String> selected = new TreeSet<>(detailsOf(cat));
      LinkedHashSet<String> choices = new LinkedHashSet<>(selected);
      List<String> items = library.keys(type, root, false);
      if (library.mode() == 1) {
        if (root.equals("餐饮") && items.stream().allMatch(id -> library.rank(type,id)==Integer.MAX_VALUE))
          for (String tag : Arrays.asList("早餐", "午餐", "晚餐", "咖啡"))
            if (items.contains(root + "·" + tag)) choices.add(tag);
        for (int i = 0; i < Math.min(6, items.size()); i++)
          choices.add(items.get(i).substring(root.length() + 1));
      }
      LinearLayout row = row(), options = row();
      HorizontalScrollView strip = new HorizontalScrollView(Forms.this);
      strip.setHorizontalScrollBarEnabled(false);
      strip.addView(options);
      if (choices.isEmpty()) add(options, one("仅记" + library.name(type,root), 13, SUB, true), H, 42);
      for (String name : choices) {
        if (options.getChildCount() > 0) space(options, 5);
        TextView item = chip(library.name(type,root + "·" + name), selected.contains(name), () -> {
          if (!selected.remove(name)) {
            if (selected.size() == 3) { note("同一大类最多选 3 项"); return; }
            selected.add(name);
          }
          cat = selected.isEmpty() ? root : root + "·" + String.join("、", selected);
          redraw();
        });
        item.setMinWidth(dp(52));
        item.setSelected(selected.contains(name));
        add(options, item, H, 38);
      }
      grow(row, strip, H);
      TextView more = one("更多 ›", 13, SKY, true);
      more.setGravity(CENTER);
      add(row, act(more, () -> chooseDetail(root)), 56, 48);
      add(row, control("add", "新建细分", () -> {
        if (selected.size() == 3) { note("同一大类最多选 3 项"); return; }
        library.edit(type, root, "", key -> {
          selected.addAll(detailsOf(key));
          cat = root + "·" + String.join("、", selected);
          redraw();
        });
      }), 44, 44);
      full(categories, row);
    }

    void createRoot() {
      library.edit(type, "", "", key -> { cat = key; redraw(); });
    }

    void chooseDetail(String group) {
      pickDetail(type, group, cat, false, key -> { cat = key; redraw(); });
    }

    List<String> sortedIds() {
      List<String> ids = new ArrayList<>();
      for (int i = 0; i < accounts.length(); i++) {
        String key = accounts.optJSONObject(i).optString("id");
        if (i < activeCount || editMode && (key.equals(old.optString("a")) || key.equals(old.optString("b"))))
          ids.add(key);
      }
      return ids;
    }

    void selector(String title, boolean source) {
      String id = source ? from : to;
      JSONObject a = byId.get(id);
      int style = a.optInt("style");
      LinearLayout line = row();
      pad(line, 14, 4);
      add(line, one(title, 14, SUB, false), H, H);
      space(line, 12);
      add(line, tile(SYMBOLS[style], accountColor(a), 32), 32, 32);
      space(line, 9);
      LinearLayout info = col();
      full(info, one(name(id), 15, TEXT, true));
      space(info, 3);
      TextView balance = number("余额  " + cash(a.optLong("balance")), 12, SUB);
      balance.setTypeface(Typeface.DEFAULT);
      add(info, balance, W, 18);
      grow(line, info, H);
      space(line, 6);
      add(line, icon("down", 16, DIM), 16, 16);
      full(
          accountsRow,
          act(
              line,
              () -> {
                List<String> ids = sortedIds();
                if (!source) ids.remove(from);
                accountChooser(
                    title,
                    ids,
                    id,
                    i -> {
                      if (source) {
                        explicitSource = true;
                        String was = from;
                        from = ids.get(i);
                        if (to.equals(from)) to = was;
                      } else to = ids.get(i);
                      redraw();
                    });
              }));
    }

    void submit(boolean again) {
      if (saving) return;
      String value;
      try {
        value = fixed(Calculator.evaluate(amountText(amount)));
      } catch (IllegalArgumentException error) {
        note(error.getMessage());
        return;
      }
      if (!type.equals("move") && cat.isEmpty()) {
        note("请先选择分类");
        chooseDetail("");
        return;
      }
      String when = date.getText().toString();
      JSONObject event =
          obj(
              "op",
              "row",
              "id",
              id,
              "a",
              from,
              "b",
              type.equals("move") ? to : "",
              "day",
              when,
              "kind",
              type,
              "cat",
              cat,
              "amount",
              value,
              "note",
              noteField.getText().toString());
      save(
          event,
          editMode ? "已更新" : "",
          () -> {
            Vault.prefs(Forms.this).edit().putString("recent", from).apply();
            if (!onDay.isEmpty()) onDay = when;
            month = YearMonth.from(LocalDate.parse(when));
            offset = 0;
            budgetAlert = type.equals("out");
            if (page == 1
                && (!query.isEmpty()
                    || !kind.isEmpty() && !kind.equals(type)
                    || !matchesCategory(category, cat)
                    || !filter.isEmpty()
                        && !filter.equals(from)
                        && !(type.equals("move") && filter.equals(to)))) reset();
            if (page == 2 && !type.equals("move")) metric = type;
            rememberCategory(type, cat);
            if (!editMode && sheet == null && !again) offerUndo(id, when, null);
            if (again && sheet == null) {
              Editor next = new Editor(null, from, false);
              next.type = type;
              next.cat = type.equals("move") ? "转账" : "";
              next.to = to;
              next.show();
              next.date.setText(when);
              offerUndo(id, when, next.footer);
            }
          });
    }
  }
}
