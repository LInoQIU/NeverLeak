package app.neverleak.android;

import static android.view.Gravity.*;
import static app.neverleak.android.Core.*;
import static app.neverleak.android.Ui.*;

import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.*;

// All monetary totals originate in Rust. The UI stores only transient selection state.
final class CashFlow {
  private final MainActivity a;
  private final AtomicInteger revision = new AtomicInteger();
  private final LinearLayout floating;
  private Runnable pending;
  private TextView[] batchValues;
  private LocalDate focus;

  CashFlow(MainActivity activity) {
    a = activity;
    floating = a.col();
    floating.setElevation(a.dp(5));
    floating.setVisibility(View.GONE);
    a.app.addView(floating, new FrameLayout.LayoutParams(W, H));
    a.act(floating, this::showSelection);
  }

  private TextView amount(int size, int color) {
    TextView v = a.number("", size, color);
    v.setEllipsize(null);
    v.setGravity(END | CENTER_VERTICAL);
    v.setAutoSizeTextTypeUniformWithConfiguration(8, size, 1, TypedValue.COMPLEX_UNIT_DIP);
    return v;
  }

  private TextView line(LinearLayout box, String label, int color, int size, int height) {
    LinearLayout item = a.row();
    TextView title = a.number(label, 13, SUB);
    a.add(item, title, label.length() > 3 ? 78 : 52, height);
    TextView v = amount(size, color);
    a.grow(item, v, height);
    a.full(box, item);
    return v;
  }

  private TextView[] amounts(LinearLayout box, int size, int height) {
    return new TextView[]{line(box, Lang.t("支出"), TEXT, size, height),
        line(box, Lang.t("收入"), MINT, size, height), line(box, Lang.t("净收支"), SKY, size, height)};
  }

  private void display(TextView[] fields, JSONObject t) {
    String mark=t.optInt("unpriced")>0&&!a.hidden?"≈ ":"";
    fields[0].setText(mark+a.cash(t.optLong("expense")));fields[1].setText(mark+a.cash(t.optLong("income")));fields[2].setText(mark+a.signed(t.optLong("net")));
  }

  void cancel() {
    revision.incrementAndGet();
    if (pending != null) floating.removeCallbacks(pending);
    pending = null;
  }

  void place() {
    cancel();
    FrameLayout.LayoutParams bar = (FrameLayout.LayoutParams)
        (a.selecting ? a.batchBar : a.dock).getLayoutParams();
    int extra = 0;
    floating.setVisibility(a.selecting && !a.imeVisible ? View.VISIBLE : View.GONE);
    if (a.selecting) {
      int h = a.low() ? 19 : 24;
      int py = a.low() ? 3 : 7;
      extra = a.dp(h) * 3 + 2 * a.dp(py) + a.dp(6);
      FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(bar.width, extra - a.dp(6), BOTTOM | LEFT);
      p.leftMargin = bar.leftMargin;
      p.bottomMargin = bar.bottomMargin + bar.height + a.dp(6);
      floating.setLayoutParams(p);
      floating.removeAllViews();
      floating.setBackground(a.box(PANEL, 18, EDGE));
      a.pad(floating, 15, py);
      batchValues = amounts(floating, a.low() ? 14 : 16, h);
      TextView net = (TextView)((LinearLayout)floating.getChildAt(2)).getChildAt(0);
      net.setText(Lang.t("净收支  ›"));
      net.setTextColor(SKY);
      net.setContentDescription(Lang.t("净收支，点按查看已选流水日统计"));
    }
    a.scroll.setClipToPadding(a.selecting);
    a.scroll.setPadding(0, 0, 0, a.imeVisible ? 0 : bar.bottomMargin + bar.height + a.dp(6) + extra);
  }

  void update(int count) {
    cancel();
    if (count == 0) {
      display(batchValues, new JSONObject());
      return;
    }
    if (a.hidden) {
      display(batchValues, new JSONObject());
      return;
    }
    for (TextView v : batchValues) v.setText("…");
    int token = revision.get();
    // Coalesce quick checkbox taps. No file writes and no UI lock during aggregation.
    pending = () -> {
      if (revision.get() != token || !a.alive() || !a.selecting) return;
      JSONObject event = a.batchRequest("batchTotals");
      WORK.execute(() -> {
        if (revision.get() != token) return;
        try {
          JSONObject totals = ask(event, EMPTY);
          a.runOnUiThread(() -> {
            if (!a.alive() || !a.selecting || token != revision.get() || a.hidden) return;
            display(batchValues, totals);
          });
        } catch (Exception e) {
          a.runOnUiThread(() -> {
            if (a.alive() && a.selecting && token == revision.get()) {
              for (TextView v : batchValues) v.setText("—");
              a.note(Lang.t("汇总失败，请重新选择流水"));
            }
          });
        }
      });
    };
    floating.postDelayed(pending, 55);
  }

