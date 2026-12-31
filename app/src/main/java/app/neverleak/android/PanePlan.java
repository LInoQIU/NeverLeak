package app.neverleak.android;

// All coordinates are in pixels relative to the inset-safe app window, never the display.
final class PanePlan {
  final int start, master, detailStart, detail, inset;
  final boolean separated;

  PanePlan(int width, float density, int hingeStart, int hingeEnd) {
    int min = Math.round(274 * density);
    separated = hingeStart > 0 && hingeEnd >= hingeStart && hingeEnd < width;
    if (separated) {
      int endSpan = width - hingeEnd;
      if (Math.min(hingeStart, endSpan) >= min) {
        master = Math.min(hingeStart, Math.round(560 * density));
        start = hingeStart - master;
        detailStart = hingeEnd;
        detail = Math.min(endSpan, Math.round(720 * density));
      } else {
        // In a multi-window sliver, use only the unobscured larger half.
        int span = Math.max(hingeStart, endSpan);
        master = Math.min(span, Math.round(600 * density));
        start = (hingeStart >= endSpan ? 0 : hingeEnd) + (span - master) / 2;
        detail = detailStart = 0;
      }
    } else if (width >= Math.round(600 * density)) {
      int usable = Math.min(width, Math.round(1280 * density));
      start = (width - usable) / 2;
      master = Math.max(Math.round(296 * density), Math.round(usable * .445f));
      detailStart = start + master;
      detail = usable - master;
    } else {
      start = 0;
      master = width;
      detailStart = detail = 0;
    }
    float narrow = (detail == 0 ? master : Math.min(master, detail)) / density;
    inset = Math.round((narrow < 325 ? 10 : narrow < 420 ? 13 : 20) * density);
  }

  // A rail keeps the same panel margins unless doing so would squeeze a touch target.
  int dockWidth(int cap, int minimum) {
    return Math.max(1, Math.min(master, Math.min(cap, Math.max(minimum, master - 2 * inset))));
  }
  // Edge-to-edge takes the greater of our tiny visual margin and the OS exclusion.
  // With legacy decor fitting, the OS already removed the navigation bar (safe = 0).
  static int dockBottom(int safe, int edgeFloor) { return Math.max(safe, edgeFloor); }

  boolean dual() { return detail > 0; }
  int sheetWidth(int width, float density) {
    int span = separated ? (detail > master ? detail : master) : width;
    return Math.max(1, Math.min(Math.round(506 * density),
        span - Math.round((span >= 600 * density ? 52 : 10) * density)));
  }

  int sheetOffset(int width) {
    if (!separated) return 0;
    return detail > master ? detailStart + (detail - width) / 2 : start + (master - width) / 2;
  }
}
