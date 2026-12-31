package app.neverleak.android;

import static android.view.Gravity.*;
import static app.neverleak.android.Core.*;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.fingerprint.FingerprintManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import org.json.*;

abstract class Session extends Ui {
  int page, offset;
  YearMonth month = YearMonth.now();
  LocalDate day = LocalDate.now();
  String onDay = "";
  String filter = "", kind = "", category = "", query = "", metric = "out";
  boolean literal, all, loaded, saving, foreground, locked, authenticating, started;
  JSONObject data;
  JSONArray accounts;
  int activeCount;
  LocalProfile profile = new LocalProfile(obj());
  byte[] savedDraft;
  JSONObject recoveredDraft;

  boolean active(String id) {
    return byId.containsKey(id) && !profile.archived(id);
  }

  void forgetUndo() {}
  final HashMap<String, JSONObject> byId = new HashMap<>();
  FrameLayout root, app;
  ProgressBar progress;
  // Incremented only on the UI thread. Workers can abandon superseded, read-only
  // views before parsing/scanning the ledger; all writes still use the normal FIFO.
  private volatile int generation;
  final int viewGeneration() { return generation; }
  JSONObject displayedRequest;
  private Dialog shield;
  private CancellationSignal auth;
  private Runnable credentialResult;
  private boolean promptOnResume = true;
  private final ArrayDeque<Runnable> pending = new ArrayDeque<>();
  static final int AUTH = 804;

  int bottomSafe;
  boolean imeVisible;
  abstract void positionDock();

  abstract void render(boolean animate);

  abstract void recovery(String msg);

  abstract void picked(int req, Intent intent);

  abstract void go(int target);

  boolean alive() {
    return !isFinishing() && !isDestroyed();
  }

  void onceVisible(Runnable fn) {
    if (!alive()) return;
    if (locked || !foreground) {
      pending.add(fn);
    } else fn.run();
  }

