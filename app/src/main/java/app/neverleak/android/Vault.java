package app.neverleak.android;

import android.app.job.*;
import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.security.keystore.*;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;

final class Vault {
  static final int MAX = 48 * 1024 * 1024, MAX_PACK = MAX + 512 * 1024;
  static final byte[] EXPORT = "TIDE2EX1".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] LOCAL = "TIDE2DB1".getBytes(StandardCharsets.US_ASCII);
  private static final String ALIAS = "app.neverleak.android.v2";
  static final Object FILES = new Object();
  static final SecureRandom RNG = new SecureRandom();
  static final int JOB = 2734;

  static File file(Context c) {
    return new File(c.getFilesDir(), "book.tide");
  }

  static File legacy(Context c) {
    return new File(c.getFilesDir(), "island-v1.json");
  }

  static File schedule(Context c) {
    return new File(c.getFilesDir(), "auto.conf");
  }

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("local", 0);
  }

  static boolean exists(File f) {
    return f.exists() || new File(f.getPath() + ".bak").exists();
  }

  static byte[] read(File file) throws IOException {
    try (InputStream in = new AtomicFile(file).openRead()) {
      return take(in, MAX_PACK);
    }
  }

  static byte[] take(InputStream in, int max) throws IOException {
    if (in == null) throw new IOException("无法打开文件");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    int n;
    byte[] tmp = new byte[16384];
    while ((n = in.read(tmp)) >= 0) {
      if (n > max - out.size()) throw new IOException("文件超出容量限制");
      out.write(tmp, 0, n);
    }
    return out.toByteArray();
  }

  static void atomic(File f, byte[] bytes) throws IOException {
    AtomicFile file = new AtomicFile(f);
    FileOutputStream out = file.startWrite();
    try {
      out.write(bytes);
      out.getFD().sync();
      file.finishWrite(out);
    } catch (IOException | RuntimeException e) {
      file.failWrite(out);
      throw e;
    }
    if (!Arrays.equals(bytes, read(f))) throw new IOException("写入校验失败，请检查存储空间");
  }

  private static SecretKey wrapKey() throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
    KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
    g.init(
        new KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build());
    return g.generateKey();
  }

  static byte[] rand(int n) {
    byte[] r = new byte[n];
    RNG.nextBytes(r);
    return r;
  }

  private static byte[] join(byte[]... pieces) {
    int len = 0;
    for (byte[] b : pieces) len += b.length;
    byte[] out = new byte[len];
    int off = 0;
    for (byte[] b : pieces) {
      System.arraycopy(b, 0, out, off, b.length);
      off += b.length;
    }
    return out;
  }

  static byte[] derive(char[] password, byte[] salt) throws GeneralSecurityException {
    PBEKeySpec spec = new PBEKeySpec(password, salt, 600000, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
    } finally {
      spec.clearPassword();
      Arrays.fill(password, '\0');
    }
  }

  private static byte[] compress(byte[] plain) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (GZIPOutputStream g = new GZIPOutputStream(out)) {
      g.write(plain);
    }
    return out.toByteArray();
  }

  static boolean portable(byte[] file) {
    return file.length >= 52 && Arrays.equals(EXPORT, Arrays.copyOf(file, 8));
  }

  // A fresh content key for each local file keeps large I/O outside the Keystore IPC path.
  static byte[] seal(byte[] data) throws Exception {
    byte[] raw = rand(32);
    try {
      Cipher wrap = Cipher.getInstance("AES/GCM/NoPadding");
      wrap.init(Cipher.ENCRYPT_MODE, wrapKey());
      wrap.updateAAD(LOCAL);
      byte[] header = join(LOCAL, wrap.getIV(), wrap.doFinal(raw));
      if (header.length != 68) throw new GeneralSecurityException("设备加密参数不兼容");
      return pack(header, raw, data);
    } finally {
      Arrays.fill(raw, (byte) 0);
    }
  }

  private static byte[] pack(byte[] header, byte[] key, byte[] data) throws Exception {
    Cipher body = Cipher.getInstance("AES/GCM/NoPadding");
    byte[] iv = rand(12);
    body.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
    body.updateAAD(header);
    return join(header, iv, body.doFinal(compress(data)));
  }

  static byte[] open(byte[] bytes) throws Exception {
    if (bytes.length < 96 || !Arrays.equals(LOCAL, Arrays.copyOf(bytes, 8)))
      throw new IOException("本地账本格式有误");
    Cipher wrap = Cipher.getInstance("AES/GCM/NoPadding");
    wrap.init(Cipher.DECRYPT_MODE, wrapKey(), new GCMParameterSpec(128, bytes, 8, 12));
    wrap.updateAAD(LOCAL);
    return unpack(bytes, 68, wrap.doFinal(bytes, 20, 48));
  }

  private static byte[] unpack(byte[] file, int offset, byte[] key) throws Exception {
    try {
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(
          Cipher.DECRYPT_MODE,
          new SecretKeySpec(key, "AES"),
          new GCMParameterSpec(128, file, offset, 12));
      c.updateAAD(file, 0, offset);
      byte[] raw = c.doFinal(file, offset + 12, file.length - offset - 12);
      try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(raw))) {
        return take(in, MAX);
      }
    } finally {
      Arrays.fill(key, (byte) 0);
    }
  }

  static byte[] portableFile(byte[] data, char[] password) throws Exception {
    byte[] salt = rand(16), key = derive(password, salt);
    try {
      return pack(join(EXPORT, salt), key, data);
    } finally {
      Arrays.fill(key, (byte) 0);
    }
  }

  static byte[] importFile(byte[] file, char[] password) throws Exception {
    if (!portable(file)) throw new IOException("请选择NeverLeak 或旧版加密备份");
    try {
      return unpack(file, 24, derive(password, Arrays.copyOfRange(file, 8, 24)));
    } catch (GeneralSecurityException e) {
      throw new IOException("密码不正确，或备份文件损坏");
    }
  }

  static String date(String fmt) {
    return new SimpleDateFormat(fmt, Locale.ROOT).format(new Date());
  }

  static File dir(Context c) {
    return new File(c.getFilesDir(), "snapshots");
  }

  static List<File> snapshots(Context c, String prefix) {
    File[] all = dir(c).listFiles((f, n) -> n.startsWith(prefix) && n.endsWith(".tide"));
    List<File> list = all == null ? new ArrayList<>() : Arrays.asList(all);
    Collections.sort(list, (x, y) -> Long.compare(y.lastModified(), x.lastModified()));
    return list;
  }

  static void snapshot(Context c, String prefix, byte[] encrypted) throws Exception {
    File root = dir(c);
    if (!root.isDirectory() && !root.mkdirs()) throw new IOException("无法创建本地备份目录");
    boolean daily = prefix.equals("day");
    File f =
        new File(root, prefix + "-" + date(daily ? "yyyyMMdd" : "yyyyMMdd-HHmmss-SSS") + ".tide");
    atomic(f, encrypted);
    List<File> files = snapshots(c, prefix + "-");
    for (int i = daily ? 7 : 3; i < files.size(); i++)
      if (!f.equals(files.get(i))) files.get(i).delete();
  }

  static void daily(Context c, byte[] encrypted) {
    try {
      snapshot(c, "day", encrypted);
      prefs(c).edit().remove("dailyError").apply();
    } catch (Exception e) {
      prefs(c).edit().putBoolean("dailyError", true).apply();
    }
  }

  static void output(Context c, Uri uri, byte[] data) throws Exception {
    if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("请选择文档目录");
    try (OutputStream out = c.getContentResolver().openOutputStream(uri, "wt")) {
      if (out == null) throw new IOException("无法写入备份");
      out.write(data);
    }
  }

  // The only persistent SAF permission this app requests is for the active
  // auto-backup tree. One-off document access uses transient grants.
  static void releaseTrees(Context c, Uri keep) {
    ContentResolver resolver = c.getContentResolver();
    for (UriPermission grant : resolver.getPersistedUriPermissions()) {
      Uri tree = grant.getUri();
      if (!DocumentsContract.isTreeUri(tree) || tree.equals(keep)) continue;
      int flags =
          (grant.isReadPermission() ? Intent.FLAG_GRANT_READ_URI_PERMISSION : 0)
              | (grant.isWritePermission() ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0);
      try {
        resolver.releasePersistableUriPermission(tree, flags);
      } catch (SecurityException ignored) {
      }
    }
  }

  static void setup(Context c, Uri tree, char[] password) throws Exception {
    synchronized (FILES) {
      ContentResolver resolver = c.getContentResolver();
      boolean already = false, done = false;
      for (UriPermission grant : resolver.getPersistedUriPermissions())
        if (grant.getUri().equals(tree)) already = true;
      final int flags =
          Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
      resolver.takePersistableUriPermission(tree, flags);
      try {
        Uri parent =
            DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree));
        Uri folder =
            DocumentsContract.createDocument(
                resolver,
                parent,
                DocumentsContract.Document.MIME_TYPE_DIR,
                "NeverLeak-" + date("yyyyMMdd-HHmmss"));
        if (folder == null) throw new IOException("无法创建文件夹");
        byte[] salt = rand(16), key = derive(password, salt);
        byte[] config = join(salt, key, folder.toString().getBytes(StandardCharsets.UTF_8));
        Arrays.fill(key, (byte) 0);
        try {
          byte[] secret = seal(config);
          exportAuto(c, config);
          scheduleJob(c);
          atomic(schedule(c), secret);
          done = true;
          markBackup(c);
          releaseTrees(c, tree);
        } finally {
          Arrays.fill(config, (byte) 0);
        }
      } finally {
        if (!done) {
          if (!already)
            try {
              resolver.releasePersistableUriPermission(tree, flags);
            } catch (SecurityException ignored) {
            }
          if (!exists(schedule(c))) c.getSystemService(JobScheduler.class).cancel(JOB);
        }
      }
    }
  }

  static void scheduleJob(Context c) throws Exception {
    JobScheduler js = c.getSystemService(JobScheduler.class);
    if (js.getPendingJob(JOB) == null
        && js.schedule(
                new JobInfo.Builder(JOB, new ComponentName(c, BackupJob.class))
                    .setPersisted(true)
                    .setPeriodic(24L * 3600000)
                    .build())
            != JobScheduler.RESULT_SUCCESS) throw new IOException("无法安排定期任务，请检查系统设置");
  }

  static void stopAuto(Context c) {
    synchronized (FILES) {
      new AtomicFile(schedule(c)).delete();
      c.getSystemService(JobScheduler.class).cancel(JOB);
      releaseTrees(c, null);
      prefs(c).edit().remove("last").remove("autoError").apply();
    }
  }

  private static void exportAuto(Context c, byte[] config) throws Exception {
    Uri parent = Uri.parse(new String(config, 48, config.length - 48, StandardCharsets.UTF_8));
    byte[] key = Arrays.copyOfRange(config, 16, 48);
    try {
      byte[] file = pack(join(EXPORT, Arrays.copyOf(config, 16)), key, open(read(file(c))));
      Uri doc =
          DocumentsContract.createDocument(
              c.getContentResolver(),
              parent,
              "application/octet-stream",
              "NeverLeak-" + date("yyyyMMdd-HHmmss") + ".island");
      if (doc == null) throw new IOException("无法创建备份文件");
      output(c, doc, file);
      try (InputStream in = c.getContentResolver().openInputStream(doc)) {
        if (!Arrays.equals(take(in, MAX_PACK), file)) throw new IOException("备份读回失败");
      }
    } finally {
      Arrays.fill(key, (byte) 0);
    }
  }

  static void markBackup(Context c) {
    prefs(c).edit().putLong("last", System.currentTimeMillis()).remove("autoError").apply();
  }

  static boolean auto(Context c, boolean force) {
    synchronized (FILES) {
      if (!exists(schedule(c))) return true;
      try {
        long last = prefs(c).getLong("last", 0);
        long elapsed = System.currentTimeMillis() - last;
        if (!force && elapsed >= 0 && (file(c).lastModified() <= last || elapsed < 22L * 3600000))
          return true;
        byte[] config = open(read(schedule(c)));
        try {
          exportAuto(c, config);
          markBackup(c);
        } finally {
          Arrays.fill(config, (byte) 0);
        }
        return true;
      } catch (Exception e) {
        prefs(c).edit().putBoolean("autoError", true).apply();
        return false;
      }
    }
  }
}
