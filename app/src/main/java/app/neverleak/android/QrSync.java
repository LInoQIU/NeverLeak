package app.neverleak.android;

import static app.neverleak.android.Ui.*;

import android.app.Dialog;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.zxing.common.BitMatrix;

// Offline optical transport. The scanner and display never see a plaintext ledger.
@SuppressWarnings("deprecation")
final class QrSync {
  static final int PERMISSION = 676;
  final MainActivity a;
  private Session active;

  QrSync(MainActivity host) {
    a = host;
  }

  void request() {
    if (a.checkSelfPermission(android.Manifest.permission.CAMERA)
        == PackageManager.PERMISSION_GRANTED) startScan();
    else a.requestPermissions(new String[] {android.Manifest.permission.CAMERA}, PERMISSION);
  }

  void send(byte[] sealed) {
    if (!Vault.portable(sealed)) {
      a.note(Lang.t("同步码生成失败"));
      return;
    }
    stop();
    Sender s = new Sender(QrFrames.encode(sealed));
    active = s;
    s.show();
  }

  void startScan() {
    stop();
    Scanner s = new Scanner();
    active = s;
    s.show();
  }

  void stop() {
    if (active != null) {
      Session s = active;
      active = null;
      s.close();
      if (s.dialog != null) s.dialog.dismiss();
    }
  }

  void resize() {
    if (active == null || active.box.getChildCount() == 0) return;
    View preview = active.box.getChildAt(0);
    int size = a.dp(active.size());
    preview.setLayoutParams(new LinearLayout.LayoutParams(size, size));
  }

  void pause() {
    if (active != null) active.pause();
  }

  void resume() {
    if (active != null) active.resume();
  }

  abstract class Session {
    Dialog dialog;
    final Handler ui = new Handler(Looper.getMainLooper());
    final LinearLayout box = a.col();
    final TextView status = a.txt("", 14, SKY, true);
    boolean visible;

    Session() {
      box.setGravity(Gravity.CENTER_HORIZONTAL);
      status.setGravity(Gravity.CENTER);
    }

    int size() {
      int width = a.layout == null ? a.widthDp() - 10
          : Math.round(a.layout.sheetWidth(a.dp(a.widthDp()), a.den) / a.den);
      return Math.max(1, Math.min(width - 34, Math.min(365, Math.max(192, a.safeHeight - 255))));
    }

    void open(String name) {
      dialog = a.panel(name, box, null, null);
      dialog
          .getWindow()
          .addFlags(
              WindowManager.LayoutParams.FLAG_SECURE
                  | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
      dialog.setOnDismissListener(
          d -> {
            if (a.sheet == dialog) a.sheet = null;
            a.interactionFinished();
            if (active == this) {
              active = null;
              close();
            }
          });
      resume();
    }

    boolean live() {
      return visible
          && active == this
          && a.alive()
          && !a.locked
          && dialog != null
          && dialog.isShowing();
    }

    void pause() {
      visible = false;
      ui.removeCallbacksAndMessages(null);
    }

    void resume() {
      visible = true;
    }

    void close() {
      pause();
    }
  }

  final class Sender extends Session {
    final String[] codes;
    final CodeView image = new CodeView();
    TextView play;
    boolean playing;
    int index, epoch;

    Sender(String[] codes) {
      this.codes = codes;
      playing = codes.length > 1 && a.motion();
    }

    void show() {
      a.add(box, image, size(), size());
      a.add(box, status, W, 38);
      if (codes.length > 1) {
        LinearLayout r = a.row();
        a.grow(r, a.button(Lang.t("上一张"), false, () -> manual(-1)), 44);
        a.space(r, 6);
        play =
            a.button(
                playing ? Lang.t("暂停") : Lang.t("播放"),
                false,
                () -> {
                  playing = !playing;
                  render(index);
                });
        a.grow(r, play, 44);
        a.space(r, 6);
        a.grow(r, a.button(Lang.t("下一张"), false, () -> manual(1)), 44);
        a.full(box, r);
      }
      a.hint(
          box,
          codes.length == 1
              ? Lang.t("另一台手机打开「跨设备同步 → 扫描同步码」。扫码后输入刚设置的密码。")
              : Lang.t("用另一台手机持续扫描，直到全部收齐。漏扫的码会再次显示，也可手动翻页。"));
      a.space(box, 8);
      open(Lang.t("加密同步码"));
    }

