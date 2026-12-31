package app.neverleak.android;

import android.graphics.Rect;
import android.view.*;
import java.util.*;
import org.json.*;

// Local display preference. Neither balances nor the ordering of ledger events change.
final class AccountOrder implements View.OnDragListener {
  static final int PAGE = 32;
  private static final String KEY = "accountOrder";
  final MainActivity a;
  final List<View> rows = new ArrayList<>();
  private int origin, oldY, target, source;
  private float y;
  private boolean inside, dropped, scheduled;
  private final Runnable tick = this::follow;

  AccountOrder(MainActivity activity) { a = activity; }

  static JSONArray apply(Session c, JSONArray accounts) {
    String order = Vault.prefs(c).getString(KEY, "");
    LinkedHashMap<String, JSONObject> remaining = new LinkedHashMap<>();
    for (int i = 0; i < accounts.length(); ++i) {
      JSONObject item = accounts.optJSONObject(i);
      remaining.put(item.optString("id"), item);
    }
    List<JSONObject> result = new ArrayList<>();
    for (String id : order.split(",")) {
      JSONObject item = remaining.remove(id);
      if (item != null) result.add(item);
    }
    result.addAll(remaining.values());
    // Stable partition keeps the manual order within each group.
    result.sort(Comparator.comparingInt(item -> {
      String id = item.optString("id");
      return c.profile.archived(id) ? 2 : c.profile.pinned(id) ? 0 : 1;
    }));
    return new JSONArray(result);
  }

  void bind(View row, String id) {
    int index = a.accountOffset + rows.size();
    rows.add(row);
    if (a.activeCount < 2) return;
    row.setOnLongClickListener(v -> {
      if (a.saving || a.locked || a.page != 3 || !a.accounts.optJSONObject(index).optString("id").equals(id))
        return false;
      source = index;
      origin = a.accountOffset;
      oldY = a.scroll.getScrollY();
      target = -1;
      dropped = false;
      return v.startDragAndDrop(null, new View.DragShadowBuilder(v), this, 0);
    });
  }

  private Rect bounds(View row) {
    Rect r = new Rect();
    row.getDrawingRect(r);
    a.scroll.offsetDescendantRectToMyCoords(row, r);
    r.offset(0, -a.scroll.getScrollY());
    return r;
  }

  private void mark(int index) {
    if (target == index) return;
    target = index;
    for (int i = 0; i < rows.size(); ++i) {
      int k = a.accountOffset + i;
      View v = rows.get(i);
      v.setAlpha(index >= 0 && k == source ? .35f : 1f);
      int shift = index < 0 ? 0 : source < k && k <= index ? -5 : index <= k && k < source ? 5 : 0;
      v.setTranslationY(a.dp(shift));
      v.setTranslationX(k == index ? a.dp(5) : 0);
    }
  }

  private int locate() {
    for (int i = 0; i < rows.size(); i++) {
      Rect r = bounds(rows.get(i));
      if (y >= r.top - a.dp(2) && y < r.bottom + a.dp(2)) {
        int dest = a.accountOffset + i;
        return a.profile.pinned(a.accounts.optJSONObject(source).optString("id")) ==
            a.profile.pinned(a.accounts.optJSONObject(dest).optString("id")) ? dest : -1;
      }
    }
    return -1;
  }

  // Keep the ScrollView itself attached as the drop target when changing pages.
  private void follow() {
    scheduled = false;
    if (!inside || a.page != 3 || a.locked || !a.foreground || rows.isEmpty()) return;
    mark(locate());
    int bottom = a.scroll.getHeight() - a.scroll.getPaddingBottom();
    int dir = y < a.dp(42) ? -1 : y > bottom - a.dp(36) ? 1 : 0;
    if (dir == 0) return;
    boolean end = dir > 0 ? bounds(rows.get(rows.size() - 1)).bottom <= bottom
        : bounds(rows.get(0)).top >= 0;
    int next = a.accountOffset + dir * PAGE;
    if (end && next >= 0 && next < a.activeCount) {
      mark(-1);
      a.accountOffset = next;
      a.render(false);
      if (dir < 0) a.scroll.post(() -> {
        if (inside && !rows.isEmpty())
          a.scroll.scrollBy(0, bounds(rows.get(rows.size() - 1)).bottom - bottom);
      });
      scheduled = true;
      a.scroll.postDelayed(tick, 650);
    } else if (!end) {
      a.scroll.scrollBy(0, dir * a.dp(9));
      scheduled = true;
      a.scroll.postDelayed(tick, 16);
    }
  }

  @Override public boolean onDrag(View view, DragEvent e) {
    if (e.getLocalState() != this) return false;
    switch (e.getAction()) {
      case DragEvent.ACTION_DRAG_LOCATION:
        inside = true;
        y = e.getY();
        mark(locate());
        if (!scheduled) scheduled = view.post(tick);
        break;
      case DragEvent.ACTION_DROP:
        y = e.getY();
        int dest = locate();
        if (dest < 0 || a.locked || !a.foreground || a.page != 3 || a.saving) return false;
        dropped = true;
        if (dest != source) {
          a.tap();
          ArrayList<String> ids = new ArrayList<>();
          for (int i = 0; i < a.accounts.length(); ++i)
            ids.add(a.accounts.optJSONObject(i).optString("id"));
          ids.add(dest, ids.remove(source));
          Vault.prefs(a).edit().putString(KEY, String.join(",", ids)).apply();
          a.accounts = apply(a, a.accounts);
          a.redrawAtCurrentPosition();
        }
        break;
      case DragEvent.ACTION_DRAG_EXITED:
      case DragEvent.ACTION_DRAG_ENDED:
        inside = scheduled = false;
        view.removeCallbacks(tick);
        mark(-1);
        if (e.getAction() == DragEvent.ACTION_DRAG_ENDED && !dropped && a.page == 3) {
          a.accountOffset = origin;
          a.render(false);
          a.restorePosition(oldY, 0, "", 0);
        }
        break;
    }
    return true;
  }
}
