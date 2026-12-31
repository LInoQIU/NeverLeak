package app.neverleak.android;

import static android.view.Gravity.*;
import static app.neverleak.android.Core.*;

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
    boolean payment = title.equals(Lang.t("默认付款账户"));
    ListView list = new ListView(this);
    list.setDivider(null);
    scrollFeedback(list);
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
              id.isEmpty() ? payment ? Lang.t("沿用上次选择") : Lang.t("全部账户") : name(id) + " " + Lang.t(STYLES[a.optInt("style")]);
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
          TextView empty = txt(Lang.t("没有找到相关账户"), 15, SUB, false);
          empty.setGravity(CENTER);
          pad(empty, 12, 22);
          return empty;
        }
        String id = ids.get(getItem(pos));
        boolean selected = current.equals(id);
        if (id.isEmpty() && payment)
          return option("wallet", SKY, Lang.t("沿用上次选择"), Lang.t("不固定付款账户"), null, selected);
        if (id.isEmpty())
          return option(
              "wallet",
              BLUE,
              Lang.t("全部账户"),
              Lang.accounts(accounts.length())+Lang.either(" · 总余额"," · Total balance"),
              FxUi.total(Forms.this),
              selected);
        JSONObject a = byId.get(id);
        int style = a.optInt("style");
        return option(
            accountGlyph(a),
            accountColor(a),
            name(id),
            Lang.t(STYLES[style]) + (profile.archived(id) ? Lang.t(" · 已归档") :
                profile.payment().equals(id) ? Lang.t(" · 默认付款") : ""),
            FxUi.balance(Forms.this,a),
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
      search = edit(Lang.t("搜索名称、类型或尾号"), "", 48);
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
    if (a == null) return Lang.t("未选择");
    String tail = profile.account(id).optString("tail");
    return a.optString("name") + (hidden || tail.isEmpty() ? "" : " · " + tail);
  }

  private AccountIcons.Item accountBadge(JSONObject item) {
    return AccountIcons.resolve(item.optInt("style"),profile.account(item.optString("id")).optString("institution"));
  }

  String accountGlyph(JSONObject item) {
    return accountBadge(item).glyph();
  }

  int accountColor(JSONObject item) {
    int color = profile.account(item.optString("id")).optInt("color");
    return color != 0 ? color : accountBadge(item).color;
  }

  void persistProfile(LocalProfile next, String message) {
    if (!profile.readable) { note(Lang.t("无法读取原有偏好，未覆盖")); return; }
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
    if(archived && this instanceof MainActivity) {
      ((MainActivity)this).plans.checkArchive(a, () -> persistArchive(a,true));
    } else persistArchive(a,archived);
  }

  private void persistArchive(JSONObject a, boolean archived) {
    String id = a.optString("id");
    JSONObject item = profile.account(id);
    JSONObject updated = obj("tail", item.optString("tail"), "color", item.optInt("color"),
        "pin", false, "archived", archived, "institution", item.optString("institution"));
    boolean wasDefault = profile.payment().equals(id);
    persistProfile(profile.change(id, updated, false), archived
        ? wasDefault ? Lang.t("已归档，已取消默认付款账户") : Lang.t("账户已归档") : Lang.t("账户已恢复"));
  }

  private void noActiveAccount() {
    if (accounts.length() == 0) {
      account(null);
      return;
    }
    LinearLayout actions = col();
    full(actions, line("folder", SKY, Lang.t("恢复账户"), Lang.t("从已归档账户中选择"), this::archiveList));
    divider(actions);
    full(actions, line("add", SKY, Lang.t("添加账户"), Lang.t("创建新的记账账户"), () -> account(null)));
    panel(Lang.t("所有账户都已归档"), actions, null, null);
  }

  void archiveList() {
    List<String> ids = new ArrayList<>();
    for (int i = activeCount; i < accounts.length(); i++)
      ids.add(accounts.optJSONObject(i).optString("id"));
    accountChooser(Lang.t("已归档账户"), ids, "", i -> details(byId.get(ids.get(i))));
  }

  void choosePayment() {
    if (activeCount == 0) { note(Lang.t("请先添加或恢复一个账户")); return; }
    List<String> ids = new ArrayList<>();
    ids.add("");
    for (int i = 0; i < activeCount; i++) ids.add(accounts.optJSONObject(i).optString("id"));
    accountChooser(Lang.t("默认付款账户"), ids, profile.payment(), i -> {
      String id = i == 0 ? profile.payment() : ids.get(i);
      if (id.isEmpty()) return;
      persistProfile(profile.change(id, profile.account(id), i > 0), Lang.t("已更新默认付款设置"));
    });
  }

  private EditText tailField(String value) {
    EditText tail = edit(Lang.t("选填，最多 4 位数字"), value, 4);
    tail.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    tail.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
    return tail;
  }

  boolean requireVisibleAmounts() {
    if (!hidden) return true;
    note(Lang.either("金额已隐藏，请先在总览或账户页显示金额。","Show amounts in Overview or Accounts first."));
    return false;
  }

  void preferences(JSONObject a) {
    if (!profile.account(a.optString("id")).optString("tail").isEmpty() && !requireVisibleAmounts()) return;
    String id = a.optString("id");
    JSONObject item = profile.account(id);
    LinearLayout body = col();
    full(body, one(a.optString("name"), 16, TEXT, true));
    space(body, 12);
    EditText tail = tailField(item.optString("tail"));
    full(body, accountField(Lang.t("账户尾号"), tail, null));
    space(body, 12);
    int[] color = {item.optInt("color")};
    int[] palette = {0, 0xff36a9fa, 0xffad89ff, 0xffec839c, 0xffffac52, 0xff3bcbac, 0xff58bbd8, 0xff8c9bb5};
    String[] names = {Lang.either("图标原色","Icon color"), Lang.t("蓝"), Lang.t("紫"), Lang.t("粉"), Lang.t("橙"), Lang.t("青"), Lang.t("天蓝"), Lang.t("灰")};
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
          int tint = i == 0 ? accountBadge(a).color : palette[i];
          boolean chosen = palette[i] == color[0];
          LinearLayout cell = col();
          cell.setGravity(CENTER);
          cell.setBackground(box(chosen ? alpha(tint, 42) : FIELD, 14, chosen ? tint : 0));
          cell.setSelected(chosen);
          cell.setContentDescription(names[i] + (chosen ? Lang.t("，已选择") : ""));
          add(cell, tile(accountGlyph(a), tint, 32), 32, 32);
          return act(cell, () -> { color[0] = palette[i]; run(); });
        }, 50);
        options.removeAllViews();
        for (int n = 0; n < 2; n++) {
          int k = n;
          if (n != 0) space(options, 8);
          TextView option = chip(k == 0 ? Lang.t("置顶") : Lang.t("默认付款"), flags[k], () -> {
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
    hint(body, Lang.either("第一种颜色是图标原色。尾号、圆形图标和颜色只保存在这台设备上。临时选择付款账户不会改变默认账户。","The first color is the icon’s original color. Last digits, round icons and colors stay on this device. Choosing an account for one payment doesn’t change the default."));
    space(body, 10);
    full(body, accountAction("folder", Lang.t("归档账户"), SUB, () ->
        confirm(Lang.t("归档此账户？"), Lang.either("当前余额 ","The current balance of ") + FxUi.balance(Forms.this,a)
            + Lang.either(" 仍计入总资产。已有流水会保留；新记账时不再显示该账户，并取消置顶和默认付款设置。"," remains in total assets. Past transactions stay available. This account will be hidden for new entries, unpinned, and removed as the default payment account."),
            Lang.t("确认归档"), () -> setArchive(a, true))));
    panel(Lang.t("账户偏好"), body, Lang.t("保存偏好"), () -> {
      String digits = tail.getText().toString();
      if (!digits.matches("[0-9]{0,4}")) { note(Lang.t("请输入最多 4 位数字")); return; }
      persistProfile(profile.change(id, obj("tail", digits, "color", color[0], "pin", flags[0], "institution", item.optString("institution")),
          flags[1]), Lang.t("账户偏好已保存"));
    });
  }

  String dateText(String d) {
    LocalDate x = LocalDate.parse(d);
    if (Lang.en && !x.equals(day) && !x.equals(day.minusDays(1)))
      return x.format(java.time.format.DateTimeFormatter.ofPattern(x.getYear()==day.getYear()?"MMM d":"MMM d, yyyy",Lang.locale()));
    return x.equals(day)
        ? Lang.t("今天")
        : x.equals(day.minusDays(1))
            ? Lang.t("昨天")
            : (x.getYear() == day.getYear() ? "" : x.getYear() + Lang.t("年"))
                + x.getMonthValue()
                + Lang.t("月")
                + x.getDayOfMonth()
                + Lang.t("日");
  }

  String monthText() {
    return Lang.month(month);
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
      final ImageView left = control("left", Lang.t("上一年"), () -> step(-1));
      final ImageView right = control("right", Lang.t("下一年"), () -> step(1));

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
        icon.setContentDescription((d < 0 ? Lang.t("上") : Lang.t("下")) + (years ? Lang.t("一组年份") : Lang.t("一年")));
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
        title.setText(years ? start() + " – " + (start() + 19) : Lang.en ? String.valueOf(year) : year + " 年");
        android.graphics.drawable.Drawable arrow = getDrawable(Icons.get("down")).mutate();
        arrow.setTint(SKY);
        arrow.setBounds(0, 0, dp(16), dp(16));
        title.setCompoundDrawables(null, null, years ? null : arrow, null);
        title.setPadding(dp(years ? 8 : 24), 0, dp(8), 0);
        title.setContentDescription(years ? Lang.t("返回月份") : year + Lang.t(" 年，选择年份"));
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
            TextView v = cell(Lang.shortMonth(m), exact && m.equals(month), m.equals(now),
                () -> chooseMonth(m, false));
            v.setContentDescription(Lang.month(m) + (m.equals(now) ? Lang.t("，本月") : ""));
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
      grow(shortcuts, chip(Lang.t("全部日期"), all, () -> chooseMonth(month, true)), 48);
      space(shortcuts, 10);
    }
    grow(shortcuts, button(Lang.t("回到本月"), true, () -> chooseMonth(YearMonth.now(), false)), 48);
    full(footer, shortcuts);
    space(footer, 4);
    showPanel(page == 1 ? Lang.t("日期范围") : Lang.t("选择月份"), layout, null, null, null, false, footer);
  }

  void budget() {
    long old = data.optLong("budget");
    if (old > 0 && !requireVisibleAmounts()) return;
    LinearLayout body = col();
    label(body, FxUi.tr("支出上限（人民币）","Spending limit (CNY)"));
    EditText value = amount(old == 0 ? "" : fixed(old), false);
    full(body, value);
    hint(body,FxUi.tr("预算按记账时的人民币金额统计。转账只计手续费。未填汇率的外币支出另列，暂不占用预算。","Budgets use the CNY amounts recorded with each transaction. Only transfer fees count as spending. Foreign expenses without a rate are listed separately until you add one."));
    if (old > 0) {
      space(body, 13);
      full(
          body,
          button(
              Lang.t("移除预算"), false, () -> save(obj("op", "delete", "id", "b/" + month), Lang.t("预算已移除"), null)));
    }
    panel(
        monthText() + Lang.t("预算"),
        body,
        Lang.t("保存预算"),
        () ->
            save(
                obj("op", "budget", "id", month.toString(), "amount", amountText(value)),
                Lang.t("预算已更新"),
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
    pad(value, 0, S8);
    LinearLayout controls = row();
    controls.setBaselineAligned(false);
    grow(controls, value, H);
    if (trailing != null) add(controls, trailing, HIT, HIT);
    LinearLayout field = new LinearLayout(this) {
      @Override protected void onMeasure(int widthSpec, int heightSpec) {
        float scale = getResources().getConfiguration().fontScale;
        boolean stack = MeasureSpec.getSize(widthSpec) < dp(278 * Math.max(1f, scale));
        setOrientation(stack ? VERTICAL : HORIZONTAL);
        LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) label.getLayoutParams();
        l.width = stack ? W : dp(80 * Math.max(1f, scale));
        l.topMargin = stack ? dp(S12) : 0;
        l.rightMargin = stack ? 0 : dp(S8);
        LinearLayout.LayoutParams c = (LinearLayout.LayoutParams) controls.getLayoutParams();
        c.width = stack ? W : 0;
        c.weight = stack ? 0 : 1;
        super.onMeasure(widthSpec, heightSpec);
      }
    };
    field.setGravity(CENTER_VERTICAL);
    field.setBaselineAligned(false);
    field.setPadding(dp(S16), 0, dp(trailing == null ? S16 : S4), 0);
    full(field, label);
    full(field, controls);
    return field;
  }

  LinearLayout accountAction(String glyph, String title, int color, Runnable action) {
    LinearLayout item = row();
    item.setMinimumHeight(dp(HIT));
    pad(item, S16, S8);
    add(item, icon(glyph, 20, color), 20, 20);
    space(item, S12);
    grow(item, txt(title, 15, color == RED ? RED : TEXT, true), H);
    add(item, icon("right", 15, DIM), 15, 15);
    return act(item, action);
  }

  void accountDivider(LinearLayout group) {
    View rule = new View(this);
    rule.setBackgroundColor(alpha(TEXT, 24));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(W, 1);
    p.setMargins(dp(S16), 0, dp(S16), 0);
    group.addView(rule, p);
  }

  private View accountPickerArrow(){
    // accountField reserves a 48dp trailing slot: the glyph, not the target, stays 16dp.
    android.widget.FrameLayout slot=new android.widget.FrameLayout(this);
    ImageView arrow=icon("right",16,DIM);
    slot.addView(arrow,new android.widget.FrameLayout.LayoutParams(dp(16),dp(16),CENTER));
    slot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    return slot;
  }
  private Dialog accountWindow;
  private Runnable redrawAccount;
  void refreshAccountLanguage(){
    if(accountWindow!=null && accountWindow==sheet && accountWindow.isShowing() && redrawAccount!=null)redrawAccount.run();
  }
  void account(JSONObject original){ account(original,null); }
  private void account(JSONObject original, JSONObject form) {
    boolean fresh = original == null;
    if (!fresh && !requireVisibleAmounts()) return;
    JSONObject existing = fresh ? obj() : original;
    String key = form==null?existing.optString("id", uuid()):form.optString("id");
    int[] style = {form==null?existing.optInt("style",0):form.optInt("style")};
    final String[] currency={form==null?FxUi.ccy(existing):form.optString("currency",FxUi.ccy(existing))};
    final JSONObject openRates=form!=null&&form.optJSONObject("openingDrafts")!=null?form.optJSONObject("openingDrafts"):obj();
    String originalIcon=profile.account(key).optString("institution");
    final String[] institution={form==null?originalIcon:form.optString("institution")};
    // Form-local draft: moving temporarily to Cash hides the control, but switching back before Save restores it.
    final List<String> networks=new ArrayList<>(CardNetworkUi.read((form==null?existing:form).optJSONArray("networks")));
    LinearLayout body = col(), swatches = col();
    space(body, 6);
    full(body, txt(Lang.t("账户类型"), 13, SUB, true));
    space(body, 7);
    full(body, swatches);
    space(body, 14);
    LinearLayout fields = col();
    fields.setBackground(box(FIELD, 15, 0));
    fields.setClipToOutline(true);
    full(body, fields);
    EditText name = edit(Lang.t("例如 ") + Lang.t(EXAMPLES[style[0]]), existing.optString("name"), 28);
    name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
    full(fields, accountField(Lang.t("账户名称"), name, null));
    LinearLayout currencyBox=col();accountDivider(fields);full(fields,currencyBox);
    LinearLayout badge=col();
    if(profile.readable){accountDivider(fields);full(fields,badge);}
    LinearLayout networkGroup=col();full(fields,networkGroup);
    Runnable networksRedraw=new Runnable(){
      public void run(){
        networkGroup.removeAllViews();
        boolean visible=CardNetworks.eligible(style[0]);networkGroup.setVisibility(visible?View.VISIBLE:View.GONE);
        if(!visible)return;
        accountDivider(networkGroup);
        String title=Lang.either("卡组织","Card networks");
        TextView value=networks.isEmpty()?txt(Lang.either("未设置（选填）","Not set (optional)"),14,SUB,false)
            :CardNetworkUi.caption(Forms.this,"",networks,"",TEXT);
        View arrow=accountPickerArrow();
        LinearLayout field=accountField(title,value,arrow);
        field.setContentDescription(title+", "+(networks.isEmpty()?Lang.either("未设置","Not set"):CardNetworks.names(networks)));
        full(networkGroup,act(field,()->CardNetworkUi.pick(Forms.this,networks,chosen->{networks.clear();networks.addAll(chosen);run();})));
      }
    };
    Runnable badgeRedraw=new Runnable(){
      public void run(){
        badge.removeAllViews();
        AccountIcons.Item i=AccountIcons.resolve(style[0],institution[0]);
        String caption=Lang.either("机构图标","Institution icon");
        String label=AccountIcons.get(institution[0])==null?Lang.either("跟随账户类型","Use account type icon"):i.title();
        LinearLayout row=line(i.glyph(),i.color,caption,label,
          ()->InstitutionPicker.show(Forms.this,institution[0],style[0],name.getText().toString(),value->{institution[0]=value;run();}));
        pad(row,14,6);full(badge,row);
      }
    };
    Runnable redraw =
        new Runnable() {
          public void run() {
            name.setHint(Lang.t("例如 ") + Lang.t(EXAMPLES[style[0]]));
            badgeRedraw.run(); networksRedraw.run();
            swatches.removeAllViews();
            int[] order = {0, 6, 1, 7, 3, 2, 4, 5};
            columns(
                swatches,
                4,
                8,
                index -> {
                  int n = order[index];
                  boolean chosen = n == style[0];
                  AccountIcons.Item typeIcon=AccountIcons.defaultForStyle(n);
                  LinearLayout l = col();
                  l.setGravity(CENTER);
                  l.setMinimumHeight(dp(64));pad(l,S4,S4);
                  l.setBackground(
                      box(chosen ? alpha(typeIcon.color, 26) : FIELD, 14, chosen ? typeIcon.color : EDGE));
                  l.setSelected(chosen);
                  add(l, tile(typeIcon.glyph(), typeIcon.color, 32), 32, 32);
                  space(l, 3);
                  TextView type = txt(Lang.t(STYLES[n]), 12, chosen ? TEXT : SUB, chosen);
                  type.setGravity(CENTER);
                  full(l,type);
                  return act(
                      l,
                      () -> {
                        style[0] = n;
                        run();
                      });
                },
                W);
          }
        };
    redraw.run();
    accountDivider(fields);
    TextView date = number(existing.optString("start", day.toString()), 16, TEXT);
    showDate(date, existing.optString("start", day.toString()));
    date.setTypeface(Typeface.DEFAULT);
    ImageView calendar = icon("calendar", 20, SKY);
    pad(calendar, 14, 14);
    full(fields, act(accountField(Lang.t("开始日期"), date, calendar), () -> date(date)));
    accountDivider(fields);
    EditText value = amount(fresh ? "" : FxCurrency.format(existing.optLong("base"),currency[0],false), true);
    value.setTextSize(18);
    value.setContentDescription(Lang.t("起始余额")+" · "+currency[0]);
    value.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
    TextView plus = txt("±", 21, SKY, true);
    plus.setGravity(CENTER);
    plus.setBackground(box(Color.TRANSPARENT, 24, 0));
    plus.setContentDescription(Lang.t("切换余额正负号"));
    act(plus, () -> {
      String str = amountText(value);
      value.setText(str.startsWith("-") ? str.substring(1) : "-" + str);
      value.setSelection(value.length());
    });
    full(fields, accountField(Lang.t("起始余额"), value, plus));
    LinearLayout rateBox=col();full(fields,rateBox);
    EditText openingFx=FxUi.decimal(this,"",openRates.optString(currency[0],FxCurrency.decimalRate(existing.optLong("openingRate"))));
    Runnable currencyDraw=new Runnable(){public void run(){
      currencyBox.removeAllViews();rateBox.removeAllViews();
      String c=currency[0];TextView val=txt(c+" · "+FxCurrency.name(c),14,TEXT,true);
      LinearLayout row=accountField(Lang.t("币种"),val,fresh?accountPickerArrow():null);
      row.setContentDescription(Lang.t("币种")+", "+c+", "+FxCurrency.name(c));
      full(currencyBox,fresh?act(row,()->FxUi.choose(Forms.this,Lang.t("币种"),c,selected->{
        put(openRates,c,openingFx.getText().toString());currency[0]=selected;openingFx.setText(openRates.optString(selected));run();})):row);
      value.setContentDescription(Lang.t("起始余额")+" · "+c);value.setHint(FxCurrency.digits(c)==0?"0":"0.00");
      if(!c.equals("CNY")){accountDivider(rateBox);LinearLayout inner=col();pad(inner,14,8);full(rateBox,inner);
        String title=FxUi.tr("期初汇率（选填）","Opening rate (optional)");full(inner,txt(title,13,SUB,true));
        full(inner,FxUi.rateRow(Forms.this,openingFx,c,"CNY",title));}
    }};currencyDraw.run();
    EditText tail = fresh && profile.readable ? tailField("") : null;
    if (tail != null) {
      accountDivider(fields);
      full(fields, accountField(Lang.either("账户尾号（仅本机）","Last digits (this device)"), tail, null));
      value.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
    }
    name.setNextFocusForwardId(value.getId());
    name.setNextFocusDownId(value.getId());
    TextView help = txt(FxUi.tr("期初余额按账户币种填写。留空表示零，欠款可填负数。账户建好后不能更改币种。外币期初汇率可以暂不填；补填前，期初余额不会计入历史估值。","Enter the opening balance in the account currency. Leave it blank for zero or use a negative amount for debt. You can’t change the currency later. If you leave the opening rate blank, the opening balance is excluded from historical valuations until you add it."), 12, SUB, false);
    help.setLineSpacing(dp(2), 1f);
    help.setPadding(dp(4), dp(8), dp(4), dp(3));
    full(body, help);
    if (!fresh) {
      space(body, 11);
      LinearLayout actions = col();
      actions.setBackground(box(FIELD, 15, 0));
      actions.setClipToOutline(true);
      full(actions, accountAction("list", Lang.t("管理关联流水"), SKY, () -> list(key, "", "", true)));
      accountDivider(actions);
      full(actions, accountAction("trash", Lang.t("删除账户"), RED,
          () -> confirm(Lang.t("删除账户？"), Lang.t("有关联流水时无法删除。可先在「管理关联流水」中批量处理。"),
              Lang.t("删除"), () -> save(obj("op", "delete", "id", "a/" + key),
                  profile.payment().equals(key) ? Lang.t("账户已删除，请重新选择默认付款账户") : Lang.t("账户已删除"),
                  () -> {
                    reset();
                    if (profile.readable) updateLocal(profile.change(key, null, false), Lang.t("账户已删除，本机偏好清理失败"));
                  }))));
      full(body, actions);
    }
    if(form!=null){
      name.setText(form.optString("name")); value.setText(form.optString("amount"));showDate(date,form.optString("day"));
      if(tail!=null)tail.setText(form.optString("tail"));
    }
    Dialog win=panel(
        fresh ? Lang.t("添加账户") : Lang.t("编辑账户"),
        body,
        fresh ? Lang.t("创建账户") : Lang.t("保存修改"),
        () -> {
          String start = isoDate(date);
          String digits = tail == null ? "" : tail.getText().toString();
          if (!digits.matches("[0-9]{0,4}")) { note(Lang.t("尾号仅支持数字")); return; }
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
                  "style",style[0],"currency",currency[0],"openingRate",currency[0].equals("CNY")?"":openingFx.getText().toString(),
                  "networks",CardNetworks.eligible(style[0])?new JSONArray(networks):new JSONArray()),
              fresh ? Lang.t("账户已创建") : Lang.t("账户已更新"),
              () -> {
                if (profile.readable && (!originalIcon.equals(institution[0]) || fresh && !digits.isEmpty())) {
                  JSONObject prefs=profile.account(key), item=obj(); 
                  for(java.util.Iterator<String> it=prefs.keys();it.hasNext();){String k=it.next();put(item,k,prefs.opt(k));}
                  put(item,"institution",institution[0]);
                  if(fresh)put(item,"tail",digits);
                  updateLocal(profile.change(key,item,profile.payment().equals(key)), Lang.either("账户已保存，本机图标或尾号未能保存","Account saved; local icon or last digits could not be saved."));
                  InstitutionPicker.remember(Forms.this,institution[0]);
                }
                if (fresh) {
                  reset();
                  onDay = "";
                  month = YearMonth.from(LocalDate.parse(start));
                  if (page != 3) page = 0;
                }
              });
        });
    accountWindow=win;
    redrawAccount=()->{put(openRates,currency[0],openingFx.getText().toString());account(original,obj("currency",currency[0],"openingDrafts",openRates,"id",key,"style",style[0],"institution",institution[0],"networks",new JSONArray(networks),"name",name.getText().toString(),
        "amount",value.getText().toString(),"day",isoDate(date),"tail",tail==null?"":tail.getText().toString()));};
    win.setOnDismissListener(dialog->{
      if(sheet==win)sheet=null;
      if(accountWindow==win){accountWindow=null;redrawAccount=null;}
      interactionFinished();
    });
  }

  void details(JSONObject a) {
    String id = a.optString("id");
    LinearLayout body = col();
    List<String> cardMarks=CardNetworkUi.read(a.optJSONArray("networks"));
    String curr=FxUi.ccy(a),suffix=FxUi.tr(" · 当前余额 · "," · Current balance · ")+curr;
    if(cardMarks.isEmpty())label(body, Lang.t(STYLES[a.optInt("style")]) + suffix);
    else {space(body,12);full(body,CardNetworkUi.caption(this,Lang.t(STYLES[a.optInt("style")]),cardMarks,suffix,SUB));space(body,7);}
    full(body, number(FxUi.balance(Forms.this,a), 31, TEXT));
    if(!curr.equals(FxRates.base(this))){hint(body,FxUi.estimate(this,a));FxUi.credit(this,body);}
    hint(body, (Lang.en ? "Since " + Lang.displayDate(LocalDate.parse(a.optString("start"))) + " · Opening balance " : a.optString("start") + " 起　期初余额 ") + FxUi.label(this,curr,a.optLong("base"),!curr.equals("CNY")));
    space(body, 10);
    full(body, line("list", BLUE, Lang.t("账户流水"), Lang.t("全部日期 · 支持多选删除"), () -> list(id, "", "", true)));
    divider(body);
    if (profile.archived(id)) {
      hint(body, Lang.t("已归档 · 余额仍计入总资产"));
      panel(name(id), body, Lang.t("恢复账户"), () -> setArchive(a, false));
      return;
    }
    if (activeCount > 1) {
      full(body, line("转账", PURPLE, Lang.t("转出"), Lang.t("转到另一个账户"), () -> transferFrom(id)));
      divider(body);
    }
    full(body, line("edit", MINT, Lang.t("编辑账户"), Lang.t("名称、类型、起始日与余额"), () -> account(a)));
    divider(body);
    full(body, line("wallet", PURPLE, Lang.t("账户偏好"), Lang.t("置顶、默认付款、尾号、颜色与归档"), () -> preferences(a)));
    panel(name(id), body, Lang.t("用此账户记账"), () -> transaction(null, id, false));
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

  LinearLayout categoryHeading(String title,Runnable search){return categoryHeading(title,search,null);}
  LinearLayout categoryHeading(String title,Runnable search,View extra){
    TextView label=txt(title,13,SUB,true);
    LinearLayout actions=row(),button=row();actions.setGravity(END|CENTER_VERTICAL);
    pad(button,S8,0);add(button,icon("search",16,SKY),16,16);space(button,S4);
    TextView searchLabel=txt(Lang.t("搜索分类"),13,SKY,true);
    add(button,searchLabel,H,H);button.setMinimumHeight(dp(HIT));
    add(actions,act(button,search),H,H);if(extra!=null)add(actions,extra,HIT,HIT);
    LinearLayout line=new LinearLayout(this){
      @Override protected void onMeasure(int ws,int hs){
        // Keep the instruction whole. Give the actions their own trailing row only when necessary.
        int available=MeasureSpec.getSize(ws)-getPaddingLeft()-getPaddingRight();
        actions.measure(MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        boolean stack=MeasureSpec.getMode(ws)!=MeasureSpec.UNSPECIFIED &&
            label.getPaint().measureText(label.getText().toString())+dp(S8)+actions.getMeasuredWidth()>available;
        setOrientation(stack?VERTICAL:HORIZONTAL);
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)label.getLayoutParams(),ap=(LinearLayout.LayoutParams)actions.getLayoutParams();
        lp.width=stack?W:0;lp.weight=stack?0:1;lp.rightMargin=stack?0:dp(S8);lp.topMargin=stack?dp(S8):0;
        ap.width=stack?W:H;
        super.onMeasure(ws,hs);
      }
    };
    line.setGravity(CENTER_VERTICAL);line.setBaselineAligned(false);line.setMinimumHeight(dp(HIT));
    full(line,label);add(line,actions,H,H);return line;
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
      cell.setMinimumHeight(dp(54));pad(cell,S4,S4);
      cell.setSelected(active);
      cell.setContentDescription(shown + (active ? Lang.t("，已选中") : ""));
      cell.setBackground(box(active ? alpha(tint, 40) : FIELD, 14, active ? tint : 0));
      add(cell, icon(library.glyph(type, group), 21, tint), 21, 21);
      space(cell, 4);
      TextView label = txt(shown, 12, active ? TEXT : SUB, active);
      label.setGravity(CENTER);
      full(cell,label);
      return act(cell, () -> choose.accept(group));
    }, W);
  }

  void pickDetail(String type, String group, String current, boolean filtering,
                  java.util.function.Consumer<String> done) {
    String direction = type.equals("out") ? Lang.t("支出") : Lang.t("收入");
    EditText field = edit(Lang.t("搜索全部") + direction + Lang.t("分类、别名或拼音"), "", 40);
    field.setTextSize(14);
    field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    LinearLayout searchBar = row();
    searchBar.setBackground(box(FIELD, 15, 0));
    field.setBackground(null);
    grow(searchBar, field, H);
    ImageView clear = control("close", Lang.t("清空搜索"), () -> field.setText(""));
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
    scrollFeedback(list);
    LinearLayout head = col();
    full(head, searchBar);
    TextView summary = number("", 13, SKY);
    summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    pad(summary, 4, 0);
    add(head, summary, W, 34);
    class Results extends BaseAdapter {
      final ArrayList<java.util.function.Supplier<View>> lines = new ArrayList<>();
      int generation;
      String status = Lang.t("正在加载分类…");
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
      final TextView apply = button(Lang.t("完成"), true, this::confirmChoice);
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
        apply.setText(root.isEmpty() || !chosen.isEmpty() ? Lang.t("完成") : (filtering ? Lang.t("全部") : Lang.t("仅记")) + shown);
        summary.setText(root.isEmpty() ? Lang.t("同一大类下最多选 3 项") : chosen.isEmpty()
            ? (filtering ? Lang.t("全部") + shown : shown + Lang.t(" · 不细分"))
            : shown + "   " + chosen.size() + "/3   " + library.detailsLabel(type,key()));
      }
      void confirmChoice() {
        if (picker != window || !window.isShowing()) return;
        if (root.isEmpty()) { note(Lang.t("请选择分类")); return; }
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
            if (chosen.size() == 3) { note(Lang.t("最多选择 3 项，请先取消一项")); return; }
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
        String title = whole ? (filtering ? Lang.t("全部") + shown : Lang.t("不细分 · ") + shown)
            : library.name(type, key);
        String sub = whole ? (filtering ? Lang.t("包括未细分和所有细分") : Lang.t("仅记录大类"))
            : shown + " · " + Lang.t(section);
        return act(option(library.glyph(type, key), colorFor(type, key), title, browsing ? "" : sub,
                          null, marked(key)), () -> commit(key));
      }
      void display(JSONArray items, boolean browsing) {
        lines.clear();
        status = Lang.t("没有匹配的分类，试试更短的词或拼音");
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
            label(part, Lang.t(section));
            int n = group.equals("数字服务") && size % 2 == 0 ? (paneWidth() >= 420 ? 4 : 2) : 3;
            columns(part, n, size, index -> {
              String name = items.optJSONArray(start + index).optString(2);
              String key = group + "·" + name;
              boolean active = marked(key);
              TextView v = chip(library.name(type, key), active, () -> commit(key));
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
        status = Lang.t("正在查找…");
        if (term.isEmpty() && group.isEmpty()) {
          lines.add(() -> {
            LinearLayout roots = col();
            label(roots, Lang.en ? direction+" categories" : direction+"分类");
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
                if (ticket == generation && picker == window) {
                  if(Lang.en && !term.isEmpty()) {
                    // Supplement native alias/pinyin matches with localized labels. Keep native IDs.
                    Set<String> known=new HashSet<>();
                    for(int n=0;n<items.length();n++){JSONArray p=items.optJSONArray(n);known.add(p.optString(0)+"·"+p.optString(2));}
                    String lower=term.toLowerCase(Locale.ROOT);
                    for(String parent:library.keys(type,"",filtering)){
                      if(!group.isEmpty()&&!group.equals(parent))continue;
                      if(library.name(type,parent).toLowerCase(Locale.ROOT).contains(lower)&&known.add(parent+"·"))
                        items.put(new JSONArray().put(parent).put("-").put(""));
                      for(String id:library.keys(type,parent,filtering)){
                        String leaf=id.substring(parent.length()+1);
                        if(library.name(type,id).toLowerCase(Locale.ROOT).contains(lower)&&known.add(id))
                          items.put(new JSONArray().put(parent).put("全部细分").put(leaf));
                      }
                    }
                  }
                  display(items,term.isEmpty());
                }
              });
            } catch (Exception error) {
              runOnUiThread(() -> {
                if (ticket != generation || picker != window) return;
                status = Lang.t("分类加载失败，请关闭后重试");
                notifyDataSetChanged();
              });
            }
          });
        }, term.isEmpty() ? 0 : 90);
      }
    }
    Results results = new Results();
    if (!filtering) {
      String create = group.isEmpty() ? Lang.t("新建大类") : Lang.t("新建细分");
      add(searchBar, control("add", create, () -> {
        Set<String> prior = new TreeSet<>(results.chosen);
        if (!group.isEmpty() && group.equals(results.root) && prior.size() == 3) {
          note(Lang.t("最多选择 3 项，请先取消一项"));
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
    results.window = showPanel(group.isEmpty() ? Lang.en ? "Search "+direction.toLowerCase(Locale.ROOT)+" categories" : "搜索"+direction+"分类" : library.name(type, group) + Lang.either("细分"," subcategories"),
                               list, head, null, null, true, results.apply);
    results.updateSummary();
    results.search("");
    if (group.isEmpty()) focus(field);
  }

  void transaction(JSONObject existing, String chosen, boolean copy) {
    if (existing != null && !requireVisibleAmounts()) return;
    if ((existing == null || copy) && activeCount == 0) {
      noActiveAccount();
      return;
    }
    if (copy && (!active(existing.optString("a")) ||
        "move".equals(existing.optString("kind")) && !active(existing.optString("b")))) {
      note(Lang.t("请先恢复已归档账户，再复制流水"));
      return;
    }
    new Editor(existing, chosen, copy).show();
  }

  // Forecast is not a transaction: this opens the ordinary transfer editor with no amount.
  void planTransferTo(String id){
    if(!active(id)||activeCount<2)return;
    java.util.List<String> choices=new java.util.ArrayList<>();
    for(int i=0;i<accounts.length();i++){String candidate=accounts.optJSONObject(i).optString("id");if(active(candidate)&&!candidate.equals(id))choices.add(candidate);}
    accountChooser(PlanUi.tr("选择转出账户","Choose the source account"),choices,"",k->{
      Editor e=new Editor(null,choices.get(k),false);e.type="move";e.cat="转账";e.to=id;e.today=true;e.show();
    });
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
      note(Lang.t("请先添加第二个账户"));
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
        "srcCurrency", e.currency(), "dstCurrency", FxUi.ccy(byId.get(e.to)),
        "date", isoDate(e.date), "note", e.noteField.getText().toString(),
        "expression", e.amount.getText().toString(),"fxDraft",e.fxFields.draft());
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
    if (!"out".equals(type) && !"in".equals(type) && !"move".equals(type)) return false;
    if (!active(from) || type.equals("move") && (!active(to) || from.equals(to))) {
      note(Lang.t("草稿账户已不可用，请重新选择"));
      return false;
    }
    // Never reinterpret the saved expression or rate in a different currency.
    if (draft.has("srcCurrency") && !FxUi.ccy(byId.get(from)).equals(draft.optString("srcCurrency"))
        || type.equals("move") && draft.has("dstCurrency") && !FxUi.ccy(byId.get(to)).equals(draft.optString("dstCurrency"))) {
      note(Lang.either("账户币种已变更，请重新输入金额和汇率。","Account currency changed. Re-enter the amount and rate."));
      return false;
    }
    Editor e = new Editor(null, from, false);
    e.type = type;
    e.to = to;
    e.cat = draft.optString("cat");
    if (!library.available(type, e.cat)) {
      e.cat = "";
      note(Lang.t("原分类不可用，请重新选择分类"));
    }
    e.fxFields.restore(draft.optJSONObject("fxDraft"));e.show();
    showDate(e.date,draft.optString("date"));
    e.noteField.setText(draft.optString("note"));
    e.amount.setText(draft.optString("expression"));
    e.amount.setSelection(e.amount.length());
    return true;
  }

  void redrawEntryLanguage() {
    Editor e=openEditor;
    if(e==null || e.window!=sheet || !e.window.isShowing())return;
    String expression=e.amount.getText().toString(), memo=e.noteField.getText().toString(), iso=isoDate(e.date);
    int cursor=e.amount.getSelectionEnd(), memoCursor=e.noteField.getSelectionEnd();
    boolean focusMemo=e.noteField.hasFocus();
    Editor copy=new Editor(e.old.length()==0?null:e.old,e.from,e.copy);
    copy.type=e.type;copy.cat=e.cat;copy.id=e.id;copy.from=e.from;copy.to=e.to;
    copy.today=e.today;copy.explicitSource=e.explicitSource;copy.drafts.putAll(e.drafts);
    copy.fxFields.restore(e.fxFields.draft());copy.show();showDate(copy.date,iso);copy.noteField.setText(memo);copy.amount.setText(expression);
    copy.amount.setSelection(Math.max(0,Math.min(cursor,copy.amount.length())));
    if(focusMemo){copy.noteField.requestFocus();copy.noteField.setSelection(Math.max(0,Math.min(memoCursor,copy.noteField.length())));}
  }

  @Override void forgetUndo() {
    if (undoBar == null) return;
    if (undoBar.getParent() instanceof ViewGroup) ((ViewGroup)undoBar.getParent()).removeView(undoBar);
    undoBar = null;
  }

  void offerUndo(String id, String when, LinearLayout footer) {
    forgetUndo();
    LinearLayout bar = row();
    bar.setBackground(box(0xff284257, 19, EDGE));
    pad(bar, 14, 0);
    grow(bar, one(Lang.t("已记账  ·  ") + when, 13, TEXT, true), 48);
    add(bar, chip(Lang.t("撤销"), true, () -> {
      if (bar != undoBar || saving || locked || !foreground) return;
      work(() -> {
        Core.save(getApplicationContext(), obj("op", "delete", "id", "r/" + id), EMPTY);
        return true;
      }, ok -> {
        refresh(false);
        note(Lang.t("已撤销这笔流水"));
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
    updateLocal(profile.remember(type, cat), Lang.t("最近分类未能保存，流水已入账"));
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

  /** Pinned editor action row: measure labels at their FINAL weighted width before equalizing height. */
  final class EntryActionRow extends LinearLayout {
    EntryActionRow(){super(Forms.this);setOrientation(HORIZONTAL);setBaselineAligned(false);setGravity(CENTER_VERTICAL);}
    @Override protected void onMeasure(int ws,int hs){
      final int w=MeasureSpec.getSize(ws);
      if(w==0||MeasureSpec.getMode(ws)==MeasureSpec.UNSPECIFIED){super.onMeasure(ws,hs);return;}
      int room=w-getPaddingLeft()-getPaddingRight(),need=dp(50);float weights=0;
      for(int i=0;i<getChildCount();i++){
        View v=getChildAt(i);if(v.getVisibility()==GONE)continue;LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();
        room-=p.leftMargin+p.rightMargin;
        if(p.weight>0)weights+=p.weight;else room-=Math.max(0,p.width);
      }
      for(int i=0;i<getChildCount();i++){
        View v=getChildAt(i);if(v.getVisibility()==GONE)continue;LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();
        if(p.weight<=0)continue;
        int cell=Math.max(1,(int)(Math.max(0,room)*p.weight/weights));room-=cell;weights-=p.weight;
        v.measure(MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
        need=Math.max(need,v.getMeasuredHeight()+p.topMargin+p.bottomMargin);
      }
      int height=resolveSize(need+getPaddingTop()+getPaddingBottom(),hs);
      for(int i=0;i<getChildCount();i++){
        LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)getChildAt(i).getLayoutParams();
        if(p.weight>0)p.height=Math.max(0,height-getPaddingTop()-getPaddingBottom()-p.topMargin-p.bottomMargin);
      }
      super.onMeasure(ws,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
    }
  }

  class Editor {
    Dialog window;
    LinearLayout footer;
    final JSONObject old;
    final boolean editMode, copy;
    final FxEntryFields fxFields;
    String currency(){return FxUi.ccy(byId.get(from));}
    String calc(){return FxCurrency.format(Calculator.evaluate(amountText(amount),FxCurrency.digits(currency())),currency(),false);}
    String id, from, to, cat, type;
    final Map<String, String> drafts = new HashMap<>();
    EditText amount, noteField;
    TextView date, preview, amountUnit;
    boolean keypadHidden;

    void bindAmountUnit() {
      String code=currency(); // Must match calc(): valuation preference and transfer destination do not apply.
      amountUnit.setText(code);
      amount.setHint(keypadHidden ? Lang.t("点此输入金额") : (FxCurrency.digits(code)==0 ? "0" : "0.00"));
    }
    boolean today, explicitSource;
    LinearLayout body = col(), modes = row(), categories = col(), accountsRow = col();

    Editor(JSONObject existing, String chosen, boolean repeat) {
      old = existing == null ? obj() : existing;
      copy = repeat;fxFields=new FxEntryFields(Forms.this,old,copy);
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
      LinearLayout amountLine = col();
      amount = amount(old.has("value") ? FxCurrency.format(old.optLong("value"),currency(),false) : "", false);
      amount.setShowSoftInputOnFocus(false);
      amount.setBackgroundColor(0);
      amount.setGravity(START | CENTER_VERTICAL);
      amount.setTextSize(29);
      pad(amount, 0, 0);
      amount.setSingleLine(true);
      amountUnit = txt("", 18, SUB, true);
      bindAmountUnit();
      amount.setCursorVisible(amount.length() > 0);
      full(amountLine,EntryAmountRule.field(Forms.this,amount,amountUnit));
      // Give the result a separate line only for expressions: it must not steal edit width.
      preview = txt("", 15, SKY, true);
      preview.setFontFeatureSettings("tnum");preview.setGravity(CENTER);
      full(amountLine, preview);
      full(body, categories);
      LinearLayout fields = col();
      fields.setBackground(box(FIELD, 15, 0));
      fields.setClipToOutline(true);
      full(body, fields);
      full(fields, accountsRow);full(fields,fxFields.box);
      accountDivider(fields);
      date = number("", 14, TEXT);
      showDate(date, editMode ? old.optString("day") : when());
      date.setTypeface(Typeface.DEFAULT);
      LinearLayout meta = row(), dayLine = row();
      pad(dayLine, 12, 0);
      add(dayLine, icon("calendar", 17, SKY), 17, 17);
      space(dayLine, 7);
      add(dayLine, date, Lang.en ? 106 : 90, 48);
      add(meta, act(dayLine, () -> date(date)), H, 48);
      noteField = edit(Lang.t("添加备注"), old.optString("note"), 100);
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
        full(extras, accountAction("calendar", Lang.t("复制到今天"), SKY, () -> transaction(old, "", true)));
        accountDivider(extras);
        full(extras, accountAction("trash", Lang.t("删除流水"), RED, () ->
            confirm(Lang.t("删除这笔流水？"), Lang.t("相关余额和统计会同时更新。同步时会保留删除记录。"),
                    Lang.t("确认删除"), () -> save(obj("op", "delete", "id", "r/" + id),
                                           Lang.t("流水已删除"), () -> offset = 0))));
        full(body, extras);
      }
      redraw();
      footer = col();
      LinearLayout actions = new EntryActionRow();
      space(footer, 8);
      amount.addTextChangedListener(new android.text.TextWatcher() {
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        public void onTextChanged(CharSequence s, int start, int before, int count) {}
        public void afterTextChanged(android.text.Editable s) { updatePreview(); }
      });
      updatePreview();
      if (!editMode) {
        TextView again=button(Lang.t("再记"),false,()->submit(true));
        // At large font scale the English label may wrap. Derive row height from its actual text.
        again.setMinHeight(dp(50));if(slim())pad(again,S4,S4);
        actions.addView(again,new LinearLayout.LayoutParams(0,H,1f));
        space(actions, 8);
      }
      TextView done=button(editMode ? Lang.t("保存修改") : Lang.t("完成"),true,()->submit(false));
      done.setMinHeight(dp(50));
      actions.addView(done,new LinearLayout.LayoutParams(0,H,editMode?1f:2f));
      full(footer, actions);
      window = showPanel(editMode ? Lang.t("编辑流水") : copy ? Lang.t("复制到今天") : Lang.t("记一笔"),
          body, amountLine, null, null, false, footer, modes);
      openEditor = this;
      window.setOnDismissListener(d -> {
        if (sheet == window) sheet = null;
        if (openEditor == this) openEditor = null;
        interactionFinished();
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
        {"7","8","9","÷","⌫"}, {"4","5","6","×",Lang.t("清空")},
        {"1","2","3","−","="}, {".","0","00","+",Lang.t("收起")}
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
          if (key.equals("⌫")) v.setContentDescription(Lang.t("退格"));
          grow(keys, act(v, () -> {
            if (key.equals(Lang.t("收起"))) {
              pad.setVisibility(View.GONE);
              hideKeyboard();
              keypadHidden=true;bindAmountUnit();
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
        keypadHidden=false;bindAmountUnit();
      });
    }

    void press(String key) {
      hideKeyboard();
      int start = Math.max(0, Math.min(amount.getSelectionStart(), amount.getSelectionEnd()));
      int end = Math.max(start, Math.max(amount.getSelectionStart(), amount.getSelectionEnd()));
      if (key.equals(Lang.t("清空"))) amount.setText("");
      else if (key.equals("⌫")) {
        amount.getText().delete(start == end ? Math.max(0, start - 1) : start, end);
      } else if (key.equals("=")) {
        try {
          amount.setText(calc());
          amount.setSelection(amount.length());
        } catch (IllegalArgumentException ex) { note(Lang.error(ex.getMessage())); }
      } else if (amount.length() - (end - start) + key.length() <= 64) {
        amount.getText().replace(start, end, key);
      } else note(Lang.t("算式过长"));
    }

    void updatePreview() {
      amount.setCursorVisible(amount.length() > 0);
      String text = amountText(amount);
      boolean expression = text.matches(".*[+×÷-].*");
      preview.setVisibility(expression ? View.VISIBLE : View.GONE);
      try {
        preview.setText("= "+currency()+" "+calc());
      } catch (IllegalArgumentException error) {
        preview.setText("…");
      }
    }

    void redraw() {
      modes.removeAllViews();
      categories.removeAllViews();
      accountsRow.removeAllViews();bindAmountUnit();updatePreview();
      for (int i = 0; i < 3; i++) {
        int k = i;
        if (i > 0) space(modes, 6);
        grow(
            modes,
            chip(
                Lang.t(TITLES[i]),
                type.equals(TYPES[i]),
                () -> {
                  if (k == 2 && sortedIds().size() < 2) {
                    note(Lang.t("请先在账户页添加第二个账户"));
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
        hint(categories,FxUi.tr("转账只在账户之间移动资金，不算收入或支出。如有手续费，将从转出账户扣除并计为支出。","A transfer moves money between accounts without counting as income or spending. Any fee is taken from the sending account and counted as an expense."));
        space(categories, 12);
        selector(Lang.t("转出账户"), true);
        accountDivider(accountsRow);
        selector(Lang.t("转入账户"), false);
      } else {
        categoryGrid(categories, type, cat, false, group -> {
          if (!group.equals(cat)) {
            cat = group;
            redraw();
          }
        });
        shortcuts();
        selector(Lang.either("账户", "Account"), true);
      }
      fxFields.bind(type,currency(),FxUi.ccy(byId.get(to)));
    }

    void shortcuts() {
      String root = parentCat(cat);
      if (root.isEmpty()) {
        JSONArray recent = new JSONArray(), history = profile.recent(type);
        for (int i=0; i<history.length(); i++)
          if (library.available(type, history.optString(i))) recent.put(history.optString(i));
        if (recent.length() == 0 || hidden) {
          full(categories,categoryHeading(Lang.t("点选大类即可记账"),()->chooseDetail(""),control("add", Lang.t("新建大类"), this::createRoot)));
          return;
        }
        LinearLayout strip = row(), options = row();
        HorizontalScrollView scroller = new HorizontalScrollView(Forms.this);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(options);
        add(options, txt(Lang.t("最近"), 12, SUB, true), H, 48);
        for (int i = 0; i < recent.length(); i++) {
          String value = recent.optString(i);
          space(options, 6);
          add(options, chip(library.title(type, value), false, () -> { cat = value; redraw(); }), H, 36);
        }
        grow(strip, scroller, 48);
        add(strip, control("search", Lang.t("搜索分类"), () -> chooseDetail("")), 44, 44);
        add(strip, control("add", Lang.t("新建大类"), this::createRoot), 44, 44);
        full(categories, strip);
        return;
      }
      Set<String> selected = new TreeSet<>(detailsOf(cat));
      List<String> items = library.keys(type, root, false);
      LinkedHashSet<String> choices = EntryUi54.inlineChoices(root, selected, items,
          items.stream().allMatch(id -> library.rank(type,id)==Integer.MAX_VALUE));
      LinearLayout row = row(), options = row();
      HorizontalScrollView strip = new HorizontalScrollView(Forms.this);
      strip.setHorizontalScrollBarEnabled(false);
      strip.addView(options);
      if (choices.isEmpty()) add(options, one(Lang.t("仅记") + library.name(type,root), 13, SUB, true), H, 42);
      for (String name : choices) {
        if (options.getChildCount() > 0) space(options, 5);
        TextView item = chip(library.name(type,root + "·" + name), selected.contains(name), () -> {
          if (!selected.remove(name)) {
            if (selected.size() == 3) { note(Lang.t("同一大类最多选 3 项")); return; }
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
      TextView more = one(Lang.t("更多 ›"), 13, SKY, true);
      more.setGravity(CENTER);
      add(row, act(more, () -> chooseDetail(root)), 56, 48);
      add(row, control("add", Lang.t("新建细分"), () -> {
        if (selected.size() == 3) { note(Lang.t("同一大类最多选 3 项")); return; }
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
      add(line, tile(accountGlyph(a), accountColor(a), 32), 32, 32);
      space(line, 9);
      LinearLayout info = col();
      // The source account is part of the transaction, not a disposable list preview.
      full(info, txt(name(id),15,TEXT,true));
      space(info,S4);
      TextView balance = txt(Lang.t("余额  ") + FxUi.balance(Forms.this,a),12,SUB,false);
      balance.setFontFeatureSettings("tnum");
      full(info,balance);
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
        value = calc();
      } catch (IllegalArgumentException error) {
        note(Lang.error(error.getMessage()));
        return;
      }
      if (!type.equals("move") && cat.isEmpty()) {
        note(Lang.t("请先选择分类"));
        chooseDetail("");
        return;
      }
      String when = isoDate(date);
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
      fxFields.write(event);
      save(
          event,
          editMode ? Lang.t("已更新") : "",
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
              showDate(next.date,when);
              offerUndo(id, when, next.footer);
            }
          });
    }
  }
}
