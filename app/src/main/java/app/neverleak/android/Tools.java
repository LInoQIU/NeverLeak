package app.neverleak.android;

import static android.view.Gravity.*;
import static app.neverleak.android.Core.*;
import static app.neverleak.android.Ui.*;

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
    return new SimpleDateFormat(Lang.en ? "MMM d, yyyy HH:mm" : "yyyy-MM-dd HH:mm", Lang.locale()).format(new Date(t));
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
      a.add(list, a.chip(Lang.t(STARTS[page]), startPage() == page, () -> {
        Vault.prefs(c).edit().putInt("startPage", page).apply();
        settings();
      }), W, 48);
    }
    a.space(list, 10);
    a.hint(list, Lang.t("直接记账会在启动或回到应用后打开今天的支出。已打开的表单会保留，开启应用锁时先解锁。"));
    a.panel(Lang.t("启动页面"), list, null, null);
  }

  void settings() {
    LinearLayout panel = a.col();
    a.label(panel, Lang.t("记账偏好"));
    a.full(panel,a.line("star",SKY,Home53.templatesTitle(),Lang.either("管理仅保存在此设备的模板","Manage templates stored on this device"),a.home53::templates));
    if(a.data!=null&&a.activeCount>0&&a.data.optLong("budget")==0){
      a.divider(panel);
      a.full(panel,a.line("target",SKY,Lang.t("设置预算"),"",()->{a.dismiss();a.budget();}));
    }
    a.divider(panel);
    a.full(panel, a.line("add", SKY, Lang.t("启动页面"), Lang.t(STARTS[startPage()]), this::chooseStart));
    a.divider(panel);
    a.full(panel, a.line("wallet", PURPLE, Lang.t("默认付款账户"),
        a.active(a.profile.payment()) ? a.name(a.profile.payment()) : Lang.t("沿用上次选择"), a::choosePayment));
    a.divider(panel);
    a.full(panel, a.line("folder", AMBER, Lang.t("分类管理"), Lang.either("编辑分类、细分和排列顺序","Edit and reorder categories and subcategories"),
        () -> a.library.manage("out", "")));
    a.label(panel, Lang.t("安全与隐私"));
    a.full(
        panel,
        a.line("finger", BLUE, Lang.t("应用锁"), a.isLocked() ? Lang.t("已开启 · 点击关闭") : Lang.t("打开应用时验证身份"), a::toggleLock));
    a.hint(panel, Lang.either("账本始终在本机加密保存。","Your ledger is always encrypted on this device."));
    a.label(panel, Lang.t("显示与应用"));
    a.full(panel,a.line("gear",SKY,Lang.either("主题","Theme"),a.themeTitle53(),()->a.chooseTheme53(this::settings)));
    a.divider(panel);
    String mode=a.languageMode();
    a.full(panel,a.line("gear",SKY,Lang.either("语言 / Language","Language / 语言"),
       mode.equals("zh")?"简体中文":mode.equals("en")?"English":Lang.either("跟随系统","Follow system"),
       ()->a.chooseLanguage(this::settings)));
    a.divider(panel);
    a.full(
        panel,
        a.line(
            "wave",
            SKY,
            Lang.t("减弱动效"),
            a.reduce ? Lang.t("已开启 · 已停用滑动过渡和回弹") : Lang.t("关闭 · 跟随系统动画设置"),
            () -> {
              a.reduce = !a.reduce;
              Vault.prefs(c).edit().putBoolean("reduce", a.reduce).apply();
              a.scrollFeedback(a.scroll);
              a.scrollFeedback(a.reader);
              a.dock.refresh();
              settings();
            }));
    a.divider(panel);
    a.full(panel, a.line("load", BLUE, Lang.t("检查更新"), updates.summary(), updates::show));
    a.divider(panel);
    a.full(panel, a.line("info", SUB, Lang.t("使用说明"), "NeverLeak  " + updates.current, this::help));
    a.panel(Lang.t("安全与偏好"), panel, null, null);
  }

  String status() {
    SharedPreferences p = Vault.prefs(c);
    if (p.getBoolean("dailyError", false)) return Lang.t("本机快照未完成，请检查空间");
    if (p.getBoolean("autoError", false)) return Lang.t("外部备份失败，请检查授权");
    if (!Vault.exists(Vault.schedule(c))) return Lang.t("本机快照已开启 · 可选外部目录");
    long last = p.getLong("last", 0);
    return last == 0 ? Lang.t("已启用外部备份") : Lang.t("上次外部备份  ") + when(last);
  }

  void help() {
    LinearLayout panel = a.col();
    guide(panel,FxUi.tr("多币种与汇率","Currencies and rates"),FxUi.tr("总资产包括已归档账户的余额。估算资产或换算金额时，优先使用手动汇率。历史收支和预算按记账时的汇率折算为人民币；转账只计手续费，不计本金。","Total assets include archived accounts. Manual rates take priority for asset estimates and conversions. Income, expenses and budgets use CNY values at the recorded rates. Only transfer fees count as spending."));
    guide(panel, Lang.t("余额如何计算"), FxUi.tr("账户余额从期初余额算起，始终用账户币种显示。信用卡欠款可填负数，还款请记为转账。","Each balance starts with the opening amount and is shown in the account currency. Credit card debt can be negative; record repayments as transfers."));
    guide(panel, Lang.t("选择分类"), Lang.t("只选大类也能记账。如需细分，可在常用项或「更多」里选至多三项。取消所有细分后仍保留大类。搜索支持别名、拼音和拼音首字母。"));
    guide(panel, Lang.t("查找流水"), Lang.t("右上角切换月份或全部日期。账户和分类可组合筛选。「关联」包括同义词和部分未细分的旧账。精确统计请用「类型与分类」选定细分项。"));
    guide(panel, Lang.t("选择日期"), Lang.t("总览切换月份只影响收支、预算和流水。记账时请核对日期。统计页可滑动查看当月每日余额。"));
    guide(panel, Lang.t("修正账目"), Lang.t("点一笔流水可编辑、复制或删除。长按可多选；「全选」包括所有符合筛选条件的流水，不只是当前页。点账户可改起始日和期初余额。转账本金不计收支，手续费计为支出。"));
    guide(panel, Lang.t("本地与隐私"), FxUi.tr("账本在本机加密保存，密钥由 Android Keystore 管理。检查更新和在线汇率可以分别开关。在线汇率默认开启，只在需要时获取公开参考汇率，不上传账本。隐藏金额只影响显示。如需在打开应用时验证身份，请开启应用锁。","Your ledger is encrypted locally using a key managed by Android Keystore. Update checks and online rates have separate switches. Online rates are on by default and fetched only when needed. Your ledger is not uploaded. Hiding amounts only changes what you see. Turn on App lock to require identity verification."));
    guide(panel, Lang.t("保留数据"), Lang.t("卸载应用或清除数据会删除本机账本和快照。请在应用外保存一份加密备份，并另行保管密码。单个账本解密后不能超过 48 MiB。"));
    guide(panel,FxUi.tr("同步设备的版本","Versions for sync"),FxUi.tr("内置细分分类需 1.1.0 或更新版本。使用自定义分类需 Build 49，卡组织需 Build 50 r3，外币或转账手续费需 Build 51。含计划记账的账本需 Build 52 或兼容新版；旧版会拒绝读取。同步前请先升级所有设备，不要降级账本。","Built-in subcategories need version 1.1.0 or later. Custom categories need Build 49, card networks need Build 50 r3, and foreign currencies or transfer fees need Build 51. A ledger with scheduled entries needs Build 52 or a compatible later version; older apps will reject it. Upgrade all devices before syncing. Do not downgrade the ledger."));
    a.space(panel, 16);
    a.full(
        panel,
        a.button(
            Lang.t("开源许可"),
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
                      a.panel(Lang.t("开源许可"), body, null, null);
                    },
                    a::note)));
    a.panel(Lang.t("使用说明"), panel, null, null);
  }

  void guide(LinearLayout l, String t, String s) {
    a.space(l, 14);
    a.full(l, a.txt(t, 15, TEXT, true));
    a.hint(l, s);
  }

  void syncMenu() {
    LinearLayout l = a.col();
    a.full(l, a.line("qr", BLUE, Lang.t("出示加密二维码"), Lang.t("在这台手机上生成同步码"), () -> password(QR_SEND, null, null)));
    a.divider(l);
    a.full(l, a.line("scan", PURPLE, Lang.t("扫描同步码"), Lang.t("读取另一台手机的加密账本"), a.codes::request));
    a.label(l, Lang.t("同步文件 · 适合大账本或异地传输"));
    a.full(l, a.line("save", BLUE, Lang.t("导出同步文件"), Lang.t("设置密码，保存完整账本"), this::export));
    a.divider(l);
    a.full(l, a.line("sync", MINT, Lang.t("导入同步文件"), Lang.t("先看差异，再决定是否合并"), () -> pick(false)));
    guide(l, Lang.t("两台手机在身边"), Lang.t("发送方设置密码并出示二维码，接收方扫码后输入同一密码。如果有多张二维码，会循环显示；扫完全部二维码后即可核对改动。"));
    guide(l, Lang.either("同步回另一台设备","Sync back to the other device"), Lang.t("合并只更新接收方。若两边都有新记录，再反向同步一次。请单独告知密码。"));
    guide(l, Lang.t("冲突如何处理"), Lang.t("只有一台设备改过的记录会自动同步。两台设备都改过同一笔、一边删除而另一边修改，或出现疑似重复时，你可以选择保留哪一笔。分别创建的同名账户不会自动合并。"));
    a.panel(Lang.t("跨设备同步"), l, null, null);
  }

  void backupMenu() {
    LinearLayout l = a.col();
    a.full(l,a.line("lock",SKY,Lang.either("导出 CSV 表格","Export CSV"),Lang.either("按日期和账户筛选，仅保存为加密 ZIP","Filter by date and account. Encrypted ZIP only."),a.csv53::open));
    a.divider(l);
    a.full(l, a.line("save", BLUE, Lang.t("导出加密备份"), Lang.t("可用于换机或同步"), this::export));
    a.divider(l);
    a.full(l, a.line("load", AMBER, Lang.t("换机或完整恢复"), Lang.t("替换本机账本 · 兼容旧版 JSON"), () -> pick(true)));
    a.divider(l);
    a.full(l, a.line("clock", PURPLE, Lang.t("本机快照"), Lang.either("日常自动备份，以及批量删除或导入前的备份","Daily snapshots and backups made before bulk deletion or import"), this::snapshots));
    a.divider(l);
    boolean enabled = Vault.exists(Vault.schedule(c));
    a.full(l, a.line("folder", MINT, enabled ? Lang.t("更换备份目录") : Lang.t("开启定期文件备份"), status(), this::folder));
    if (enabled) {
      a.space(l, 10);
      LinearLayout actions = a.row();
      a.grow(
          actions,
          a.button(
              Lang.t("立即备份"),
              false,
              () ->
                  a.work(
                      () -> Vault.auto(c, true),
                      ok -> {
                        a.note(ok ? Lang.t("备份已写入并校验") : Lang.t("备份失败，请重新选择目录"));
                        backupMenu();
                      },
                      a::note)),
          46);
      a.space(actions, 8);
      a.grow(
          actions,
          a.button(
              Lang.t("关闭定期备份"),
              false,
              () ->
                  a.confirm(
                      Lang.t("关闭定期备份？"),
                      Lang.t("已保存的备份文件不会删除。"),
                      Lang.t("关闭"),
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
    a.hint(l, Lang.t("选定文件夹后，应用会新建一个子文件夹并立即备份。账本有变化时，系统会安排约每天一次的备份。应用不会自动删除这个文件夹里的备份。"));
    a.hint(l, Lang.t("卸载会清除本机快照，请至少保留一份应用外的备份。"));
    a.panel(Lang.t("备份与迁移"), l, null, null);
  }

  void snapshots() {
    List<File> files = Vault.snapshots(c, "");
    LinearLayout l = a.col();
    if (files.isEmpty()) a.hint(l, Lang.t("还没有可以恢复的本机快照。"));
    for (File f : files) {
      String title =
          f.getName().startsWith("day")
              ? Lang.either("每日自动备份","Daily snapshot")
              : f.getName().startsWith("fx-before-v4-") ? FxUi.tr("启用多币种前账本","Before multi-currency")
              : f.getName().startsWith("v2-before-networks-") ? Lang.either("启用卡组织前账本","Before card networks")
              : f.getName().startsWith("library-") ? Lang.t("首次修改分类前账本")
              : f.getName().startsWith("merge-") ? Lang.t("合并分类前账本")
              : f.getName().startsWith("batch") ? Lang.t("批量删除前账本")
              : f.getName().startsWith("upgrade") ? Lang.t("升级前账本") : Lang.t("导入前账本");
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
    a.hint(l, Lang.t("点选快照可先核对余额和笔数。确认后才会替换账本。"));
    a.panel(Lang.t("本机快照"), l, null, null);
  }

  void launch(Intent i, int code) {
    try {
      a.startActivityForResult(i, code);
    } catch (Exception e) {
      a.note(Lang.t("无法打开系统文件选择器"));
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
      a.note(Lang.t("请选择系统文档"));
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
    EditText first = a.edit(create ? Lang.t("至少 8 个字符") : (code==QR_RECEIVE?Lang.either("输入对方设置的同步密码","Enter the sender’s sync password"):Lang.either("输入备份文件的密码","Enter the backup password")), "", 128);
    first.setInputType(flags);
    a.full(l, first);
    EditText second = a.edit(Lang.t("再输入一次"), "", 128);
    second.setInputType(flags);
    if (create) {
      a.space(l, 10);
      a.full(l, second);
    }
    a.hint(l,create?Lang.either("请使用不与其他账户共用的长密码，并妥善保存。忘记密码就无法解锁。","Use a long, unique password and keep it safe. Without it, you cannot unlock the encrypted data."):Lang.t("密码仅在本机验证。"));
    if (code == FOLDER) a.hint(l, Lang.t("系统会在所选位置创建专用子目录。自动备份所需的文件密钥会加密保存在本机，关闭定期备份会删除配置。"));
    TextView state = a.txt("", 13, SKY, false);
    a.space(l, 8);
    a.full(l, state);
    a.panel(
        code == QR_SEND
            ? Lang.t("设置同步码密码")
            : code == QR_RECEIVE ? Lang.t("解锁同步码") : code == FOLDER ? Lang.t("设置自动备份密码") : create ? Lang.t("加密导出") : Lang.t("解锁备份"),
        l,
        code == QR_SEND ? Lang.t("生成加密二维码") : create ? Lang.t("确认并保存") : Lang.t("解锁并核对"),
        () -> {
          if (a.saving) return;
          if (create && first.length() < 8) {
            a.note(Lang.t("密码至少 8 个字符"));
            return;
          }
          if (create && !TextUtils.equals(first.getText(), second.getText())) {
            a.note(Lang.t("两次密码不一致"));
            return;
          }
          if (first.length() == 0) return;
          char[] secret = new char[first.length()];
          first.getText().getChars(0, first.length(), secret, 0);
          Dialog current = a.sheet;
          state.setText(create ? Lang.t("正在加密，请稍候…") : Lang.t("正在验证文件，请稍候…"));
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
                        throw new IOException(Lang.t("加密后超过 60 KiB，请改用同步文件，账本未截断"));
                      return packed;
                    }
                    Vault.output(c, dest, packed);
                    try (InputStream in = c.getContentResolver().openInputStream(dest)) {
                      if (!Arrays.equals(packed, Vault.take(in, Vault.MAX_PACK)))
                        throw new IOException(Lang.t("导出文件校验失败"));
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
                  a.note(code == FOLDER ? Lang.t("已创建目录并完成首次备份") : Lang.t("已导出加密文件并校验"));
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
    long reviewedRevision;
    int step;
    JSONArray conflicts;

    Review(byte[] data, boolean restore) {
      raw = data;
      replace = restore;
      reviewedRevision = a.loaded ? Core.revision() : -1;
    }

    JSONObject command(String op) {
      return obj(
          "op", op, "reviewRevision", reviewedRevision, "replace", replace, "choices", choices, "today", Vault.date("yyyy-MM-dd"), "displayLang", Lang.en ? "en" : "zh");
    }

    void begin() {
      if (a.loaded && !a.requireVisibleAmounts()) return;
      a.work(
          () -> {
            if (reviewedRevision < 0) {
              Core.prepareRecovery();
              reviewedRevision = Core.revision();
            }
            return Core.preview(command("preview"), raw);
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
      if (a.loaded && !a.requireVisibleAmounts()) return;
      JSONObject item = conflicts.optJSONObject(step);
      boolean naming = item.optString("type").equals("分类同名");
      boolean duplicate = item.optString("type").equals("疑似重复流水");
      boolean near = item.optString("type").equals("金额待核对");
      String key = item.optString("key");
      LinearLayout l = a.col();
      a.hint(
          l,
          naming ? Lang.t("两端分别创建了同名分类。保留两边的分类和流水，选择哪一边沿用原名。") : near
              ? Lang.t("两台手机新增的流水只有金额不同。若是两次消费，可保留两笔。")
              : duplicate ? Lang.t("两台手机各新增了一笔内容完全相同的流水。") : Lang.t("两边的记录存在差异。选择要保留的版本，最后统一确认。"));
      String[] title =
          naming ? new String[] {Lang.t("本机沿用原名"), Lang.t("对方沿用原名")} : duplicate ? new String[] {Lang.t("只保留一笔"), Lang.t("两笔都保留")} : new String[] {Lang.t("使用本机版本"), Lang.t("使用对方版本")};
      for (int i = 0; i < 2; i++) {
        boolean remote = i == 1;
        a.space(l, 13);
        LinearLayout block = a.card();
        a.pad(block, 14, 13);
        a.full(block, a.txt(remote ? Lang.t("对方") : Lang.t("本机"), 13, remote ? MINT : SKY, true));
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
                Lang.t("两笔都保留"),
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
                Lang.t("上一处"),
                false,
                () -> {
                  step--;
                  conflict();
                }));
      }
      a.panel(
          Lang.t(item.optString("type")) + "  " + (step + 1) + " / " + conflicts.length(), l, null, null);
    }

    void counts(LinearLayout l, String title, JSONObject v, int color) {
      a.space(l, 13);
      LinearLayout block = a.card();
      a.pad(block, 15, 12);
      a.full(
          block,
          a.txt(
              title + "    " + Lang.accounts(v.optInt("accounts")) + " · " + Lang.entries(v.optInt("rows")),
              13,
              color,
              true));
      a.space(block, 3);
      if(v.optBoolean("historicalCny"))a.hint(block,FxUi.tr("按记账时的汇率折算为人民币，不是当前估值。","CNY at the rates recorded, not today’s estimated value."));
      if(v.optInt("unpriced")>0){int n=v.optInt("unpriced");a.hint(block,Lang.en?"Items excluded because a rate is missing: "+n:"有 "+n+" 项金额缺少汇率，未计入合计。");}
      long t = v.optLong("total");
      a.add(block, a.number(Lang.cny() + (t < 0 ? "−" : "") + money(t), 22, TEXT), W, 31);
      a.full(l, block);
    }

    void show(JSONObject report) {
      if (a.loaded && !a.requireVisibleAmounts()) return;
      LinearLayout l = a.col();
      JSONObject local = report.optJSONObject("local"), remote = report.optJSONObject("remote");
      boolean identical = report.optBoolean("identical") && a.loaded;
      if (a.loaded) counts(l, Lang.t("本机"), local, SUB);
      counts(l, Lang.t("文件"), remote, SKY);
      if (!replace && !identical) counts(l, Lang.t("合并后"), report.optJSONObject("result"), MINT);
      if (replace && report.optBoolean("restoresHidden"))
        a.hint(l, report.optBoolean("remoteHidden") ? Lang.t("恢复后将隐藏金额。") : Lang.t("恢复后将显示金额。"));
      if (identical) a.hint(l, Lang.t("账户、分类、流水与预算版本一致，无需重复导入。"));
      else {
        if (!replace
            && report.optInt("shared") == 0
            && local.optInt("accounts") > 0
            && remote.optInt("accounts") > 0) {
          a.space(l, 11);
          a.full(l, a.txt(Lang.t("两个账本没有共同账户，合并会把两边的余额相加。请确认它们对应不同的资金。"), 14, AMBER, true));
        }
        a.hint(
            l,
            Lang.t("记录变动　新增 ")
                + report.optInt("added")
                + Lang.t("　更新 ")
                + report.optInt("changed")
                + Lang.t("　删除 ")
                + report.optInt("removed"));
        JSONArray differences = report.optJSONArray("changes");
        if (!replace && differences != null && differences.length() > 0) {
          int total = report.optInt("added") + report.optInt("changed") + report.optInt("removed");
          a.label(l, total > differences.length() ? Lang.t("前 ") + differences.length() + Lang.t(" 处变动") : Lang.t("变动明细"));
          for (int i = 0; i < differences.length(); i++) {
            if (i > 0) a.divider(l);
            TextView detail = a.txt(differences.optString(i), 13, TEXT, false);
            a.pad(detail, 0, 9);
            a.full(l, detail);
          }
        }
        a.hint(l, replace ? Lang.t("恢复备份会替换这台设备上的账本。要保留两边的改动，请取消并选择「跨设备同步」。") : Lang.t("合并后，可向另一台手机出示新二维码或发送文件，再合并一次。"));
        if (a.loaded) a.hint(l, Lang.t("写入前会自动保留本机快照，可从备份页恢复。"));
      }
      a.panel(
          identical ? Lang.t("账本已一致") : replace ? Lang.t("核对恢复内容") : Lang.t("核对合并结果"),
          l,
          identical ? Lang.t("完成") : replace ? Lang.t("确认替换") : Lang.t("确认合并"),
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
                        replace ? Lang.t("账本已恢复") : Lang.t("已合并账本"),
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
            if (replace) a.confirm(Lang.t("用文件替换账本？"), Lang.t("请核对上方账户数量、流水笔数和余额。"), Lang.t("替换"), apply);
            else apply.run();
          });
    }
  }
}
