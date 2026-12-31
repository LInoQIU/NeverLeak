package app.neverleak.android;

import android.content.Context;
import android.view.View;
import android.widget.ScrollView;

/** The viewport reserves space for the changing dock/selection bar. Use the same
 * padded range as the native ScrollView drag and fling code for interception too. */
final class LedgerScrollView extends ScrollView {
  LedgerScrollView(Context context) { super(context); }

  @Override public boolean canScrollVertically(int direction) {
    if (getChildCount() == 0 || direction == 0) return super.canScrollVertically(direction);
    View child = getChildAt(0);
    int viewport = Math.max(0, getHeight() - getPaddingTop() - getPaddingBottom());
    int end = Math.max(0, child.getHeight() - viewport);
    return direction < 0 ? getScrollY() > 0 : getScrollY() < end;
  }
}
