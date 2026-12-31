package app.neverleak.android;

import static app.neverleak.android.Ui.*;
import android.content.*;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.net.*;
import org.json.JSONObject;

final class Updates {
  private final MainActivity a;
  private final SharedPreferences prefs;
  final String current;
  private boolean busy;
  private TextView status, check, link;
  private String message;

  Updates(MainActivity a) {
    this.a = a;
    prefs = a.getSharedPreferences("release_checks", Context.MODE_PRIVATE);
    try {
      current = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
    } catch (android.content.pm.PackageManager.NameNotFoundException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private boolean enabled() { return prefs.getBoolean("auto", false); }

  private String available() {
    String tag = prefs.getString("latest", "");
    try { return ReleaseCheck.newer(tag, current) ? tag : ""; }
    catch (IllegalArgumentException e) { return ""; }
  }

  String summary() {
    String tag = available();
    return tag.isEmpty() ? Lang.t("当前 ") + current + (enabled() ? Lang.t(" · 自动检查已开启") : Lang.t(" · 自动检查已关闭"))
                         : Lang.t("发现新版本 ") + tag;
  }

  void onForeground() {
    if (ReleaseCheck.due(enabled(), prefs.getLong("attempt", 0), System.currentTimeMillis()))
      start(true);
  }

  void show() {
    LinearLayout body = a.col();
    a.full(body, a.line("load", BLUE, "NeverLeak  " + current, "GitHub · " + ReleaseCheck.REPO, null));
    status = a.txt("", 14, SKY, true);
    status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    a.full(body, status);
    a.space(body, 15);
    check = a.button(Lang.t("立即检查"), true, () -> start(false));
    a.full(body, check);
    a.space(body, 8);
    link = a.button("", false, this::open);
    a.full(body, link);
    a.space(body, 16);
    a.divider(body);
    LinearLayout row = a.row();
    a.grow(row, a.txt(Lang.t("自动检查更新"), 15, TEXT, true), H);
    Switch toggle = new Switch(a);
    toggle.setContentDescription(Lang.t("自动检查更新"));
    toggle.setChecked(enabled());
    toggle.setMinHeight(a.dp(48));
    toggle.setThumbTintList(android.content.res.ColorStateList.valueOf(enabled() ? SKY : SUB));
    toggle.setOnCheckedChangeListener((v, on) -> {
      prefs.edit().putBoolean("auto", on).apply();
      toggle.setThumbTintList(android.content.res.ColorStateList.valueOf(on ? SKY : SUB));
      if (on) onForeground();
    });
    a.add(row, toggle, H, H);
    row.setOnClickListener(v -> toggle.toggle());
    a.full(body, row);
    a.hint(body, Lang.t("开启后，打开或返回应用时每 24 小时最多自动检查一次。只向 GitHub 查询公开正式版，不发送账本数据，不自动下载安装。"));
    render();
    a.panel(Lang.t("检查更新"), body, null, null);
  }

  private void render() {
    if (status == null) return;
    String tag = available();
    long last = prefs.getLong("success", 0);
    String text = message != null ? message : !tag.isEmpty() ? Lang.t("发现新版本 ") + tag :
        last == 0 ? Lang.t("尚未检查") : Lang.t("上次查询的版本为 ") + prefs.getString("latest", "");
    if (last > 0) text += Lang.t("\n上次成功检查  ") + a.tools.when(last);
    status.setText(busy ? Lang.t("正在连接 GitHub…") : text);
    check.setEnabled(!busy);
    check.setAlpha(busy ? .55f : 1f);
    link.setText(tag.isEmpty() ? Lang.t("查看 GitHub 发布页") : Lang.t("前往 GitHub 下载 ") + tag);
  }

  private void open() {
    String tag = available();
    String url = ReleaseCheck.RELEASES + (tag.isEmpty() ? "" : "/tag/" + tag);
    try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
    catch (ActivityNotFoundException | SecurityException e) { a.note(Lang.t("请在浏览器中打开 ") + url); }
  }

  static String parse(String body, String local) throws Exception {
    JSONObject data = new JSONObject(body);
    if (data.getBoolean("draft") || data.getBoolean("prerelease")) throw new IllegalArgumentException();
    String tag = data.getString("tag_name");
    ReleaseCheck.newer(tag, local);
    return tag;
  }

  private void start(boolean automatic) {
    if (busy) return;
    busy = true;
    prefs.edit().putLong("attempt", System.currentTimeMillis()).apply();
    render();
    // Keep even slow DNS lookups off the serialized ledger worker.
    new Thread(() -> {
      String tag = "", error = null;
      try {
        try {
          tag = ReleaseCheck.web((HttpURLConnection) new URL(ReleaseCheck.LATEST).openConnection());
          ReleaseCheck.newer(tag, current);
        } catch (IOException webFailure) {
          if (automatic && !enabled()) throw webFailure;
          HttpURLConnection conn = (HttpURLConnection) new URL(ReleaseCheck.API).openConnection();
          tag = parse(ReleaseCheck.read(conn), current);
        }
      } catch (FileNotFoundException e) { error = Lang.t("未找到公开正式版，请查看发布页"); }
      catch (ReleaseCheck.Limit e) { error = Lang.t("GitHub 请求额度受限，请稍后重试或查看发布页"); }
      catch (ReleaseCheck.Denied e) { error = Lang.t("GitHub 拒绝访问（403），请尝试打开发布页"); }
      catch (IOException e) { error = Lang.t("无法连接 GitHub，请检查网络后重试"); }
      catch (Exception e) { error = Lang.t("无法识别版本信息，请查看发布页"); }
      final String result = tag, failure = error;
      a.runOnUiThread(() -> {
        busy = false;
        if (automatic && !enabled()) {
          render();
          return;
        }
        message = failure;
        if (failure == null) {
          prefs.edit().putLong("success", System.currentTimeMillis()).putString("latest", result).apply();
          int order = ReleaseCheck.comparePublishedToInstalled(result, current);
          message = order > 0 ? Lang.t("发现新版本 ") + result
              : order < 0 ? Lang.t("当前版本高于发布版 ") + result : Lang.t("已是最新版本");
        }
        if (!a.alive()) return;
        render();
        if (failure == null && !available().isEmpty() && a.foreground && !a.locked
            && (status == null || !status.isShown()))
          a.note(Lang.t("发现 NeverLeak ") + result + Lang.t("，请前往「账户 → 安全与偏好」查看"));
      });
    }, "NeverLeak-Releases").start();
  }
}
