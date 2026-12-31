package app.neverleak.android;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

// Display policy only: no ledger writes, preference reads, or translated keys.
final class EntryUi54 {
  private EntryUi54() {}

  static boolean showMatchOptions(String query, boolean literal, boolean resultSetsDiffer) {
    // Exact mode reports zero related matches by design; the return path stays visible.
    return !query.isEmpty() && (literal || resultSetsDiffer);
  }

  static LinkedHashSet<String> inlineChoices(String root, Collection<String> selected,
      List<String> visible, boolean defaultOrder) {
    LinkedHashSet<String> choices = new LinkedHashSet<>(selected);
    String prefix = root + "·";
    if (root.equals("餐饮") && defaultOrder) {
      for (String leaf : Arrays.asList("早餐", "午餐", "晚餐", "咖啡")) {
        if (choices.size() >= 6) break;
        if (visible.contains(prefix + leaf)) choices.add(leaf);
      }
    }
    for (String full : visible) {
      if (choices.size() >= 6) break;
      if (full.startsWith(prefix) && full.length() > prefix.length())
        choices.add(full.substring(prefix.length()));
    }
    return choices;
  }
}
