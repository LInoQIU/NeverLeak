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
    list.setSelector(new android.graphics.drawable.ColorDrawable(alpha(BLUE, 32)));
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

  void monthPicker() {
    LinearLayout layout = col(), top = row(), months = col();
    int[] y = {month.getYear()};
    TextView title = txt("", 18, TEXT, true);
    title.setGravity(CENTER);
    Runnable draw =
        () -> {
          title.setText(y[0] + " 年");
          months.removeAllViews();
          columns(
              months,
              3,
              12,
              i -> {
                YearMonth m = YearMonth.of(y[0], i + 1);
                TextView item =
                    chip(
                        (i + 1) + " 月",
                        month.equals(m),
                        () -> {
                          month = m;
                          all = false;
                          offset = 0;
                          dismiss();
                          refresh(true);
                        });
                if (m.isAfter(YearMonth.now())) {
                  item.setEnabled(false);
                  item.setAlpha(.28f);
                }
                return item;
              },
              44);
        };
    add(
        top,
        control(
            "left",
            "上一年",
            () -> {
              if (y[0] > 1900) {
                y[0]--;
                draw.run();
              }
            }),
        40,
        40);
    grow(top, title, 46);
    add(
        top,
        control(
            "right",
            "下一年",
            () -> {
              if (y[0] < day.getYear()) {
                y[0]++;
                draw.run();
              }
            }),
        40,
        40);
    full(layout, top);
    space(layout, 12);
    full(layout, months);
    draw.run();
    panel(
        "选择月份",
        layout,
        "回到本月",
        () -> {
          month = YearMonth.now();
          all = false;
          offset = 0;
          dismiss();
          refresh(true);
        });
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

  void account(JSONObject original) {
    boolean fresh = original == null;
    JSONObject existing = fresh ? obj() : original;
    String key = existing.optString("id", uuid());
    int[] style = {existing.optInt("style", 0)};
    LinearLayout body = col(), swatches = col();
    label(body, "账户类型");
    full(body, swatches);
    label(body, "账户名称");
    EditText name = edit("例如 " + EXAMPLES[style[0]], existing.optString("name"), 28);
    full(body, name);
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
                  add(l, txt(STYLES[n], 12, chosen ? TEXT : SUB, chosen), H, H);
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
    label(body, "开始记账日期");
    TextView date = dayButton(existing.optString("start", day.toString()));
    full(body, date);
    label(body, "起始余额 · 元");
    LinearLayout entry = row();
    EditText value = amount(fresh ? "" : fixed(existing.optLong("base")), true);
    grow(entry, value, H);
    space(entry, 8);
    TextView plus =
        button(
            "±",
            false,
            () -> {
              String str = amountText(value);
              value.setText(str.startsWith("-") ? str.substring(1) : "-" + str);
              value.setSelection(value.length());
            });
    plus.setTextSize(22);
    plus.setContentDescription("切换余额正负号");
    add(entry, plus, 52, 56);
    full(body, entry);
    hint(body, "从今天开始就填现有余额。补记旧账时，请填开始日第一笔流水前的余额。留空按 0 元计算，负债可填负数。");
    if (!fresh) {
      space(body, 12);
      TextView del =
          button(
              "删除账户",
              false,
              () ->
                  confirm(
                      "删除账户？",
                      "有关联流水时不会删除账户。",
                      "删除",
                      () -> save(obj("op", "delete", "id", "a/" + key), "账户已删除", this::reset)));
      del.setTextColor(RED);
      full(body, del);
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
    full(body, line("list", BLUE, "账户流水", "查看全部日期的明细", () -> list(id, "", "", true)));
    divider(body);
    full(body, line("edit", MINT, "编辑账户", "名称、类型、起始日与余额", () -> account(a)));
    panel(a.optString("name"), body, "用此账户记账", () -> transaction(null, id, false));
  }

  // Income and expenses both have an "其他" category. Resolve the type first.
  int colorFor(String kind, String category) {
    if ("in".equals(kind)) return MINT;
    if ("move".equals(kind)) return PURPLE;
    JSONArray out = data.optJSONArray("outCats");
    for (int i = 0; i < out.length(); i++)
      if (out.optString(i).equals(category)) return EXPENSE_COLORS[i % EXPENSE_COLORS.length];
    return EXPENSE_COLORS[EXPENSE_COLORS.length - 1];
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
      cat = old.optString("cat", category);
      if (cat.isEmpty()) cat = first();
    }

    String first() {
      return type.equals("move") ? "转账" : data.optJSONArray(type + "Cats").optString(0);
    }

    String when() {
      if (copy || all || page == 3 || month.equals(YearMonth.now()))
        return LocalDate.now().toString();
      String start = byId.get(from).optString("start");
      return start.startsWith(month.toString()) ? start : month.atDay(1).toString();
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
      grow(money, amount, 62);
      full(body, money);
      space(body, 12);
      full(body, categories);
      full(body, accountsRow);
      label(body, "日期");
      date = dayButton(editMode ? old.optString("day") : when());
      full(body, date);
      label(body, "备注");
      noteField = edit("选填，方便日后搜索", old.optString("note"), 100);
      full(body, noteField);
      if (editMode) {
        space(body, 12);
        LinearLayout extras = row();
        grow(extras, button("复制到今天", false, () -> transaction(old, "", true)), 44);
        space(extras, 8);
        TextView del =
            button(
                "删除",
                false,
                () ->
                    confirm(
                        "删除这笔流水？",
                        "相关余额和统计会同时更新。同步时会保留删除记录。",
                        "确认删除",
                        () ->
                            save(obj("op", "delete", "id", "r/" + id), "流水已删除", () -> offset = 0)));
        del.setTextColor(RED);
        grow(extras, del, 44);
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
                    type = TYPES[k];
                    cat = first();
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
        selector("转出账户", true);
        selector("转入账户", false);
      } else {
        JSONArray cats = data.optJSONArray(type + "Cats");
        columns(
            categories,
            5,
            cats.length(),
            i -> {
              String k = cats.optString(i);
              boolean active = k.equals(cat);
              int color = colorFor(type, k);
              LinearLayout l = col();
              l.setGravity(CENTER);
              l.setBackground(box(active ? alpha(color, 40) : PANEL, 14, active ? color : 0));
              add(l, icon(k, 21, active ? color : SUB), 21, 21);
              space(l, 5);
              add(l, txt(k, 12, active ? TEXT : SUB, active), H, H);
              return act(
                  l,
                  () -> {
                    cat = k;
                    redraw();
                  });
            },
            61);
        selector("账户", true);
      }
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
      label(accountsRow, title);
      LinearLayout line = row();
      pad(line, 12, 8);
      line.setBackground(box(FIELD, 14, EDGE));
      add(line, tile(SYMBOLS[style], TINTS[style], 32), 32, 32);
      space(line, 10);
      grow(line, one(name(id), 15, TEXT, true), 34);
      space(line, 5);
      TextView v = one(cash(a.optLong("balance")), 12, SUB, false);
      v.setMaxWidth(dp(124));
      add(line, v, H, H);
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
            month = YearMonth.from(LocalDate.parse(when));
            offset = 0;
            budgetAlert = type.equals("out");
            if (page == 1
                && (!query.isEmpty()
                    || !kind.isEmpty() && !kind.equals(type)
                    || !category.isEmpty() && !category.equals(cat)
                    || !filter.isEmpty()
                        && !filter.equals(from)
                        && !(type.equals("move") && filter.equals(to)))) reset();
            if (page == 2 && !type.equals("move")) metric = type;
          });
    }
  }
}
