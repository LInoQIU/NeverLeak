package app.neverleak.android;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class Core {
  static {
    System.loadLibrary("tide");
  }

  static final ExecutorService WORK = Executors.newSingleThreadExecutor();
  static final byte[] EMPTY = new byte[0];

  private static native byte[] call(byte[] request, byte[] body);

  static JSONObject obj(Object... pairs) {
    JSONObject j = new JSONObject();
    try {
      for (int i = 0; i < pairs.length; i += 2) j.put((String) pairs[i], pairs[i + 1]);
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
    return j;
  }

  static void put(JSONObject j, String key, Object x) {
    try {
      j.put(key, x);
    } catch (JSONException e) {
      throw new IllegalArgumentException(e);
    }
  }

  private static byte[] rpc(JSONObject j, byte[] payload) {
    byte[] result = call(j.toString().getBytes(StandardCharsets.UTF_8), payload);
    if (result == null) throw new IllegalStateException("内存不足");
    return result;
  }

  static JSONObject ask(JSONObject j, byte[] raw) throws Exception {
    return new JSONObject(new String(rpc(j, raw), StandardCharsets.UTF_8));
  }

  // Re-reading the book also invalidates pending previews. All writes hold Vault.FILES.
  private static volatile long revision;
  static long revision() { return revision; }

  private static void checkReview(JSONObject request) throws IOException {
    if (request.has("reviewRevision") && request.optLong("reviewRevision", -1) != revision)
      throw new IOException("本机账本已更新，请重新导入并核对。");
  }

  static JSONObject preview(JSONObject request, byte[] raw) throws Exception {
    synchronized (Vault.FILES) {
      checkReview(request);
      return ask(request, raw);
    }
  }

  static void load(Context c) throws Exception {
    synchronized (Vault.FILES) {
      File main = Vault.file(c), old = Vault.legacy(c);
      boolean create = !Vault.exists(main), migrate = create && Vault.exists(old);
      byte[] plain = create ? (migrate ? Vault.read(old) : EMPTY) : Vault.open(Vault.read(main));
      byte[] canonical = rpc(obj("op", "load", "fresh", create && !migrate), plain);
      revision++;
      if (create) {
        byte[] encrypted = Vault.seal(canonical);
        if (!Arrays.equals(Vault.open(encrypted), canonical)) throw new IOException("设备加密验证失败");
        if (migrate) Vault.snapshot(c, "upgrade", encrypted);
        Vault.atomic(main, encrypted);
        if (!Arrays.equals(Vault.open(Vault.read(main)), canonical))
          throw new IOException("账本迁移未完成");
        Vault.daily(c, encrypted);
      }
      // Resume cleanup if the previous process stopped after committing
      // the encrypted file but before removing the old plaintext copy.
      if (Vault.exists(old)) {
        if (!migrate) Vault.snapshot(c, "upgrade", Vault.seal(Vault.read(old)));
        new AtomicFile(old).delete();
        if (Vault.exists(old)) throw new IOException("旧版文件清理未完成，请重试");
      }
    }
    if (Vault.exists(Vault.schedule(c))) {
      try {
        Vault.scheduleJob(c);
      } catch (Exception ignored) {
        Vault.prefs(c).edit().putBoolean("autoError", true).apply();
      }
      new Thread(() -> Vault.auto(c, false), "IslandCatchUp").start();
    }
  }

  static void prepareRecovery() {
    synchronized (Vault.FILES) {
      rpc(obj("op", "load", "fresh", true), EMPTY);
      revision++;
    }
  }

  static void recover(Context c, JSONObject req, byte[] raw) throws Exception {
    synchronized (Vault.FILES) {
      checkReview(req);
      try {
        byte[] canonical = rpc(req, raw);
        byte[] encrypted = Vault.seal(canonical);
        if (!Arrays.equals(canonical, Vault.open(encrypted))) throw new IOException("恢复校验未通过");
        if (Vault.exists(Vault.file(c))) {
          File quarantine =
              new File(c.getFilesDir(), "failed-" + System.currentTimeMillis() + ".tide");
          Vault.atomic(quarantine, Vault.read(Vault.file(c)));
        }
        Vault.atomic(Vault.file(c), encrypted);
        rpc(obj("op", "commit"), EMPTY);
        revision++;
        Vault.daily(c, encrypted);
      } catch (Exception failure) {
        rpc(obj("op", "abort"), EMPTY);
        throw failure;
      }
    }
  }

  static void save(Context c, JSONObject event, byte[] body) throws Exception {
    synchronized (Vault.FILES) {
      checkReview(event);
      put(event, "today", Vault.date("yyyy-MM-dd"));
      put(event, "stamp", System.currentTimeMillis());
      try {
        byte[] canonical = rpc(event, body);
        byte[] encrypted = Vault.seal(canonical);
        String op = event.optString("op");
        // Preserve the last readable v2 ciphertext before the first v3 commit, including incoming merges.
        // If snapshot creation fails the existing catch aborts the staged change; the old file stays untouched.
        {
          JSONObject versions=ask(obj("op","formatTransition"), EMPTY);
          if(versions.getInt("live")<5 && versions.getInt("next")>=5 && Vault.exists(Vault.file(c)))
            Vault.snapshot(c,"plans-before-v5",Vault.read(Vault.file(c)));
          if(versions.optInt("live")<4 && versions.optInt("next")==4 && Vault.exists(Vault.file(c)))
            Vault.snapshot(c,"fx-before-v4",Vault.read(Vault.file(c)));
          if(versions.optInt("live")==2 && versions.optInt("next")==3 && Vault.exists(Vault.file(c)))
            Vault.snapshot(c,"v2-before-networks",Vault.read(Vault.file(c)));
        }
        if (op.startsWith("category") && Vault.snapshots(c,"library-").isEmpty())
          Vault.snapshot(c, "library", Vault.read(Vault.file(c)));
        if ("categoryMerge".equals(op))
          Vault.snapshot(c, "merge", Vault.read(Vault.file(c)));
        if ("batchDelete".equals(event.optString("op")))
          Vault.snapshot(c, "batch", Vault.read(Vault.file(c)));
        if ("apply".equals(event.optString("op")))
          Vault.snapshot(c, "before", Vault.read(Vault.file(c)));
        Vault.atomic(Vault.file(c), encrypted);
        rpc(obj("op", "commit"), EMPTY);
        revision++;
        Vault.daily(c, encrypted);
      } catch (Exception e) {
        rpc(obj("op", "abort"), EMPTY);
        throw e;
      }
    }
  }
}