  void drain() {
    if (!loaded && !started) openBook();
    while (!pending.isEmpty() && !locked && foreground) pending.remove().run();
  }

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    locked = isLocked();
    secure(getWindow());
    root = new FrameLayout(this);
    root.setBackgroundColor(BG);
    if (Build.VERSION.SDK_INT >= 30) {
      // Draw only the backdrop behind bars and cutouts. Child coordinates stay inset-safe.
      Window window = getWindow();
      window.setDecorFitsSystemWindows(false);
      WindowManager.LayoutParams attrs = window.getAttributes();
      attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
      window.setAttributes(attrs);
      window.setStatusBarColor(Color.TRANSPARENT);
      window.setNavigationBarColor(Color.TRANSPARENT);
      window.setNavigationBarContrastEnforced(false);
      root.setOnApplyWindowInsetsListener(
          (v, insets) -> {
            Insets i =
                insets.getInsets(
                    WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.mandatorySystemGestures()
                        | WindowInsets.Type.ime());
            boolean keyboard = insets.isVisible(WindowInsets.Type.ime());
            boolean changed = keyboard != imeVisible || bottomSafe != (keyboard ? 0 : i.bottom);
            imeVisible = keyboard;
            bottomSafe = keyboard ? 0 : i.bottom;
            v.setPadding(i.left, i.top, i.right, imeVisible ? i.bottom : 0);
            if (changed) positionDock();
            return WindowInsets.CONSUMED;
          });
    }
    setContentView(root);
    app = new FrameLayout(this);
    root.addView(app, new FrameLayout.LayoutParams(W, W));
    progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    progress.setIndeterminate(true);
    root.addView(progress, new FrameLayout.LayoutParams(W, dp(5), TOP));
    progress.setVisibility(View.GONE);
  }

  @Override
  public void onResume() {
    super.onResume();
    foreground = true;
    if (locked) {
      showShield();
      return;
    }
    resumeBook();
  }

  void resumeBook() {
    LocalDate now = LocalDate.now();
    if (!day.equals(now)) {
      if (onDay.isEmpty() && month.equals(YearMonth.from(day))) month = YearMonth.from(now);
      day = now;
      if (loaded) refresh(false);
    }
    drain();
  }

  @Override
  public void onStop() {
    foreground = false;
    if (isLocked()) {
      locked = true;
      promptOnResume = credentialResult == null;
      if (auth != null) {
        auth.cancel();
        auth = null;
        authenticating = false;
      }
      if (alive()) showShield();
    }
    super.onStop();
  }

  @Override
  public void onDestroy() {
    dismiss();
    if (shield != null) shield.dismiss();
    if (auth != null) auth.cancel();
    pending.clear();
    super.onDestroy();
  }

  @Override
  public void onConfigurationChanged(android.content.res.Configuration cfg) {
    super.onConfigurationChanged(cfg);
    den = getResources().getDisplayMetrics().density;
    sizeSheet();
  }

  @Override
  public void onBackPressed() {
    if (!locked && page != 0) go(0);
    else moveTaskToBack(true);
  }

  private void showShield() {
    boolean initial = shield == null;
    if (initial) {
      Dialog d = new Dialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen);
      shield = d;
      d.setCancelable(false);
      d.setOnKeyListener(
          (dlg, key, e) -> {
            if (key != KeyEvent.KEYCODE_BACK) return false;
            if (e.getAction() == KeyEvent.ACTION_UP) moveTaskToBack(true);
            return true;
          });
      LinearLayout box = col();
      box.setGravity(CENTER);
      pad(box, 28, 18);
      box.setBackgroundColor(BG);
      add(box, tile("finger", BLUE, 80), 80, 80);
      space(box, 22);
      add(box, txt(Lang.t("NeverLeak已锁定"), 21, TEXT, true), H, H);
      space(box, 22);
      add(box, button(Lang.t("验证身份"), true, () -> authenticate(this::unlock)), 220, H);
      ScrollView shieldScroll = new ScrollView(this);
      shieldScroll.setBackgroundColor(BG);
      shieldScroll.setFillViewport(true);
      shieldScroll.addView(box, new FrameLayout.LayoutParams(W, H));
      d.setContentView(shieldScroll);
      secure(d.getWindow());
      d.show();
    }
    if (foreground && credentialResult == null && !authenticating && promptOnResume) {
      promptOnResume = false;
      root.post(
          () -> {
            if (locked && foreground && !authenticating && shield != null)
              authenticate(this::unlock);
          });
    }
  }

  private void unlock() {
    if (!alive()) return;
    locked = false;
    if (shield != null) {
      shield.dismiss();
      shield = null;
    }
    if (foreground) resumeBook();
  }

  private void credential(Runnable yes) {
    if (credentialResult != null || !alive()) return;
    Intent i =
        getSystemService(KeyguardManager.class)
            .createConfirmDeviceCredentialIntent("NeverLeak", Lang.t("验证身份以访问本机账本"));
    if (i == null) {
      note(Lang.t("请先在系统设置中启用锁屏密码"));
      return;
    }
    authenticating = true;
    credentialResult = yes;
    try {
      startActivityForResult(i, AUTH);
    } catch (Exception e) {
      credentialResult = null;
      authenticating = false;
      note(Lang.t("系统验证暂不可用"));
    }
  }

  private void authenticate(Runnable yes) {
    if (authenticating || !alive()) return;
    if (!getSystemService(KeyguardManager.class).isDeviceSecure()) {
      note(Lang.t("请先在系统设置中启用锁屏密码"));
      return;
    }
    if (Build.VERSION.SDK_INT < 28) {
      FingerprintManager mgr = getSystemService(FingerprintManager.class);
      if (mgr == null || !mgr.isHardwareDetected() || !mgr.hasEnrolledFingerprints()) {
        credential(yes);
        return;
      }
      CancellationSignal token = new CancellationSignal();
      auth = token;
      authenticating = true;
      AlertDialog prompt =
          new AlertDialog.Builder(this)
              .setTitle(Lang.t("请验证指纹"))
              .setMessage(Lang.t("请将手指放在指纹传感器上"))
              .setNegativeButton(
                  Lang.t("取消"),
                  (x, i) -> {
                    token.cancel();
                    authenticating = false;
                  })
              .setOnCancelListener(
                  x -> {
                    token.cancel();
                    authenticating = false;
                  })
              .create();
      secure(prompt.getWindow());
      prompt.show();
      mgr.authenticate(
          null,
          token,
          0,
          new FingerprintManager.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(FingerprintManager.AuthenticationResult r) {
              prompt.dismiss();
              if (token.isCanceled()) return;
              authenticating = false;
              yes.run();
            }

            @Override
            public void onAuthenticationError(int code, CharSequence reason) {
              prompt.dismiss();
              if (!token.isCanceled()) {
                authenticating = false;
                credential(yes);
              }
            }
          },
          null);
      return;
    }
    biometrics(yes);
  }

  @android.annotation.TargetApi(28)
  private void biometrics(Runnable yes) {
    CancellationSignal token = new CancellationSignal();
    auth = token;
    authenticating = true;
    try {
      BiometricPrompt.Builder b =
          new BiometricPrompt.Builder(this).setTitle("NeverLeak").setSubtitle(Lang.t("验证身份以访问本机账本"));
      if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(
          android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
          | android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL);
      else if (Build.VERSION.SDK_INT == 29) b.setDeviceCredentialAllowed(true);
      else
        b.setNegativeButton(
            Lang.t("取消"),
            getMainExecutor(),
            (d, i) -> {
              token.cancel();
              authenticating = false;
            });
      b.build()
          .authenticate(
              token,
              getMainExecutor(),
              new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                  if (token.isCanceled() || !alive()) return;
                  authenticating = false;
                  yes.run();
                }

                @Override
                public void onAuthenticationError(int code, CharSequence why) {
                  if (token.isCanceled() || !alive()) return;
                  authenticating = false;
                  if (code != 5 && code != 10 && code != 13 && foreground) credential(yes);
                }
              });
    } catch (RuntimeException e) {
      authenticating = false;
      credential(yes);
    }
  }

  void toggleLock() {
    boolean now = isLocked();
    authenticate(
        () -> {
          if (!Vault.prefs(this).edit().putBoolean("lock", !now).commit()) {
            note(Lang.t("未能保存安全设置"));
            return;
          }
          if (now) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
          else secure(getWindow());
          unlock();
          dismiss();
          note(now ? Lang.t("已关闭应用锁") : Lang.t("已开启应用锁，切到后台后将锁定"));
        });
  }

  @Override
  protected void onActivityResult(int code, int result, Intent intent) {
    super.onActivityResult(code, result, intent);
    if (code == AUTH) {
      Runnable r = credentialResult;
      credentialResult = null;
      authenticating = false;
      if (result == RESULT_OK && r != null) r.run();
      return;
    }
    onceVisible(() -> picked(code, result == RESULT_OK ? intent : null));
  }

  String error(Throwable e) {
    if (e instanceof IllegalArgumentException || e instanceof java.io.IOException && e.getMessage()!=null
        && (e.getMessage().matches(".*[一-龥].*") || e.getMessage().equals(Lang.t("加密后超过 60 KiB，请改用同步文件，账本未截断"))
            || e.getMessage().equals(Lang.t("导出文件校验失败")))) return Lang.error(e.getMessage());
    if (e instanceof java.security.GeneralSecurityException) return Lang.t("解密或加密校验失败，请检查设备和文件");
    if (e instanceof SecurityException) return Lang.t("无法访问文件夹，请重新授权");
    return Lang.t("操作未完成，请检查文件、权限和可用空间");
  }

  <T> void work(Callable<T> job, Consumer<T> success, Consumer<String> fail) {
    if (saving) {
      note(Lang.t("正在处理上一项操作"));
      return;
    }
    forgetUndo();
    saving = true;
    progress.setVisibility(View.VISIBLE);
    WORK.execute(
        () -> {
          try {
            T result = job.call();
            runOnUiThread(
                () ->
                    onceVisible(
                        () -> {
                          progress.setVisibility(View.GONE);
                          saving = false;
                          success.accept(result);
                          interactionFinished();
                        }));
          } catch (Exception | LinkageError e) {
            String msg = error(e);
            runOnUiThread(
                () ->
                    onceVisible(
                        () -> {
                          progress.setVisibility(View.GONE);
                          saving = false;
                          fail.accept(msg);
                          interactionFinished();
                        }));
          }
        });
  }

  void openBook() {
    started = true;
    work(
        () -> {
          Core.load(getApplicationContext());
          if (savedDraft != null) {
            try {
              recoveredDraft = new JSONObject(new String(Vault.open(savedDraft), java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception ignored) {
              recoveredDraft = null;
            }
          }
          return LocalProfile.load(this);
        },
        v -> {
          profile = v;
          if (!profile.readable) note(Lang.t("本机偏好读取失败，已暂停修改偏好"));
          loaded = true;
          refresh(false);
        },
        this::recovery);
  }

  JSONObject request() {
    return obj(
        "op",
        "view",
        "valuationBase",FxRates.base(this),"quotes",FxRates.effective(this),
        "month",
        month.toString(),
        "onDay", page == 1 ? onDay : "",
        "today", day.toString(),
        "daily", page == 2,
        "groups", page == 1,
        "filter",
        filter,
        "q",
        query,
        "literal", literal,
        "compareLiteral", page == 1 && !literal && !query.trim().isEmpty(),
        "all",
        all,
        "kind",
        kind,
        "category",
        category,
        "metric",
        metric,
        "offset",
        offset,
        "limit",
        page == 1 ? 40 : page == 0 ? 24 : 5);
  }

  void refresh(boolean animate) { refresh(animate, null); }

  void refresh(boolean animate, Runnable after) {
    int ticket = ++generation;
    JSONObject request = request();
    WORK.execute(
        () -> {
          try {
            if (ticket != generation) return;
            JSONObject response = ask(request, EMPTY);
            if (ticket != generation) return;
            runOnUiThread(
                () ->
                    onceVisible(
                        () -> {
                          if (ticket != generation) return;
                          displayedRequest = request;
                          data = response;
                          accounts = AccountOrder.apply(this, data.optJSONArray("accounts"));
                          hidden = data.optBoolean("hidden");
                          activeCount = 0;
                          byId.clear();
                          for (int i = 0; i < accounts.length(); i++) {
                            JSONObject a = accounts.optJSONObject(i);
                            byId.put(a.optString("id"), a);
                            if (!profile.archived(a.optString("id"))) activeCount++;
                          }
                          render(animate);
                          if (after != null) after.run();
                        }));
          } catch (Exception e) {
            runOnUiThread(() -> onceVisible(() -> { if (ticket == generation) note(error(e)); }));
          }
        });
  }

  void reset() {
    onDay = query = kind = category = filter = "";
    literal = false;
    offset = 0;
    all = false;
  }

  void save(JSONObject event, String message, Runnable after) {
    save(event, EMPTY, message, after);
  }

  void save(JSONObject event, byte[] payload, String message, Runnable after) {
    Dialog expected = sheet;
    work(
        () -> {
          Core.save(getApplicationContext(), event, payload);
          return true;
        },
        v -> {
          if (sheet == expected) dismiss();
          if (after != null) after.run();
          refresh(false);
          if (!message.isEmpty()) note(message);
        },
        this::note);
  }
}