    void manual(int by) {
      playing = false;
      render((index + by + codes.length) % codes.length);
    }

    void render(int next) {
      if (!live()) return;
      ui.removeCallbacksAndMessages(null);
      if (play != null) play.setText(playing ? Lang.t("暂停") : Lang.t("播放"));
      int task = ++epoch;
      Core.WORK.execute(
          () -> {
            try {
              BitMatrix m = QrFrames.matrix(codes[next]);
              Bitmap pixels =
                  Bitmap.createBitmap(m.getWidth(), m.getHeight(), Bitmap.Config.ARGB_8888);
              int[] colors = new int[m.getWidth() * m.getHeight()];
              for (int y = 0, k = 0; y < m.getHeight(); y++)
                for (int x = 0; x < m.getWidth(); x++)
                  colors[k++] = m.get(x, y) ? Color.BLACK : Color.WHITE;
              pixels.setPixels(colors, 0, m.getWidth(), 0, 0, m.getWidth(), m.getHeight());
              ui.post(
                  () -> {
                    if (!live() || task != epoch) return;
                    index = next;
                    image.pixels = pixels;
                    image.invalidate();
                    status.setText(Lang.t("已加密   ·   ") + (index + 1) + " / " + codes.length);
                    if (playing) ui.postDelayed(() -> render((index + 1) % codes.length), 950);
                  });
            } catch (Exception e) {
              ui.post(
                  () -> {
                    if (live()) status.setText(Lang.t("生成失败，请改用同步文件"));
                  });
            }
          });
    }

    @Override
    void pause() {
      super.pause();
      epoch++;
      image.pixels = null;
      image.invalidate();
    }

    @Override
    void resume() {
      super.resume();
      render(index);
    }
  }

  final class CodeView extends View {
    Bitmap pixels;
    final Paint paint = new Paint(0);
    final Rect dst = new Rect();

    CodeView() {
      super(a);
      setContentDescription(Lang.t("加密账本二维码"));
    }

    @Override
    protected void onDraw(Canvas c) {
      if (pixels == null) return;
      int w = Math.min(getWidth(), getHeight());
      int side = Math.max(1, w / pixels.getWidth()) * pixels.getWidth();
      int x = (getWidth() - side) / 2, y = (getHeight() - side) / 2;
      dst.set(x, y, x + side, y + side);
      paint.setColor(Color.WHITE);
      c.drawRoundRect(
          (getWidth() - w) / 2f,
          (getHeight() - w) / 2f,
          (getWidth() + w) / 2f,
          (getHeight() + w) / 2f,
          a.dp(12),
          a.dp(12),
          paint);
      c.drawBitmap(pixels, null, dst, paint);
    }
  }

  final class Scanner extends Session implements TextureView.SurfaceTextureListener {
    final TextureView view = new TextureView(a);
    final HandlerThread thread = new HandlerThread("NeverLeak-Scan");
    Handler worker;
    Camera camera;
    volatile int generation;
    QrFrames.Collector collector = new QrFrames.Collector();

    void show() {
      thread.start();
      worker = new Handler(thread.getLooper());
      view.setSurfaceTextureListener(this);
      FrameLayout square = new FrameLayout(a);
      square.setBackgroundColor(Color.BLACK);
      square.addView(view, new FrameLayout.LayoutParams(W, W));
      a.add(box, square, size(), size());
      status.setText(Lang.t("将二维码完整放入画面"));
      a.add(box, status, W, 48);
      a.hint(box, Lang.t("扫码只在本机进行，不会保存相机画面。多张二维码可以按任意顺序扫描，扫过的会自动跳过。"));
      a.space(box, 10);
      a.full(
          box,
          a.button(
              Lang.t("重新开始"),
              false,
              () -> {
                collector = new QrFrames.Collector();
                status.setText(Lang.t("将二维码完整放入画面"));
                restart();
              }));
      open(Lang.t("扫描同步码"));
    }