  void showSelection() {
    if (!a.selecting || a.saving || a.selectedCount() == 0) return;
    if (a.hidden) { a.note(Lang.t("金额已隐藏")); return; }
    int token = revision.get();
    JSONObject event = a.batchRequest("batchTotals");
    put(event, "byDay", true);
    a.work(() -> ask(event, EMPTY), result -> {
      if (a.selecting && !a.hidden && token == revision.get())
        showDays(result.optJSONObject("totals"), result.optJSONArray("days"));
    }, a::note);
  }

  private void showDays(JSONObject totals, JSONArray days) {
    LinearLayout header = a.col();
    display(amounts(header, 18, 32), totals);FxUi.historyNote(a,header,totals.optInt("unpriced"));
    if(totals.optLong("fees")>0)a.full(header,a.txt(FxUi.tr("其中手续费支出 · CNY ","Includes fees · CNY ")+a.cash(totals.optLong("fees")),13,SUB,false));
    if (totals.optInt("moves") > 0) {
      line(header, Lang.t("转账 ") + Lang.entries(totals.optInt("moves")), PURPLE, 17, 32)
          .setText(a.cash(totals.optLong("transfer")));
      if (!a.filter.isEmpty())
        line(header, Lang.t("账户净变动"), SKY, 17, 32).setText(a.signed(totals.optLong("change")));
      a.hint(header,FxUi.tr("转账本金不计收支，手续费单列支出。","Transfer principal is excluded; fees count as expenses."));
    }
    a.space(header, 14);
    a.full(header, a.txt(Lang.t("按日汇总 · ") + Lang.days(days.length()), 15, SKY, true));
    a.space(header, 8);
    ListView list = new ListView(a);
    list.setDivider(null);
    list.addHeaderView(header, null, false);
    list.setAdapter(new BaseAdapter() {
      public int getCount() { return days.length(); }
      public JSONArray getItem(int i) { return days.optJSONArray(i); }
      public long getItemId(int i) { return i; }
      public boolean areAllItemsEnabled() { return false; }
      public boolean isEnabled(int i) { return false; }
      public View getView(int i, View recycled, ViewGroup parent) {
        JSONArray pair = getItem(i);
        JSONObject t = pair.optJSONObject(1);
        LinearLayout item = a.col();
        a.divider(item);
        a.space(item, 9);
        a.full(item, a.txt(pair.optString(0) + "  ·  " + Lang.entries(t.optInt("count")), 14, TEXT, true));
        a.space(item, 4);
        display(amounts(item, 15, 24), t);
        if (t.optInt("moves") > 0)
          line(item, Lang.t("转账 ") + Lang.entries(t.optInt("moves")), PURPLE, 15, 24)
              .setText(a.cash(t.optLong("transfer")));
        a.space(item, 9);
        return item;
      }
    });
    a.showPanel(Lang.t("已选 ") + Lang.entries(totals.optInt("count")), list, null, Lang.t("完成"), a::dismiss, false);
  }

  // Only one pair of values per date, never a page-local subtotal.
  void group(LinearLayout host, String date, String caption) {
    JSONObject groups = a.data.optJSONObject("groups");
    JSONObject t = groups == null ? null : groups.optJSONObject(date);
    LinearLayout heading = a.row();
    a.grow(heading, a.one(caption, 13, SUB, true), 23);
    if (t != null) a.add(heading, a.txt(Lang.entries(t.optInt("count")), 12, SUB, false), H, 23);
    a.full(host, heading);
    if (t == null || a.hidden) return;
    String out = (t.optInt("unpriced")>0?"≈ ":"")+Lang.t("支 ") + a.cash(t.optLong("expense"));
    String in = Lang.t("收 ") + a.cash(t.optLong("income"));
    boolean stack = out.length() + in.length() > 31 || a.getResources().getConfiguration().fontScale > 1.25f;
    LinearLayout line = stack ? a.col() : a.row();
    TextView expense = a.number(out, 13, TEXT);
    TextView income = a.number(in, 13, MINT);
    if (stack) {
      a.add(line, expense, W, 21);
      a.add(line, income, W, 21);
    } else {
      a.grow(line, expense, 22);
      a.space(line, 5);
      income.setGravity(END | CENTER_VERTICAL);
      a.grow(line, income, 22);
    }
    a.full(host, line);
  }

