package app.neverleak.android;

import static app.neverleak.android.Core.*;
import android.content.Context;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

// Device-only preferences keyed by stable IDs. Never part of a ledger or a sync payload.
final class LocalProfile {
  private final JSONObject settings;
  final boolean readable;

  LocalProfile(JSONObject data) {
    readable = data != null;
    settings = readable ? data : obj();
  }

  private static File file(Context c) {
    return new File(c.getNoBackupFilesDir(), "account-settings.bin");
  }

  static LocalProfile load(Context c) {
    File f = file(c);
    try {
      if (!Vault.exists(f)) return new LocalProfile(obj());
      return new LocalProfile(new JSONObject(new String(Vault.open(Vault.read(f)), StandardCharsets.UTF_8)));
    } catch (Exception failed) {
      return new LocalProfile(null);
    }
  }

  void write(Context c) throws Exception {
    Vault.atomic(file(c), Vault.seal(settings.toString().getBytes(StandardCharsets.UTF_8)));
  }

  JSONObject account(String id) {
    JSONObject item = settings.optJSONObject("a/" + id);
    return item == null ? obj() : item;
  }

  private boolean flag(String id, String key) {
    JSONObject item = settings.optJSONObject("a/" + id);
    return item != null && item.optBoolean(key);
  }

  boolean archived(String id) { return flag(id, "archived"); }
  boolean pinned(String id) { return flag(id, "pin"); }
  String payment() { return settings.optString("payment"); }

  private JSONObject copy() {
    JSONObject target = obj();
    Iterator<String> it = settings.keys();
    while (it.hasNext()) {
      String key = it.next();
      put(target, key, settings.opt(key));
    }
    return target;
  }

  LocalProfile change(String id, JSONObject item, boolean pay) {
    JSONObject target = copy();
    put(target, "a/" + id, item);
    if (pay || payment().equals(id)) put(target, "payment", pay ? id : "");
    return new LocalProfile(target);
  }

  JSONArray recent(String type) {
    JSONArray items = settings.optJSONArray(type);
    return items == null ? new JSONArray() : items;
  }

  LocalProfile remember(String type, String cat) {
    JSONArray old = recent(type), next = new JSONArray().put(cat);
    for (int i = 0; i < old.length() && next.length() < 5; i++)
      if (!cat.equals(old.optString(i))) next.put(old.optString(i));
    JSONObject target = copy();
    put(target, type, next);
    return new LocalProfile(target);
  }

}
