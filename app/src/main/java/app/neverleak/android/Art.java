package app.neverleak.android;

import static app.neverleak.android.Ui.*;

import android.animation.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;

final class Art {
  static LinearGradient linear(float x, float y, float x2, float y2, int... colors) {
    return new LinearGradient(x, y, x2, y2, colors, null, Shader.TileMode.CLAMP);
  }

  static RadialGradient halo(float x, float y, float r, int c) {
    return new RadialGradient(x, y, Math.max(r, 1), c, alpha(c, 0), Shader.TileMode.CLAMP);
  }

  // Curved translucent folds are vector artwork. All financial charts live in Trend/Ring.
  static final class Sea extends LinearLayout {
    final Ui u;
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path outline = new Path(), ribbon = new Path();
    final Path[] contours = new Path[36];
    Shader base, haze, fold, edge, shade, glint, veil;

    Sea(Ui a) {
      super(a);
      u = a;
      setWillNotDraw(false);
      setOrientation(VERTICAL);
      u.pad(this, u.slim() ? 14 : 20, 16);
    }

    protected void onSizeChanged(int iw, int ih, int oldW, int oldH) {
      float w = iw, h = ih;
      outline.reset();
      float inset = Math.max(.65f, u.den * .55f);
      outline.addRoundRect(
          inset, inset, w - inset, h - inset, u.dp(25), u.dp(25), Path.Direction.CW);
      base = linear(0, 0, w, h, 0xff232f4b, 0xff19243b, 0xff34438a);
      haze = halo(w * .96f, h * .12f, w * .64f, 0xff648bff);
      fold =
          linear(
              w * .49f,
              h * .68f,
              w * .99f,
              h * .24f,
              0x103456dd,
              0xc14556d2,
              0xe48dbaff,
              0xffe7f5ff,
              0xff96aaff,
              0xab6b5dea,
              0x4724316f);
      edge =
          linear(
              w * .54f,
              h * .62f,
              w * .94f,
              h * .04f,
              0x003f59ec,
              0xff5d95ff,
              0xffcedcff,
              0x56cfddff);
      veil = Theme53.light()
          ? linear(w*.34f,0,w*.94f,0,0x00f5faff,0x44f5faff,0x60f5faff)
          : linear(w*.34f,0,w*.94f,0,0x00111d38,0x66111d38,0x80111d38);
      shade = linear(0, h * .38f, 0, h, 0x00131726, 0xc4192336, 0xff1c2837);
      glint = halo(w * .88f, h * .36f, w * .23f, 0x6f9abaff);

      if (Theme53.light()) {
        base=linear(0,0,w,h,0xffe3f1ff,0xffd9e8fa,0xffc8ddf4);
        haze=halo(w*.96f,h*.12f,w*.64f,0x6e87c1f8);
        fold=linear(w*.49f,h*.68f,w*.99f,h*.24f,0x153456dd,0x5593b8dc,0xc5e4f2ff,0xfff4fbff,0x8095b7e0,0x27374772);
        edge=linear(w*.54f,h*.62f,w*.94f,h*.04f,0x003f59ec,0x6f7baadd,0xffeff9ff,0x254478af);
        shade=linear(0,h*.38f,0,h,0x00eaf3fd,0xbfdceaf9,0xffd4e5f7);
        glint=halo(w*.88f,h*.36f,w*.23f,0x77f4fbff);
      }
      ribbon.reset();
      ribbon.moveTo(.26f * w, .78f * h);
      ribbon.cubicTo(w * .76f, h * .64f, w * .61f, -h * .18f, w * 1.09f, -h * .1f);
      ribbon.cubicTo(w * .84f, h * .01f, w * 1.02f, h * .48f, w * .72f, h * .59f);
      ribbon.cubicTo(w * .61f, h * .64f, w * .47f, h * .81f, w * .26f, h * .78f);
      for (int i = 0; i < contours.length; i++) {
        float t = i / 35f;
        Path f = contours[i] = new Path();
        f.moveTo(w * (.31f + t * .14f), h * (.74f + t * .06f));
        f.cubicTo(
            w * (.75f + t * .19f),
            h * (.66f - t * .1f),
            w * (.59f + t * .31f),
            h * (-.16f + t * .72f),
            w * 1.1f,
            h * (-.095f + t * .28f));
      }
    }

    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight();
      // Anti-aliased fills keep the silhouette clean without an exterior stroke.
      p.setStyle(Paint.Style.FILL);
      p.setShader(base);
      c.drawPath(outline, p);
      p.setShader(haze);
      c.drawPath(outline, p);
      c.save();
      c.clipPath(outline);
      p.setShader(fold);
      c.drawPath(ribbon, p);
      p.setShader(glint);
      c.drawPaint(p);
      p.setStyle(Paint.Style.STROKE);
      p.setShader(edge);
      for (int i = 0; i < contours.length; i++) {
        p.setAlpha(i == 0 || i == 24 ? 185 : 30 + (i % 5) * 9);
        p.setStrokeWidth(u.den * (i == 0 || i == 24 ? 1f : .5f));
        c.drawPath(contours[i], p);
      }
      p.setStyle(Paint.Style.FILL);
      p.setAlpha(255);
      c.restore();
      p.setShader(veil);
      c.drawPath(outline, p);
      p.setShader(shade);
      c.drawPath(outline, p);
    }
  }

  abstract static class Reveal extends View {
    float fraction = 1;
    ValueAnimator animation;

    Reveal(Ui u) {
      super(u);
      if (u.entering) {
        fraction = 0;
        animation = ValueAnimator.ofFloat(0, 1);
        animation.setDuration(540);
        animation.setInterpolator(new PathInterpolator(.22f, .73f, .31f, 1f));
        animation.addUpdateListener(
            a -> {
              fraction = (float) a.getAnimatedValue();
              invalidate();
            });
      }
    }

    @Override
    protected void onAttachedToWindow() {
      super.onAttachedToWindow();
      if (animation != null) animation.start();
    }

    @Override
    protected void onDetachedFromWindow() {
      if (animation != null) animation.cancel();
      super.onDetachedFromWindow();
    }
  }

  static final class Meter extends Reveal {
    final float pct;
    final Paint p = new Paint(3);
    final int tint;

    Meter(Ui a, float ratio, int tint) {
      super(a);
      pct = Math.min(1, Math.max(0, ratio));
      this.tint = tint;
    }

    @Override
    protected void onDraw(Canvas c) {
      float h = getHeight(), w = getWidth();
      p.setColor(EDGE);
      p.setShader(null);
      c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
      if (pct > 0) {
        p.setShader(linear(0, 0, w, 0, alpha(tint, 155), tint));
        c.drawRoundRect(0, 0, Math.max(h, w * pct * fraction), h, h / 2, h / 2, p);
      }
    }
  }

  static final class Trend extends Reveal {
    final long[] points;
    final Ui u;
    final Paint p = new Paint(3);
    final Path curve = new Path();
    Shader core, area, spot;

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
      if (w <= 0 || h <= 0) return;
      core = Theme53.light()?linear(0,0,w,0,BLUE,SKY,BUTTON_PRIMARY):linear(0,0,w,0,0xff419aff,0xff66dfff,0xff51adff);
      area = linear(0, 0, 0, h, 0x5534baff, 0x18299bf4, 0x002185e4);
      spot = halo(0, 0, u.dp(9), 0x832daaff);
    }

    int at;
    final IntConsumer pick;

    Trend(Ui a, long[] v, IntConsumer f) {
      super(a);
      u = a;
      points = v;
      pick = f;
      at = v.length - 1;
      setContentDescription(Lang.t("每日余额，左右滑动查看"));
    }

    float x(int i) {
      return u.dp(10)
          + (getWidth() - u.dp(20))
              * (float) (points.length == 1 ? 1 : (i * 1.0 / (points.length - 1)));
    }

    @Override
    protected void onDraw(Canvas c) {
      float w = getWidth(), h = getHeight(), d = u.den;
      long min = points[0], max = min;
      for (long v : points) {
        min = Math.min(min, v);
        max = Math.max(max, v);
      }
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1);
      p.setShader(null);
      p.setColor(EDGE);
      for (int i = 1; i <= 3; i++) c.drawLine(0, h * i / 4, w, h * i / 4, p);
      if (fraction < 1) c.clipRect(0, 0, w * fraction, h);
      curve.reset();
      float px = 0, py = 0, cy = h / 2;
      for (int i = 0; i < points.length; i++) {
        float a = x(i),
            b =
                min == max
                    ? h / 2
                    : h - 10 * d - (h - 20 * d) * ((points[i] - min) / (float) (max - min));
        if (i == 0) {
          curve.moveTo(0, b);
          curve.lineTo(a, b);
        } else {
          float mid = (px + a) / 2;
          curve.cubicTo(mid, py, mid, b, a, b);
        }
        px = a;
        py = b;
        if (i == at) cy = b;
      }
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
      p.setColor(0x0b21aeff);
      p.setStrokeWidth(9f * d);
      c.drawPath(curve, p);
      p.setColor(0x1624acff);
      p.setStrokeWidth(6f * d);
      c.drawPath(curve, p);
      p.setColor(0x302baaff);
      p.setStrokeWidth(4f * d);
      c.drawPath(curve, p);
      p.setColor(Color.WHITE);
      p.setShader(core);
      p.setStrokeWidth(2.2f * d);
      c.drawPath(curve, p);
      curve.lineTo(px, h);
      curve.lineTo(0, h);
      curve.close();
      p.setStyle(Paint.Style.FILL);
      p.setShader(area);
      c.drawPath(curve, p);
      float cx = x(at);
      p.setShader(null);
      p.setColor(0x7776c9ff);
      p.setStrokeWidth(d);
      c.drawLine(cx, 0, cx, h, p);
      p.setColor(Color.WHITE);
      p.setShader(spot);
      c.save();
      c.translate(cx, cy);
      c.drawCircle(0, 0, 9 * d, p);
      c.restore();
      p.setShader(null);
      p.setColor(TEXT);
      c.drawCircle(cx, cy, 4 * d, p);
      p.setColor(BLUE);
      c.drawCircle(cx, cy, 2.4f * d, p);
    }

    private int touchId = -1, axis;
    private float startX, startY;

    private void pointAt(float x) {
      int index = Math.round((points.length - 1) * (x - u.dp(10)) /
          Math.max(1, getWidth() - u.dp(20)));
      index = Math.min(points.length - 1, Math.max(0, index));
      if (index != at) { at = index; pick.accept(at); invalidate(); }
    }
    private void releaseTouch() {
      touchId = -1;
      axis = 0;
      if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
      int action = e.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        touchId = e.getPointerId(0); startX = e.getX(); startY = e.getY(); axis=0;
        // Wait only through platform touch slop, otherwise a diagonal scrub can
        // be intercepted by the vertical parent before the direction is known.
        getParent().requestDisallowInterceptTouchEvent(true);
        return true;
      }
      if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_DOWN) {
        releaseTouch(); return true;
      }
      int index = e.findPointerIndex(touchId);
      if (index < 0) return true;
      float x=e.getX(index), y=e.getY(index);
      if (action == MotionEvent.ACTION_MOVE) {
        float dx=Math.abs(x-startX), dy=Math.abs(y-startY);
        if (axis==0 && Math.max(dx,dy)>ViewConfiguration.get(u).getScaledTouchSlop()) {
          axis = dx>dy ? 1 : 2;
          if (axis==2) getParent().requestDisallowInterceptTouchEvent(false);
        }
        if (axis==1) pointAt(x);
      } else if (action==MotionEvent.ACTION_UP) {
        if (axis!=2) pointAt(x);
        releaseTouch();
      }
      return true;
    }
  }

  static final class Ring extends Reveal {
    final long[] values;
    final long sum;
    final Paint p = new Paint(3);
    final Ui u;

    final int[] colors;

    Ring(Ui a, long[] v, long total, int[] colors) {
      super(a);
      values = v;
      this.colors = colors;
      sum = total;
      u = a;
    }

    @Override
    protected void onDraw(Canvas c) {
      float r = Math.min(getWidth(), getHeight()) / 2f - u.dp(10),
          x = getWidth() / 2f,
          y = getHeight() / 2f;
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(u.dp(16));
      float deg = -90;
      for (int i = 0; i < values.length; i++) {
        float sweep = fraction * 360f * values[i] / sum;
        p.setColor(Theme53.categoryInk(colors[i]));
        float gap = values.length > 1 ? Math.min(3, sweep * .2f) : 0;
        c.drawArc(x - r, y - r, x + r, y + r, deg + gap / 2, sweep - gap, false, p);
        deg += sweep;
      }
    }
  }

  static final class Dock extends FrameLayout {
    static final int RAIL_SIDE = 3; // horizontal inset for the capsule and its shadow
    final Ui u;
    final RectF rail = new RectF(), lens = new RectF();
    final String[] names = {"总览", "流水", "统计", "账户"};
    final Drawable[] icons = new Drawable[4], active = new Drawable[4];
    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    int selected, hover, pointer = -1;
    float at, destination, velocity, lift, pressure, stretch, dx, finger, first;
    boolean dragging;
    long previous;

    Shader surface, edge, highlight;

    Dock(Ui a, IntConsumer callback) {
      super(a);
      u = a;
      setOutlineProvider(
          new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline out) {
              int m = u.dp(RAIL_SIDE);
              if (v.getWidth() > 2 * m && v.getHeight() > 2 * m)
                out.setRoundRect(
                    m, 0, v.getWidth() - m, v.getHeight(), v.getHeight() * .5f);
            }
          });
      setElevation(a.dp(5));
      setWillNotDraw(false);
      label.setTextAlign(Paint.Align.CENTER);
      label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      for (int i = 0; i < 4; i++) {
        int k = i;
        View target = new View(a);
        target.setContentDescription(Lang.t(names[i]));
        target.setFocusable(true);
        target.setSelected(i == 0);
        target.setOnClickListener(v -> callback.accept(k));
        addView(target);
        active[i] =
            a.getDrawable(
                    new int[] {
                          R.drawable.nav_home,
                          R.drawable.nav_list,
                          R.drawable.nav_chart,
                          R.drawable.nav_wallet
                        }
                        [i])
                .mutate();
        icons[i] =
            a.getDrawable(Icons.get(new String[] {"home", "list", "chart", "wallet"}[i])).mutate();
      }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
      super.onSizeChanged(w, h, ow, oh);
      if (w <= 0 || h <= 0) return;
      rebuild53(h);
    }

    void recolor53() { if(getHeight()>0) rebuild53(getHeight());refresh(); }
    private void rebuild53(int h) {
      surface = Theme53.light()?linear(0,0,0,h,0xfff5faff,0xffe5eff7,0xffdce8f2):linear(0,0,0,h,0xff293d50,0xff233547,0xff203142);
      edge = linear(0, 0, 0, h, 0x357bb4df, 0x0b7398bc, 0x193a5065);
      highlight = linear(0, 0, 0, h, 0x31a2dbff, 0x0f5bbaff, 0x00000000);
    }

    void refresh() {
      for(int i=0;i<4;i++)getChildAt(i).setContentDescription(Lang.t(names[i]));
      invalidate();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
      float d = u.den, w = getWidth(), h = getHeight();
      float side = u.dp(RAIL_SIDE);
      rail.set(side, 0, w - side, h);
      for (int i = 0; i < 4; i++) {
        getChildAt(i)
            .layout(
                Math.round(rail.left + rail.width() * i / 4),
                0,
                Math.round(rail.left + rail.width() * (i + 1) / 4),
                (int) h);
      }
    }

    static float mix(float a, float b, float t) {
      return a + (b - a) * t;
    }

    void tick() {
      long now = android.os.SystemClock.uptimeMillis();
      float dt = Math.min(.032f, Math.max(.005f, previous == 0 ? .016f : (now - previous) * .001f));
      previous = now;
      if (!u.motion()) {
        at = destination;
        velocity = stretch = lift = 0;
        return;
      }
      float k = dragging ? 40 : 22;
      for (int j = 0; j < 4; j++) {
        velocity +=
            ((destination - at) * k * k - velocity * k * (dragging ? 1.78f : 1.48f)) * dt / 4;
        at += velocity * dt / 4;
      }
      float t = 1 - (float) Math.exp(-dt * 21);
      lift = mix(lift, pressure, t);
      stretch = mix(stretch, Math.min(.95f, Math.abs(velocity) * .065f), t);
      if (Math.abs(at - destination) > .0008f
          || Math.abs(velocity) > .015f
          || Math.abs(pressure - lift) > .003f
          || stretch > .003f) postInvalidateOnAnimation();
      else {
        at = destination;
        lift = pressure;
        velocity = stretch = 0;
        previous = 0;
      }
    }

    @Override
    protected void onDraw(Canvas c) {
      if (rail.width() <= 0) return;
      tick();
      float d = u.den, w = rail.width() / 4f, cy = rail.centerY(), h = rail.height();
      p.setColor(Color.WHITE);
      p.setShader(surface);
      c.drawRoundRect(rail, h / 2, h / 2, p);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(Math.max(1, d * .7f));
      p.setShader(edge);
      c.drawRoundRect(rail, h / 2, h / 2, p);
      p.setStyle(Paint.Style.FILL);
      p.setShader(null);
      float hw = w * .5f - 2 * d + d * (lift * 1.5f + stretch * 5.5f);
      float hh = h * .5f - d * (4 - 1.7f * lift + stretch);
      float cx =
          Math.max(
              rail.left + hw + 3 * d,
              Math.min(rail.right - 3 * d - hw, rail.left + w * (at + .5f)));
      lens.set(cx - hw, cy - hh, cx + hw, cy + hh);
      p.setColor(Theme53.light()?SELECTED:Color.rgb(31,(int)(62+lift*13),(int)(85+lift*28)));
      c.drawRoundRect(lens, hh, hh, p);
      p.setShader(highlight);
      c.drawRoundRect(lens, hh, hh, p);
      p.setShader(null);
      boolean small = u.low() || rail.width() < d * 218;
      for (int i = 0; i < 4; i++) {
        float delta = at - i, hot = Math.max(0, 1 - Math.abs(delta));
        float x = rail.left + (i + .5f) * w + delta * hot * 8 * d;
        String title = Lang.t(names[i]);
        float baseline = 0;
        if (!small) {
          label.setTextSize(android.util.TypedValue.applyDimension(
              android.util.TypedValue.COMPLEX_UNIT_SP, 10.8f + hot * .4f,
              getResources().getDisplayMetrics()));
          float available = Math.max(d, w - 2 * S4 * d), natural = label.measureText(title);
          if (natural > available) label.setTextSize(label.getTextSize() * available / natural);
          baseline = Math.min(cy + 16 * d, rail.bottom - S4 * d - label.descent());
        }
        float y = cy - d * ((small ? 0 : 7.3f) + hot * lift * 1.7f);
        float half = d * (small ? 11 : 11.1f) * (1 + hot * (.06f + .10f * lift));
        if (!small) {
          // At larger font scales allow the icon to yield vertical space to its label.
          float labelTop = baseline + label.ascent();
          y = Math.min(y, labelTop - d - half);
          y = Math.max(rail.top + half + d, y);
        }
        int tint =
            Theme53.light()?Theme53Palette.blend(TEXT,SKY,hot):Color.rgb((int)(245-196*hot),(int)(249-78*hot),(int)(255-2*hot));
        icons[i].setTint(tint);
        icons[i].setAlpha(Math.round(255 * (1 - hot)));
        icons[i].setBounds(
            Math.round(x - half), Math.round(y - half), Math.round(x + half), Math.round(y + half));
        if (hot < 1) icons[i].draw(c);
        if (hot > 0) {
          if(Theme53.light())active[i].setTint(SKY);else active[i].setTintList(null);
          active[i].setBounds(icons[i].getBounds());
          active[i].setAlpha(Math.round(255 * hot));
          active[i].draw(c);
        }
        if (!small) {
          label.setColor(tint);
          c.drawText(title, x, baseline, label);
        }
      }
    }

    void select(int index) {
      selected = hover = index;
      destination = index;
      pressure = 0;
      for (int i = 0; i < 4; i++) getChildAt(i).setSelected(i == index);
      invalidate();
    }

    void move(float x) {
      float raw = (x - dx - rail.left) * 4 / rail.width() - .5f;
      destination = Math.max(-.07f, Math.min(3.07f, raw));
      int next = Math.round(destination);
      if (hover != next) {
        hover = next;
        u.tap();
      }
      invalidate();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
      return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      int a = e.getActionMasked();
      if (a == MotionEvent.ACTION_DOWN) {
        // Let a scroll start through the transparent corners of the capsule.
        float radius = rail.height() / 2;
        float nearest = Math.max(rail.left + radius, Math.min(rail.right - radius, e.getX()));
        float offX = e.getX() - nearest, offY = e.getY() - rail.centerY();
        if (offX * offX + offY * offY > radius * radius) return false;
        finger = first = e.getX();
        pointer = e.getPointerId(0);
        dragging = true;
        dx = first - rail.left - (selected + .5f) * rail.width() * .25f;
        if (Math.abs(dx) > rail.width() / 8) dx = 0;
        pressure = 1;
        move(first);
        invalidate();
        return true;
      }
      int index = e.findPointerIndex(pointer);
      if (index < 0) return true;
      finger = e.getX(index);
      if (a == MotionEvent.ACTION_MOVE && dragging) {
        if (Math.abs(finger - first) > u.dp(10)) dx *= .6f;
        move(finger);
      }
      if (a == MotionEvent.ACTION_CANCEL
          || a == MotionEvent.ACTION_UP
          || a == MotionEvent.ACTION_POINTER_UP && e.getActionIndex() == index) {
        boolean ok =
            a == MotionEvent.ACTION_UP
                && e.getY(index) > -u.dp(36)
                && e.getY(index) < getHeight() + u.dp(36);
        pointer = -1;
        if (ok) move(finger);
        dragging = false;
        int to = ok ? hover : selected;
        select(to);
        if (ok) getChildAt(to).performClick();
      }
      return true;
    }
  }
}