  void daily(LinearLayout host) {
    final YearMonth month = a.month;
    final LocalDate today = LocalDate.now();
    if (month.isAfter(YearMonth.from(today))) {
      LinearLayout future = a.card();
      a.pad(future, 16, 14);
      a.full(future, a.txt(Lang.t("日统计"), 17, TEXT, true));
      a.space(future, 8);
      a.full(future, a.txt(Lang.t("所选月份尚未开始"), 14, SUB, false));
      a.full(host, future);
      return;
    }
    final int days = month.equals(YearMonth.from(today)) ? today.getDayOfMonth() : month.lengthOfMonth();
    long[] vals = new long[days];
    for (int i = 0; i < days; i++) vals[i] = a.data.optJSONArray("curve").optLong(i);
    JSONArray daily = a.data.optJSONArray("daily");
    if (daily == null) return;
    LinearLayout card = a.card(), title = a.row();
    a.pad(card, 14, 12);
    boolean narrow = a.paneWidth() < 370 || a.getResources().getConfiguration().fontScale > 1.15f;
    TextView heading = a.txt(Lang.t("日统计"), 17, TEXT, true);
    if (!narrow) a.grow(title, heading, HIT);
    TextView date = a.number("", 14, SKY);
    date.setGravity(CENTER);
    TextView balance = line(card, Lang.t("日末余额"), TEXT, 20, 34);
    TextView[] figures = new TextView[3];
    TextView details = a.chip("", true, () -> {
      if (a.saving || a.page != 2 || !a.month.equals(month)) return;
      a.reset();
      a.onDay = focus.toString();
      a.page = 1;
      a.refresh(true);
    });
    ImageView[] arrows = new ImageView[2];
    java.util.function.IntConsumer select = i -> {
      focus = month.atDay(i + 1);
      date.setText((Lang.en ? Lang.shortMonth(month)+" "+(i+1) : (i+1)+" 日")+" · "+Lang.week(focus));
      balance.setText(Lang.cny() + a.cash(vals[i]));
      JSONObject t = daily.optJSONObject(i);
      display(figures, t);
      int moves = t.optInt("moves");
      details.setText(Lang.t("查看当日流水 · ") + Lang.entries(t.optInt("count")) + (moves == 0 ? "" : Lang.either("（含 "," (including ") + Lang.transfers(moves) + Lang.either("）",")")));
      for (int j = 0; j < 2; j++) {
        boolean enabled = j == 0 ? i > 0 : i + 1 < days;
        arrows[j].setEnabled(enabled);
        arrows[j].setAlpha(enabled ? 1f : .3f);
      }
    };
    Art.Trend trend = new Art.Trend(a, vals, select);
    java.util.function.IntConsumer jump = i -> {
      if (i < 0 || i >= days) return;
      trend.at = i;
      select.accept(i);
      trend.invalidate();
    };
    arrows[0] = a.control("left", Lang.t("前一天"), () -> jump.accept(trend.at - 1));
    arrows[1] = a.control("right", Lang.t("后一天"), () -> jump.accept(trend.at + 1));
    a.add(title, arrows[0], HIT, HIT);
    if (narrow) a.grow(title, date, HIT);
    else a.add(title, date, 98, HIT);
    a.add(title, arrows[1], HIT, HIT);
    card.addView(title, 0, new LinearLayout.LayoutParams(W, a.dp(HIT)));
    if (narrow) card.addView(heading, 0, new LinearLayout.LayoutParams(W, H));
    a.add(card, trend, W, a.dual() ? 138 : 105);
    a.space(card, 6);
    a.divider(card);
    a.space(card, 6);
    figures[0] = line(card, Lang.t("支出"), TEXT, 16, 28);
    figures[1] = line(card, Lang.t("收入"), MINT, 16, 28);
    figures[2] = line(card, Lang.t("净收支"), SKY, 16, 28);
    a.space(card, 9);
    details.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,TypedValue.COMPLEX_UNIT_SP);
    a.add(card, details, W, HIT);
    jump.accept(focus != null && month.equals(YearMonth.from(focus))
        ? Math.min(focus.getDayOfMonth(), days) - 1 : days - 1);
    a.full(host, card);
  }
}
