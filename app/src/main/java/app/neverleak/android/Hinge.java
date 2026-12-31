package app.neverleak.android;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Build;
import java.util.List;
import java.util.function.Consumer;

/**
 * Optional platform extension. A continuous flat fold uses the normal wide layout. On devices
 * reporting a separating book hinge, keep controls off the gap.
 */
final class Hinge {
  private final MainActivity a;
  private final Consumer<Object> listener;
  private Object component;
  private Class<?> api;
  private Rect vertical;

  void place() {
    if (vertical == null) return;
    int[] origin = new int[2];
    a.app.getLocationInWindow(origin);
    a.setHinge(vertical.left - origin[0], vertical.right - origin[0]);
  }

  Hinge(MainActivity host) {
    a = host;
    listener = info -> a.runOnUiThread(() -> update(info));
  }

  private Class<?> ext(String name) throws ReflectiveOperationException {
    return Class.forName("androidx.window.extensions." + name);
  }

  void start() {
    if (Build.VERSION.SDK_INT < 30 || component != null) return;
    try {
      Object provider =
          ext("WindowExtensionsProvider").getMethod("getWindowExtensions").invoke(null);
      api = ext("layout.WindowLayoutComponent");
      component = ext("WindowExtensions").getMethod("getWindowLayoutComponent").invoke(provider);
      if (component != null)
        api.getMethod("addWindowLayoutInfoListener", Activity.class, Consumer.class)
            .invoke(component, a, listener);
    } catch (ReflectiveOperationException | LinkageError | RuntimeException unused) {
      component = null;
    }
  }

  void stop() {
    if (component == null) return;
    try {
      api.getMethod("removeWindowLayoutInfoListener", Consumer.class).invoke(component, listener);
    } catch (ReflectiveOperationException | LinkageError | RuntimeException unused) {
    }
    component = null;
  }

  private void update(Object info) {
    if (component == null || !a.alive()) return;
    try {
      List<?> features =
          (List<?>) ext("layout.WindowLayoutInfo").getMethod("getDisplayFeatures").invoke(info);
      Class<?> f = ext("layout.FoldingFeature");
      for (Object feature : features) {
        if (!f.isInstance(feature)) continue;
        Rect r = (Rect) f.getMethod("getBounds").invoke(feature);
        boolean half = ((Integer) f.getMethod("getState").invoke(feature)) == 2;
        if (r.height() > r.width() && (r.width() > 0 || half)) {
          vertical = new Rect(r);
          place();
          return;
        }
      }
    } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
    }
    vertical = null;
    a.setHinge(0, 0);
  }
}
