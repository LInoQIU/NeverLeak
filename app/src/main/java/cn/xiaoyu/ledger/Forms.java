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
  boolean budgetAlert;
  static final String[] TYPES = {"out", "in", "move"}, TITLES = {"支出", "收入", "转账"};

  void accountChooser(
      String title, List<String> ids, String current, java.util.function.IntConsumer result) {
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
              id.isEmpty() ? "全部账户" : a.optString("name") + " " + STYLES[a.optInt("style")];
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
            TINTS[style],
            a.optString("name"),
            STYLES[style],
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
      search = edit("搜索账户名或类型", "", 48);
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
    return a == null ? "未选择" : a.optString("name");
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
            int[] order = {0, 6, 1, 7, 2, 3, 4, 5};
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
              "删除", () -> save(obj("op", "delete", "id", "a/" + key), "账户已删除", this::reset))));
      full(body, actions);
    }
    panel(
        fresh ? "添加账户" : "编辑账户",
        body,
        fresh ? "创建账户" : "保存修改",
        () -> {
          String start = date.getText().toString();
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
    label(body, "当前余额 · 元");
    full(body, number(cash(a.optLong("balance")), 31, TEXT));
    hint(body, a.optString("start") + " 起　期初余额 " + cash(a.optLong("base")));
    space(body, 10);
    full(body, line("list", BLUE, "账户流水", "全部日期 · 支持多选删除", () -> list(id, "", "", true)));
    divider(body);
    full(body, line("edit", MINT, "编辑账户", "名称、类型、起始日与余额", () -> account(a)));
    panel(a.optString("name"), body, "用此账户记账", () -> transaction(null, id, false));
  }

  // Income and expenses both have an "其他" category. Resolve the type first.
  int colorFor(String kind, String category) {
    if ("in".equals(kind)) return MINT;
    if ("move".equals(kind)) return PURPLE;
    return expenseColor(parentCat(category));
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

  void categoryGrid(LinearLayout host, String type, String selected,
                    java.util.function.Consumer<String> choose) {
    JSONArray groups = data.optJSONArray(type + "Cats");
    columns(host, 4, groups.length(), i -> {
      String group = groups.optString(i);
      boolean active = group.equals(parentCat(selected));
      int tint = colorFor(type, group);
      LinearLayout cell = col();
      cell.setGravity(CENTER);
      cell.setSelected(active);
      cell.setContentDescription(group + (active ? "，已选中" : "") + "，选择细分");
      cell.setBackground(box(active ? alpha(tint, 40) : FIELD, 14, active ? tint : 0));
      add(cell, icon(group, 21, tint), 21, 21);
      space(cell, 4);
      TextView label = one(group, 12, active ? TEXT : SUB, active);
      label.setGravity(CENTER);
      label.setAutoSizeTextTypeUniformWithConfiguration(9, 12, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
      add(cell, label, W, 19);
      return act(cell, () -> choose.accept(group));
    }, 60);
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
      String root = group.isEmpty() || group.equals(parentCat(current)) ? parentCat(current) : "";
      final Set<String> chosen = new TreeSet<>();
      Results() { if (!root.isEmpty()) chosen.addAll(detailsOf(current)); }
      String key() {
        return chosen.isEmpty() ? root : root + "·" + String.join("、", chosen);
      }
      boolean marked(String option) {
        return root.equals(parentCat(option)) && (option.equals(root)
            ? chosen.isEmpty() : chosen.contains(option.substring(option.indexOf('·')+1)));
      }
      void updateSummary() {
        summary.setText(root.isEmpty() ? "同一大类下最多选 3 项" : chosen.isEmpty()
            ? (filtering ? "全部" + root : root + " · 不细分")
            : root + "   " + chosen.size() + "/3   " + String.join("、", chosen).replace("AI服务", "AI 服务"));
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
        String title = whole ? (filtering ? "全部" + root : "不细分 · " + root) : name.replace("AI服务", "AI 服务");
        String sub = whole ? (filtering ? "包括未细分和所有细分" : "仅记录大类")
            : root + " · " + section;
        return act(option(root, colorFor(type, root), title, browsing ? "" : sub,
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
              TextView v = chip(name.equals("AI服务") ? "AI 服务" : name, active, () -> commit(key));
              v.setSelected(active);
              pad(v, 4, 4);
              if (active) {
                int tint = colorFor(type, group);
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
            categoryGrid(roots, type, key(), target -> pickDetail(type, target, key(), filtering, done));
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
              JSONArray items = ask(obj("op", "pickCategory", "kind", type, "group", group, "q", term),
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
    results.window = showPanel(group.isEmpty() ? "搜索" + direction + "分类" : group + "细分",
                               list, head, "完成", results::confirmChoice, true);
    results.updateSummary();
    results.search("");
    if (group.isEmpty()) focus(field);
  }

  void transaction(JSONObject existing, String chosen, boolean copy) {
    if (accounts.length() == 0) {
      account(null);
      return;
    }
    new Editor(existing, chosen, copy).show();
  }

  class Editor {
    final JSONObject old;
    final boolean editMode, copy;
    String id, from, to, cat, type;
    final Map<String, String> drafts = new HashMap<>();
    EditText amount, noteField;
    TextView date;
    LinearLayout body = col(), modes = row(), categories = col(), accountsRow = col();

    Editor(JSONObject existing, String chosen, boolean repeat) {
      old = existing == null ? obj() : existing;
      copy = repeat;
      editMode = existing != null && !copy;
      id = editMode ? old.optString("id") : uuid();
      String def = Vault.prefs(Forms.this).getString("recent", "");
      if (!byId.containsKey(def)) def = accounts.optJSONObject(0).optString("id");
      from = old.optString("a", !chosen.isEmpty() ? chosen : !filter.isEmpty() ? filter : def);
      to = old.optString("b");
      type = old.optString("kind", kind.isEmpty() ? "out" : kind);
      if (type.equals("move") && accounts.length() < 2) type = "out";
      cat = type.equals("move") ? "转账" : old.optString("cat");
    }

    String when() {
      if (!copy && !onDay.isEmpty() && !LocalDate.parse(onDay).isAfter(LocalDate.now())) return onDay;
      if (copy || all || page == 3 || !month.isBefore(YearMonth.now()))
        return LocalDate.now().toString();
      String start = byId.get(from).optString("start");
      return start.compareTo(month.atDay(1).toString()) > 0 ? start : month.atDay(1).toString();
    }

    void show() {
      full(body, modes);
      space(body, 12);
      LinearLayout money = row();
      money.setBackground(box(FIELD, 16, EDGE));
      pad(money, 13, 0);
      add(money, txt("¥", 24, SUB, true), H, H);
      amount = amount(old.has("value") ? fixed(old.optLong("value")) : "", false);
      amount.setBackgroundColor(0);
      amount.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
      grow(money, amount, 62);
      full(body, money);
      space(body, 4);
      full(body, categories);
      LinearLayout fields = col();
      fields.setBackground(box(FIELD, 15, 0));
      fields.setClipToOutline(true);
      full(body, fields);
      full(fields, accountsRow);
      accountDivider(fields);
      date = number(editMode ? old.optString("day") : when(), 16, TEXT);
      date.setTypeface(Typeface.DEFAULT);
      ImageView calendar = icon("calendar", 20, SKY);
      pad(calendar, 14, 14);
      full(fields, act(accountField("日期", date, calendar), () -> date(date)));
      accountDivider(fields);
      noteField = edit("选填，方便日后搜索", old.optString("note"), 100);
      noteField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
      full(fields, accountField("备注", noteField, null));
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
      panel(
          editMode ? "编辑流水" : copy ? "复制到今天" : "记一笔",
          body,
          editMode ? "保存修改" : "保存这笔账",
          this::submit);
      if (!editMode) focus(amount);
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
                  if (k == 2 && accounts.length() < 2) {
                    note("请先在账户页添加第二个账户");
                    return;
                  }
                  if (!type.equals(TYPES[k])) {
                    drafts.put(type, cat);
                    type = TYPES[k];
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
        full(categories, categoryHeading("选择分类", () -> chooseDetail("")));
        categoryGrid(categories, type, cat, this::chooseDetail);
        LinearLayout detail = row();
        pad(detail, 4, 0);
        add(detail, one("细分分类", 13, SUB, false), H, 46);
        space(detail, 10);
        String choice = cat.isEmpty() ? "未选择" : cat.contains("·")
            ? cat.substring(cat.indexOf('·') + 1) : cat + " · 不细分";
        TextView selected = txt(choice.replace("AI服务","AI 服务"), 14, cat.isEmpty() ? DIM : TEXT, !cat.isEmpty());
        selected.setGravity(END | CENTER_VERTICAL);
        selected.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        selected.setMinHeight(dp(46));
        grow(detail, selected, H);
        full(categories, act(detail, () -> chooseDetail(parentCat(cat))));
        selector("账户", true);
      }
    }

    void chooseDetail(String group) {
      pickDetail(type, group, cat, false, key -> { cat = key; redraw(); });
    }

    List<String> sortedIds() {
      List<String> ids = new ArrayList<>();
      for (int i = 0; i < accounts.length(); i++)
        ids.add(accounts.optJSONObject(i).optString("id"));
      return ids;
    }

    void selector(String title, boolean source) {
      String id = source ? from : to;
      JSONObject a = byId.get(id);
      int style = a.optInt("style");
      LinearLayout line = row();
      pad(line, 14, 9);
      add(line, one(title, 14, SUB, false), H, H);
      space(line, 12);
      add(line, tile(SYMBOLS[style], TINTS[style], 32), 32, 32);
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
                        String was = from;
                        from = ids.get(i);
                        if (to.equals(from)) to = was;
                      } else to = ids.get(i);
                      redraw();
                    });
              }));
    }

    void submit() {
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
              amountText(amount),
              "note",
              noteField.getText().toString());
      save(
          event,
          editMode ? "已更新" : "已记账 · " + when,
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
          });
    }
  }
}