    void accept(String data) {
      if (!live()) return;
      try {
        int previous = collector.seen;
        byte[] bytes = collector.accept(data);
        if (bytes != null) {
          if (!Vault.portable(bytes)) throw new IllegalArgumentException(Lang.t("不支持的同步码格式"));
          a.tap();
          stop();
          a.tools.password(Tools.QR_RECEIVE, null, bytes);
        } else if (collector.seen != previous)
          status.setText(Lang.t("已收到 ") + collector.seen + " / " + collector.count() + Lang.t(" 张 · 请继续扫描"));
      } catch (IllegalArgumentException e) {
        status.setText(e.getMessage());
      }
    }

    @Override
    void pause() {
      super.pause();
      generation++;
      worker.post(this::release);
    }

    @Override
    void resume() {
      super.resume();
      restart();
    }

    @Override
    void close() {
      super.close();
      thread.quitSafely();
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture t, int w, int h) {
      restart();
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture t, int w, int h) {
      restart();
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture t) {}

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t) {
      generation++;
      return !worker.post(
          () -> {
            release();
            t.release();
          });
    }

    void release() {
      Camera old = camera;
      camera = null;
      if (old != null) {
        try {
          old.setPreviewCallback(null);
          old.stopPreview();
        } catch (RuntimeException ignored) {
        } finally {
          old.release();
        }
      }
    }

    void error(int token) {
      if (token != generation) return;
      release();
      ui.post(
          () -> {
            if (live() && generation == token) status.setText(Lang.t("相机不可用，请检查权限或改用同步文件"));
          });
    }

    void restart() {
      if (!live() || !view.isAvailable()) return;
      int token = ++generation;
      SurfaceTexture surface = view.getSurfaceTexture();
      int rotation = a.getWindowManager().getDefaultDisplay().getRotation() * 90;
      worker.post(
          () -> {
            if (generation != token) return;
            release();
            try {
              int id = 0;
              Camera.CameraInfo info = new Camera.CameraInfo();
              for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                  id = i;
                  break;
                }
              }
              Camera.getCameraInfo(id, info);
              camera = Camera.open(id);
              if (token != generation) {
                release();
                return;
              }
              int angle =
                  info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT
                      ? (360 - (info.orientation + rotation) % 360) % 360
                      : (info.orientation - rotation + 360) % 360;
              camera.setDisplayOrientation(angle);
              Camera.Parameters p = camera.getParameters();
              Camera.Size best = null;
              for (Camera.Size s : p.getSupportedPreviewSizes()) {
                if (best == null || score(s) < score(best)) best = s;
              }
              if (best == null) {
                error(token);
                return;
              }
              final int w = best.width, h = best.height;
              p.setPreviewSize(w, h);
              p.setPreviewFormat(ImageFormat.NV21);
              if (p.getSupportedFocusModes() != null
                  && p.getSupportedFocusModes()
                      .contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
              camera.setParameters(p);
              camera.setPreviewTexture(surface);
              ui.post(
                  () -> {
                    if (!live() || generation != token) return;
                    float aspect =
                        (angle % 180 == 0 ? w / (float) h : h / (float) w)
                            * view.getHeight()
                            / Math.max(1f, view.getWidth());
                    Matrix m = new Matrix();
                    m.setScale(
                        Math.max(aspect, 1),
                        Math.max(1 / aspect, 1),
                        view.getWidth() / 2f,
                        view.getHeight() / 2f);
                    view.setTransform(m);
                  });
              camera.setErrorCallback((code, src) -> error(token));
              camera.startPreview();
              sample(token, w, h);
            } catch (Exception e) {
              error(token);
            }
          });
    }

    int score(Camera.Size s) {
      return Math.abs(s.width - 1280) + 2 * Math.abs(s.height - 960);
    }

    void sample(int token, int w, int h) {
      if (generation != token || camera == null) return;
      try {
        camera.setOneShotPreviewCallback(
            (data, owner) -> {
              if (generation != token || camera != owner) return;
              String text = QrFrames.decode(data, w, h);
              if (text != null)
                ui.post(
                    () -> {
                      if (generation == token) accept(text);
                    });
              worker.postDelayed(() -> sample(token, w, h), 110);
            });
      } catch (RuntimeException e) {
        error(token);
      }
    }
  }
}
