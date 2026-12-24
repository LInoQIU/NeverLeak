package cn.xiaoyu.ledger;

import static android.view.Gravity.*;
import static cn.xiaoyu.ledger.Core.*;
import static cn.xiaoyu.ledger.Ui.*;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

final class Tools {
  static final int QR_SEND = 670, QR_RECEIVE = 671;
  final MainActivity a;
  final Updates updates;
  final Context c;
  static final int EXPORT = 601, IMPORT = 602, RESTORE = 603, FOLDER = 604;

  Tools(MainActivity activity) {
    a = activity;
    updates = new Updates(activity);
    c = a.getApplicationContext();
  }

  String when(long t) {
    return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(t));
  }

  private static final String[] STARTS = {"总览", "流水", "", "账户", "直接记账"};

  int startPage() {
    int start = Vault.prefs(c).getInt("startPage", 0);
    return start == 1 || start == 3 || start == 4 ? start : 0;
  }

  void chooseStart() {
    LinearLayout list = a.col();
    for (int page : new int[]{0, 1, 3, 4}) {
      if (page != 0) a.space(list, 8);
      a.add(list, a.chip(STARTS[page], startPage() == page, () -> {
        Vault.prefs(c).edit().putInt("startPage", page).apply();
        settings();
      }), W, 48);
    }
    a.space(list, 10);
    a.hint(list, "直接记账会在启动或回到应用后打开今天的支出。已打开的表单会保留，开启应用锁时先解锁。");
    a.panel("启动页面", list, null, null);
  }

  void settings() {
    LinearLayout panel = a.col();
    a.label(panel, "记账偏好");
    a.full(panel, a.line("add", SKY, "启动页面", STARTS[startPage()], this::chooseStart));
    a.divider(panel);
    a.full(panel, a.line("wallet", PURPLE, "默认付款账户",
        a.active(a.profile.payment()) ? a.name(a.profile.payment()) : "沿用上次选择", a::choosePayment));
    a.divider(panel);
    a.full(panel, a.line("folder", AMBER, "分类管理", "自定义分类 · " + CategoryLibrary.MODES[a.library.mode()],
        () -> a.library.manage("out", "")));
    a.label(panel, "安全与隐私");
    a.full(
        panel,
        a.line("finger", BLUE, "应用锁", a.isLocked() ? "已开启 · 点击关闭" : "打开应用时验证身份", a::toggleLock));
    a.divider(panel);
    a.full(panel, a.line("lock", MINT, "本机加密", "已开启 · 密钥由 Android Keystore 管理", null));
    a.label(panel, "显示与应用");
    a.full(
        panel,
        a.line(
            "wave",
            SKY,
            "减弱动效",
            a.reduce ? "已开启 · 已停用滑动过渡和回弹" : "关闭 · 跟随系统动画设置",
            () -> {
              a.reduce = !a.reduce;
              Vault.prefs(c).edit().putBoolean("reduce", a.reduce).apply();
              a.dock.refresh();
              settings();
            }));
    a.divider(panel);
    a.full(panel, a.line("load", BLUE, "检查更新", updates.summary(), updates::show));
    a.divider(panel);
    a.full(panel, a.line("info", SUB, "使用说明", "NeverLeak  " + updates.current, this::help));
    a.panel("安全与偏好", panel, null, null);
  }

  String status() {
    SharedPreferences p = Vault.prefs(c);
    if (p.getBoolean("dailyError", false)) return "本机快照未完成，请检查空间";
    if (p.getBoolean("autoError", false)) return "外部备份失败，请检查授权";
    if (!Vault.exists(Vault.schedule(c))) return "本机快照已开启 · 可选外部目录";
    long last = p.getLong("last", 0);
    return last == 0 ? "已启用外部备份" : "上次外部备份  " + when(last);
  }

  void help() {
    LinearLayout panel = a.col();
    guide(panel, "余额如何计算", "以人民币记账。每个账户从开始日第一笔账之前的余额算起。信用卡欠款可填负数，还款记为转入信用卡。所有账户的当前余额包含负数。");
    guide(panel, "选择分类", "点大类即可记账。点下方常用项或「更多」可选最多三项细分，取消最后一项会保留大类。「搜索分类」可用别名、拼音和首字母，例如购车、maifang、gfsf。");
    guide(panel, "查找流水", "右上角切换月份或全部日期。账户和分类可组合筛选。「关联」包括同义词和部分未细分的旧账。精确统计请用「类型与分类」选定细分项。");
    guide(panel, "选择日期", "总览切换月份只影响收支、预算和流水。记账时请核对日期。统计页可滑动查看当月每日余额。");
    guide(panel, "修正账目", "点已有流水可修改、复制或删除。长按流水可多选，全选涵盖筛选结果的全部页面。点账户可编辑起始日与余额。转账同时更新两个账户，收支统计不重复计入。");
    guide(panel, "本地与隐私", "仅检查更新时连接 GitHub，不上传账本。自动检查默认关闭。眼睛按钮隐藏概览和账户选择器的金额，编辑与同步核对仍会显示金额。应用锁开启后切到后台即锁定。");
    guide(panel, "保留数据", "卸载或清除数据会丢失本机账本和快照。使用新增细分前请将同步设备都升级到 1.1.0 或更高版本。请把加密文件另存到安全位置，保管好密码。单个解密账本最大 48 MiB。");
    a.space(panel, 16);
    a.full(
        panel,
        a.button(
            "开源许可",
            false,
            () ->
                a.work(
                    () -> {
                      try (InputStream in = c.getResources().openRawResource(R.raw.notices)) {
                        return new String(
                            Vault.take(in, 1024 * 1024), java.nio.charset.StandardCharsets.UTF_8);
                      }
                    },
                    text -> {
                      LinearLayout body = a.col();
                      a.full(body, a.txt(text, 12, SUB, false));
                      a.panel("开源许可", body, null, null);
                    },
                    a::note)));
    a.panel("使用说明", panel, null, null);
  }

  void guide(LinearLayout l, String t, String s) {
    a.space(l, 14);
    a.full(l, a.txt(t, 15, TEXT, true));
    a.hint(l, s);
  }

  void syncMenu() {
    LinearLayout l = a.col();
    a.full(l, a.line("qr", BLUE, "出示加密二维码", "在这台手机上生成同步码", () -> password(QR_SEND, null, null)));
    a.divider(l);
    a.full(l, a.line("scan", PURPLE, "扫描同步码", "读取另一台手机的加密账本", a.codes::request));
    a.label(l, "同步文件 · 适合大账本或异地传输");
    a.full(l, a.line("save", BLUE, "导出同步文件", "设置密码，保存完整账本", this::export));
    a.divider(l);
    a.full(l, a.line("sync", MINT, "导入同步文件", "先看差异，再决定是否合并", () -> pick(false)));
    guide(l, "两台手机在身边", "发送方设置密码并出示二维码，接收方扫码后输入同一密码。多张码会循环播放，扫齐后才能核对差异。");
    guide(l, "让两边保持一致", "合并只更新接收方。若两边都有新记录，再反向同步一次。请单独告知密码。");
    guide(l, "冲突如何处理", "单边改动自动采用。两边都改过、删除与修改相遇或发现疑似重复时，由你选择。独立创建的账户不会按名称强行合并。");
    a.panel("跨设备同步", l, null, null);
  }

  void backupMenu() {
    LinearLayout l = a.col();
    a.full(l, a.line("save", BLUE, "导出加密备份", "可用于换机或同步", this::export));
    a.divider(l);
    a.full(l, a.line("load", AMBER, "换机或完整恢复", "替换本机账本 · 兼容旧版 JSON", () -> pick(true)));
    a.divider(l);
    a.full(l, a.line("clock", PURPLE, "本机快照", "记账日、批量删除和导入前的副本", this::snapshots));
    a.divider(l);
    boolean enabled = Vault.exists(Vault.schedule(c));
    a.full(l, a.line("folder", MINT, enabled ? "更换备份目录" : "开启定期文件备份", status(), this::folder));
    if (enabled) {
      a.space(l, 10);
      LinearLayout actions = a.row();
      a.grow(
          actions,
          a.button(
              "立即备份",
              false,
              () ->
                  a.work(
                      () -> Vault.auto(c, true),
                      ok -> {
                        a.note(ok ? "备份已写入并校验" : "备份失败，请重新选择目录");
                        backupMenu();
                      },
                      a::note)),
          46);
      a.space(actions, 8);
      a.grow(
          actions,
          a.button(
              "关闭定期备份",
              false,
              () ->
                  a.confirm(
                      "关闭定期备份？",
                      "已保存的备份文件不会删除。",
                      "关闭",
                      () ->
                          a.work(
                              () -> {
                                Vault.stopAuto(c);
                                return true;
                              },
                              v -> backupMenu(),
                              a::note))),
          46);
      a.full(l, actions);
    }
    a.hint(l, "授权文件夹后会新建独立目录，立即备份一次。之后有变动时约每天备份，实际时间由系统安排。外部文件由你管理，不会自动删除。");
    a.hint(l, "卸载会清除本机快照，请至少保留一份应用外的备份。");
    a.panel("备份与迁移", l, null, null);
  }

  void snapshots() {
    List<File> files = Vault.snapshots(c, "");
    LinearLayout l = a.col();
    if (files.isEmpty()) a.hint(l, "还没有可以恢复的本机快照。");
    for (File f : files) {
      String title =
          f.getName().startsWith("day")
              ? "记账日快照"
              : f.getName().startsWith("library-") ? "首次修改分类前账本"
              : f.getName().startsWith("merge-") ? "合并分类前账本"
              : f.getName().startsWith("batch") ? "批量删除前账本"
              : f.getName().startsWith("upgrade") ? "升级前账本" : "导入前账本";
      a.full(
          l,
          a.line(
              "clock",
              BLUE,
              title,
              when(f.lastModified()),
              () -> a.work(() -> Vault.open(Vault.read(f)), raw -> review(raw, true), a::note)));
      a.divider(l);
    }
    a.hint(l, "点选快照可先核对余额和笔数。确认后才会替换账本。");
    a.panel("本机快照", l, null, null);
  }

  void launch(Intent i, int code) {
    try {
      a.startActivityForResult(i, code);
    } catch (Exception e) {
      a.note("无法打开系统文件选择器");
    }
  }

  void export() {
    launch(
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/octet-stream")
            .putExtra(Intent.EXTRA_TITLE, "NeverLeak-" + Vault.date("yyyyMMdd-HHmmss") + ".island"),
        EXPORT);
  }

  void pick(boolean restore) {
    launch(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*"),
        restore ? RESTORE : IMPORT);
  }

  void folder() {
    launch(
        new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION),
        FOLDER);
  }

  void picked(int code, Intent i) {
    if (i == null || i.getData() == null) return;
    Uri uri = i.getData();
    if (!"content".equals(uri.getScheme())) {
      a.note("请选择系统文档");
      return;
    }
    if (code == EXPORT || code == FOLDER) password(code, uri, null);
    else if (code == IMPORT || code == RESTORE) {
      a.work(
          () -> {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
              return Vault.take(in, Vault.MAX_PACK);
            }
          },
          raw -> {
            if (Vault.portable(raw)) password(code, null, raw);
            else review(raw, code == RESTORE);
          },
          a::note);
    }
  }

  void password(int code, Uri dest, byte[] file) {
    boolean create = code == EXPORT || code == FOLDER || code == QR_SEND;
    LinearLayout l = a.col();
    int flags = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    EditText first = a.edit(create ? "至少 8 个字符" : "输入发送方设置的密码", "", 128);
    first.setInputType(flags);
    a.full(l, first);
    EditText second = a.edit("再输入一次", "", 128);
    second.setInputType(flags);
    if (create) {
      a.space(l, 10);
      a.full(l, second);
    }
    a.hint(l, create ? "使用独立长密码。忘记密码无法恢复文件，请妥善保管。" : "密码仅在本机验证。");
    if (code == FOLDER) a.hint(l, "系统会在所选位置创建专用子目录。自动备份所需的文件密钥会加密保存在本机，关闭定期备份会删除配置。");
    TextView state = a.txt("", 13, SKY, false);
    a.space(l, 8);
    a.full(l, state);
    a.panel(
        code == QR_SEND
            ? "设置同步码密码"
            : code == QR_RECEIVE ? "解锁同步码" : code == FOLDER ? "设置自动备份密码" : create ? "加密导出" : "解锁备份",
        l,
        code == QR_SEND ? "生成加密二维码" : create ? "确认并保存" : "解锁并核对",
        () -> {
          if (a.saving) return;
          if (create && first.length() < 8) {
            a.note("密码至少 8 个字符");
            return;
          }
          if (create && !TextUtils.equals(first.getText(), second.getText())) {
            a.note("两次密码不一致");
            return;
          }
          if (first.length() == 0) return;
          char[] secret = new char[first.length()];
          first.getText().getChars(0, first.length(), secret, 0);
          Dialog current = a.sheet;
          state.setText(create ? "正在加密，请稍候…" : "正在验证文件，请稍候…");
          a.getSystemService(android.view.inputmethod.InputMethodManager.class)
              .hideSoftInputFromWindow(first.getWindowToken(), 0);
          first.setEnabled(false);
          second.setEnabled(false);
          first.setText("");
          second.setText("");
          a.work(
              () -> {
                try {
                  if (code == FOLDER) Vault.setup(c, dest, secret);
                  else if (code == EXPORT || code == QR_SEND) {
                    byte[] packed =
                        Vault.portableFile(Vault.open(Vault.read(Vault.file(c))), secret);
                    if (code == QR_SEND) {
                      if (packed.length > QrFrames.MAX_BYTES)
                        throw new IOException("加密后超过 60 KiB，请改用同步文件，账本未截断");
                      return packed;
                    }
                    Vault.output(c, dest, packed);
                    try (InputStream in = c.getContentResolver().openInputStream(dest)) {
                      if (!Arrays.equals(packed, Vault.take(in, Vault.MAX_PACK)))
                        throw new IOException("导出文件校验失败");
                    }
                  } else return Vault.importFile(file, secret);
                  return EMPTY;
                } finally {
                  Arrays.fill(secret, '\0');
                }
              },
              bytes -> {
                if (code == QR_SEND) {
                  if (a.sheet == current && current.isShowing()) a.codes.send(bytes);
                } else if (create) {
                  if (a.sheet == current) a.dismiss();
                  a.note(code == FOLDER ? "已创建目录并完成首次备份" : "已导出加密文件并校验");
                } else if (a.sheet == current && current.isShowing()) {
                  first.setEnabled(true);
                  second.setEnabled(true);
                  state.setText("");
                  review(bytes, code == RESTORE);
                }
              },
              msg -> {
                first.setEnabled(true);
                second.setEnabled(true);
                state.setText(msg);
                a.note(msg);
              });
          // The secure sheet already shows the current task. Avoid rendering a
          // continuous full-window progress animation behind it during key derivation.
          a.progress.setVisibility(View.GONE);
        });
    a.sheet.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    a.focus(first);
  }

  void review(byte[] raw, boolean replace) {
    new Review(raw, replace).begin();
  }

  final class Review {
    final byte[] raw;
    final boolean replace;
    final JSONObject choices = new JSONObject();
    int step;
    JSONArray conflicts;

    Review(byte[] data, boolean restore) {
      raw = data;
      replace = restore;
    }

    JSONObject command(String op) {
      return obj(
          "op", op, "replace", replace, "choices", choices, "today", Vault.date("yyyy-MM-dd"));
    }

    void begin() {
      a.work(
          () -> {
            if (!a.loaded) Core.prepareRecovery();
            return ask(command("preview"), raw);
          },
          report -> {
            conflicts = report.optJSONArray("conflicts");
            if (conflicts.length() > 0) {
              step = 0;
              conflict();
            } else show(report);
          },
          msg -> {
            a.note(msg);
          });
    }

    void conflict() {
      JSONObject item = conflicts.optJSONObject(step);
      boolean naming = item.optString("type").equals("分类同名");
      boolean duplicate = item.optString("type").equals("疑似重复流水");
      boolean near = item.optString("type").equals("金额待核对");
      String key = item.optString("key");
      LinearLayout l = a.col();
      a.hint(
          l,
          naming ? "两端分别创建了同名分类。保留两边的分类和流水，选择哪一边沿用原名。" : near
              ? "两台手机新增的流水只有金额不同。若是两次消费，可保留两笔。"
              : duplicate ? "两台手机各新增了一笔内容完全相同的流水。" : "两边的记录存在差异。选择要保留的版本，最后统一确认。");
      String[] title =
          naming ? new String[] {"本机沿用原名", "对方沿用原名"} : duplicate ? new String[] {"只保留一笔", "两笔都保留"} : new String[] {"使用本机版本", "使用对方版本"};
      for (int i = 0; i < 2; i++) {
        boolean remote = i == 1;
        a.space(l, 13);
        LinearLayout block = a.card();
        a.pad(block, 14, 13);
        a.full(block, a.txt(remote ? "对方" : "本机", 13, remote ? MINT : SKY, true));
        a.space(block, 7);
        a.full(block, a.txt(item.optString(remote ? "theirs" : "mine"), 16, TEXT, true));
        a.space(block, 12);
        a.full(
            block,
            a.button(
                title[i],
                false,
                () -> {
                  put(choices, key, remote);
                  if (step + 1 < conflicts.length()) {
                    step++;
                    conflict();
                  } else begin();
                }));
        a.full(l, block);
      }
      if (near) {
        a.space(l, 10);
        a.full(
            l,
            a.button(
                "两笔都保留",
                false,
                () -> {
                  put(choices, key, "both");
                  if (step + 1 < conflicts.length()) {
                    step++;
                    conflict();
                  } else begin();
                }));
      }
      if (step > 0) {
        a.space(l, 10);
        a.full(
            l,
            a.button(
                "上一处",
                false,
                () -> {
                  step--;
                  conflict();
                }));
      }
      a.panel(
          item.optString("type") + "  " + (step + 1) + " / " + conflicts.length(), l, null, null);
    }

    void counts(LinearLayout l, String title, JSONObject v, int color) {
      a.space(l, 13);
      LinearLayout block = a.card();
      a.pad(block, 15, 12);
      a.full(
          block,
          a.txt(
              title + "    " + v.optInt("accounts") + " 个账户 · " + v.optInt("rows") + " 笔",
              13,
              color,
              true));
      a.space(block, 3);
      long t = v.optLong("total");
      a.add(block, a.number("¥ " + (t < 0 ? "−" : "") + money(t), 22, TEXT), W, 31);
      a.full(l, block);
    }

    void show(JSONObject report) {
      LinearLayout l = a.col();
      JSONObject local = report.optJSONObject("local"), remote = report.optJSONObject("remote");
      boolean identical = report.optBoolean("identical") && a.loaded;
      if (a.loaded) counts(l, "本机", local, SUB);
      counts(l, "文件", remote, SKY);
      if (!replace && !identical) counts(l, "合并后", report.optJSONObject("result"), MINT);
      if (replace && report.optBoolean("restoresHidden"))
        a.hint(l, report.optBoolean("remoteHidden") ? "恢复后将隐藏金额。" : "恢复后将显示金额。");
      if (identical) a.hint(l, "账户、分类、流水与预算版本一致，无需重复导入。");
      else {
        if (!replace
            && report.optInt("shared") == 0
            && local.optInt("accounts") > 0
            && remote.optInt("accounts") > 0) {
          a.space(l, 11);
          a.full(l, a.txt("两个账本没有共同账户，合并会把两边的余额相加。请确认它们对应不同的资金。", 14, AMBER, true));
        }
        a.hint(
            l,
            "记录变动　新增 "
                + report.optInt("added")
                + "　更新 "
                + report.optInt("changed")
                + "　删除 "
                + report.optInt("removed"));
        JSONArray differences = report.optJSONArray("changes");
        if (!replace && differences != null && differences.length() > 0) {
          int total = report.optInt("added") + report.optInt("changed") + report.optInt("removed");
          a.label(l, total > differences.length() ? "前 " + differences.length() + " 处变动" : "变动明细");
          for (int i = 0; i < differences.length(); i++) {
            if (i > 0) a.divider(l);
            TextView detail = a.txt(differences.optString(i), 13, TEXT, false);
            a.pad(detail, 0, 9);
            a.full(l, detail);
          }
        }
        a.hint(l, replace ? "完整恢复将替换本机账本。若要保留两边的改动，请取消并选择跨设备同步。" : "合并后，可向另一台手机出示新二维码或发送文件，再合并一次。");
        if (a.loaded) a.hint(l, "写入前会自动保留本机快照，可从备份页恢复。");
      }
      a.panel(
          identical ? "账本已一致" : replace ? "核对恢复内容" : "核对合并结果",
          l,
          identical ? "完成" : replace ? "确认替换" : "确认合并",
          () -> {
            if (identical) {
              a.dismiss();
              return;
            }
            Runnable apply =
                () -> {
                  if (a.loaded)
                    a.save(
                        command("apply"),
                        raw,
                        replace ? "账本已恢复" : "已合并账本",
                        () -> {
                          a.reset();
                          a.page = 0;
                          a.month = java.time.YearMonth.now();
                        });
                  else
                    a.work(
                        () -> {
                          Core.recover(c, command("apply"), raw);
                          return true;
                        },
                        v -> {
                          a.dismiss();
                          a.openBook();
                        },
                        a::note);
                };
            if (replace) a.confirm("用文件替换账本？", "请核对上方账户数量、流水笔数和余额。", "替换", apply);
            else apply.run();
          });
    }
  }
}
