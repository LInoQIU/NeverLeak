package app.neverleak.android;

import static android.view.Gravity.*;
import static app.neverleak.android.Core.*;
import static app.neverleak.android.Ui.*;

import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.*;
import org.json.*;

// Owns only transient selection and views. Balances and filtered rows always come from Rust.
final class DetailPane {
  final MainActivity a;
  String entryId = "", accountId = "";
  View selectedView;
  final java.util.LinkedHashMap<String,View> rows = new java.util.LinkedHashMap<>();
  int restoreAccountY;
  private volatile int revision;
  private String scope = "";
  DetailPane(MainActivity host) { a = host; }

  void reset() {
    entryId = accountId = scope = "";
  }

  void begin() {
    ++revision;
    selectedView = null;
    rows.clear();
    restoreAccountY = 0;
    if (a.page == 1) {
      String next = a.scopeText() + "/" + a.offset;
      if (!scope.equals(next)) entryId = "";
      scope = next;
    }
  }

  void bind(View row, JSONObject item, boolean wallet) {
    String id = item.optString("id");
    rows.put(id, row);
    if (a.dual()) {
      StateListDrawable colors = new StateListDrawable();
      colors.addState(new int[]{android.R.attr.state_selected}, a.box(SELECTED, 15, 0));
      colors.addState(new int[0], a.box(0, 15, 0));
      row.setBackground(colors);
      int side = a.dp(a.slim() ? 6 : 10);
      row.setPadding(side, row.getPaddingTop(), side, row.getPaddingBottom());
    }
    if (id.equals(wallet ? accountId : entryId)) {
      selectedView = row;
      row.setSelected(a.dual());
    }
    a.act(row, () -> {
      if (a.saving || a.page != (wallet ? 3 : 1)) return;
      if (wallet) accountId = id;
      else entryId = id;
      if (!a.dual()) {
        if (wallet) a.details(item);
        else ReceiptUi.openEntry(a,item);
        return;
      }
      if (row == selectedView) {
        a.reader.smoothScrollTo(0, 0);
        return;
      }
      if (selectedView != null) selectedView.setSelected(false);
      selectedView = row;
      row.setSelected(true);
      if (wallet) account(item);
      else entry(item);
    });
  }

  JSONObject choose(JSONArray rows, int first, int end, boolean wallet) {
    String id = wallet ? accountId : entryId;
    for (int i = first; i < end; ++i) {
      JSONObject row = rows.optJSONObject(i);
      if (row.optString("id").equals(id)) return row;
    }
    JSONObject row = rows.optJSONObject(first);
    if (wallet) accountId = row.optString("id");
    else entryId = row.optString("id");
    return row;
  }

  private LinearLayout start(String name, String action, Runnable click) {
    ++revision;
    restoreAccountY = 0;
    a.readerTitle.removeAllViews();
    a.right.removeAllViews();
    a.reader.scrollTo(0, 0);
    LinearLayout title = a.row();
    a.grow(title, a.one(name, 18, TEXT, true), 46);
    if (action != null) a.add(title, a.toolbarAction("edit", action, click), H, 48);
    a.readerHeader(title);
    return a.right;
  }

  private void field(LinearLayout card, String label, String value) {
    if (value.isEmpty()) return;
    a.divider(card);
    LinearLayout line = a.row();
    line.setGravity(TOP);
    a.pad(line, 0, 13);
    a.add(line, a.txt(label, 13, SUB, false), 70, H);
    TextView text = a.txt(value, 14, TEXT, true);
    text.setGravity(END);
    a.grow(line, text, H);
    a.full(card, line);
  }

  private LinearLayout balance(String glyph, int color, String title, String value, int textColor) {
    LinearLayout card = a.card(), row = a.row(), labels = a.col();
    a.pad(row, 0, 17);
    a.add(row, a.tile(glyph, color, 46), 46, 46);
    a.space(row, 12);
    a.full(labels, a.txt(title, 14, SUB, true));
    a.space(labels, 3);
    a.add(labels, a.number(value, 29, textColor), W, 40);
    a.grow(row, labels, H);
    a.full(card, row);
    return card;
  }

  void entry(JSONObject r) {
    LinearLayout panel = start(Lang.t("流水详情"), Lang.t("编辑"), () -> a.transaction(r, "", false));
    String type=r.optString("kind"),cat=r.optString("cat");
    ReceiptUi.entry(a,panel,r);
    a.space(panel, 14);
    a.full(panel, a.button(Lang.t("复制到今天"), false, () -> a.transaction(r, "", true)));
    if (r.optBoolean("related")) a.hint(panel, Lang.t("这笔流水通过分类关联匹配。"));

    // Compare only rows from the active result page, respecting every search filter.
    JSONArray page = a.data.optJSONArray("rows"), peers = new JSONArray();
    String group = Forms.parentCat(cat);
    for (int i = 0; i < page.length(); ++i) {
      JSONObject other = page.optJSONObject(i);
      if (!other.optString("id").equals(r.optString("id"))
          && type.equals(other.optString("kind"))
          && group.equals(Forms.parentCat(other.optString("cat")))) peers.put(other);
    }
    if (peers.length() > 0) {
      a.space(panel, 21);
      LinearLayout head = a.row();
      a.grow(head, a.one(Lang.either("本页同类流水","More in this category on this page"),
          15, TEXT, true), 36);
      a.add(head, a.txt(Lang.entries(peers.length()), 13, SUB, false), H, H);
      a.full(panel, head);
      a.entries(panel, peers, true);
    }
  }

