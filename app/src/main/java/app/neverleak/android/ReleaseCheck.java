package app.neverleak.android;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;

final class ReleaseCheck {
  static final String REPO = "LInoQIU/NeverLeak";
  static final String RELEASES = "https://github.com/" + REPO + "/releases";
  static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
  private static final String PART = "(0|[1-9][0-9]{0,8})";
  private static final String VERSION = "[vV]?" + PART + "\\." + PART + "\\." + PART;
  private static final Pattern TAG = Pattern.compile(VERSION);
  // GitHub tags remain stable-only. Only the locally installed build can be a preview.
  private static final Pattern INSTALLED = Pattern.compile(VERSION
      + "(?:-(?:alpha|beta|rc)\\.([1-9][0-9]{0,8}))?");

  static int comparePublishedToInstalled(String tag, String installed) {
    Matcher remote = TAG.matcher(tag), local = INSTALLED.matcher(installed);
    if (!remote.matches() || !local.matches()) throw new IllegalArgumentException();
    for (int i = 1; i <= 3; i++) {
      int order = Integer.compare(Integer.parseInt(remote.group(i)), Integer.parseInt(local.group(i)));
      if (order != 0) return order;
    }
    return local.group(4) == null ? 0 : 1;
  }

  static boolean newer(String tag, String installed) {
    return comparePublishedToInstalled(tag, installed) > 0;
  }

  static boolean due(boolean enabled, long last, long now) {
    return enabled && (last <= 0 || now < last || now - last >= 86400000L);
  }

  static final String LATEST = RELEASES + "/latest";

  private static int request(HttpURLConnection conn, String accept) throws IOException {
    conn.setInstanceFollowRedirects(false);
    conn.setConnectTimeout(5000);
    conn.setReadTimeout(6000);
    conn.setUseCaches(false);
    conn.setRequestProperty("User-Agent", "NeverLeak-Update");
    conn.setRequestProperty("Accept", accept);
    int code = conn.getResponseCode();
    if (code == 404) throw new FileNotFoundException();
    if (code == 429 || (code == 403 && ("0".equals(conn.getHeaderField("X-RateLimit-Remaining"))
        || conn.getHeaderField("Retry-After") != null))) throw new Limit();
    if (code == 403) throw new Denied();
    return code;
  }

  // Read only the destination tag. Never follow a server-supplied URL.
  static String web(HttpURLConnection conn) throws IOException {
    try {
      int code = request(conn, "text/html");
      if (code != 301 && code != 302 && code != 303 && code != 307 && code != 308)
        throw new IOException();
      String location = conn.getHeaderField("Location");
      if (location == null) throw new IOException();
      String base = RELEASES + "/tag/";
      if (location.startsWith("/")) location = "https://github.com" + location;
      if (!location.regionMatches(true, 0, base, 0, base.length())) throw new IOException();
      String tag = location.substring(base.length());
      if (!TAG.matcher(tag).matches()) throw new IOException();
      return tag;
    } finally {
      conn.disconnect();
    }
  }

  static String read(HttpURLConnection conn) throws IOException {
    try {
      int code = request(conn, "application/vnd.github+json");
      if (code != 200) throw new IOException();
      try (InputStream in = conn.getInputStream()) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        for (int n; (n = in.read(buf)) != -1;) {
          if (out.size() + n > 512 * 1024) throw new IOException();
          out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
      }
    } finally {
      conn.disconnect();
    }
  }

  static final class Denied extends IOException {}
  static final class Limit extends IOException {}
}