  void follow(String id) {
    View row = rows.get(id);
    if (row == null || a.saving || a.selecting) return;
    row.performClick();
    android.graphics.Rect bounds = new android.graphics.Rect();
    row.getDrawingRect(bounds);
    a.scroll.offsetDescendantRectToMyCoords(row, bounds);
    int y = a.scroll.getScrollY(), height = a.scroll.getHeight() - a.scroll.getPaddingBottom();
    if (bounds.top < y || bounds.bottom > y + height) {
      int top = Math.max(0, bounds.centerY() - height / 2);
      if (a.motion()) a.scroll.smoothScrollTo(0, top);
      else a.scroll.scrollTo(0, top);
    }
  }

  void batch() {
    LinearLayout panel = start(Lang.t("已选 ") + Lang.entries(a.selectedCount()), null, null);
    LinearLayout card = a.card();
    a.pad(card, 15, 16);
    a.full(card, a.txt(a.batchScope(), 14, TEXT, true));
    a.hint(card, Lang.allMatching(a.data.optInt("matches")));
    a.full(panel, card);
    JSONArray rows = a.data.optJSONArray("rows"), selected = new JSONArray();
    for (int i = 0; i < rows.length(); ++i) {
      JSONObject r = rows.optJSONObject(i);
      if (a.inverse != a.marks.contains(r.optString("id"))) selected.put(r);
    }
    a.space(panel, 18);
    a.full(panel, a.txt(Lang.t("本页已选 ") + Lang.entries(selected.length()), 15, SUB, true));
    a.entries(panel, selected, true);
  }

  void account(JSONObject item) {
    String id = item.optString("id");
    int style = item.optInt("style");
    LinearLayout panel = start(Lang.t("账户详情"), Lang.t("编辑"), () -> a.account(item));
    long current = item.optLong("balance");
    LinearLayout card = balance(a.accountGlyph(item), a.accountColor(item), a.name(id),
        FxUi.label(a,FxUi.ccy(item),current,true), !a.hidden && current < 0 ? RED : TEXT);
    java.util.List<String> networks=CardNetworkUi.read(item.optJSONArray("networks"));
    if(CardNetworks.eligible(style)&&!networks.isEmpty())a.full(card,CardNetworkUi.caption(a,Lang.either("卡组织","Card networks"),networks,"",SUB));
    field(card,Lang.t("币种"),FxCurrency.name(FxUi.ccy(item))+" · "+FxUi.ccy(item));
    if(!FxUi.ccy(item).equals(FxRates.base(a)))field(card,FxUi.tr("当前估值","Current estimate"),FxUi.estimate(a,item));
    field(card, Lang.t("开始日期"), Lang.displayDate(java.time.LocalDate.parse(item.optString("start"))));
    field(card,Lang.t("期初余额"),FxUi.label(a,FxUi.ccy(item),item.optLong("base"),true));
    a.full(panel, card);
    a.space(panel, 14);
    a.full(panel, a.button(Lang.t("用此账户记账"), true, () -> a.transaction(null, id, false)));
    a.space(panel, 8);
    a.full(panel, a.button(Lang.t("账户偏好"), false, () -> a.preferences(item)));
    if (a.activeCount > 1) {
      a.space(panel, 8);
      a.full(panel, a.button(Lang.t("转出"), false, () -> a.transferFrom(id)));
    }
    a.space(panel, 15);
    LinearLayout title = a.row();
    a.grow(title, a.act(a.one(Lang.shortMonth(a.month) + Lang.either("流水  ⌄"," transactions  ⌄"), 16, TEXT, true),
        a::monthPicker), 48);
    a.add(title, a.toolbarAction("calendar", Lang.t("全部日期"), () -> a.list(id, "", "", true)), H, 48);
    a.full(panel, title);
    LinearLayout rows = a.col();
    a.full(panel, rows);
    a.hint(rows, Lang.t("正在读取…"));
    JSONObject request = a.request();
    put(request, "filter", id);
    put(request, "limit", 12);
    int ticket = revision;
    WORK.execute(() -> {
      // Skip obsolete reads queued during a fold or rapid account switches.
      if (ticket != revision) return;
      try {
        JSONObject response = ask(request, EMPTY);
        a.runOnUiThread(() -> a.onceVisible(() -> {
          if (ticket != revision || a.page != 3 || !a.dual()) return;
          rows.removeAllViews();
          if (response.optInt("matches") == 0) a.hint(rows, Lang.t("这个月还没有流水"));
          else a.entries(rows, response.optJSONArray("rows"), true);
          if (response.optInt("matches") > 12)
            a.full(rows, a.button(Lang.t("查看整月流水"), false, () -> a.list(id, "", "", false)));
          if (restoreAccountY > 0) {
            int y = restoreAccountY;
            a.reader.post(() -> { if (ticket == revision) a.reader.scrollTo(0, y); });
          }
        }));
      } catch (Exception e) {
        a.runOnUiThread(() -> a.onceVisible(() -> {
          if (ticket != revision || a.page != 3 || !a.dual()) return;
          rows.removeAllViews();
          a.full(rows, a.button(Lang.t("重新读取流水"), false, () -> account(item)));
        }));
      }
    });
  }
}
