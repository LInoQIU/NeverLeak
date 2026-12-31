package app.neverleak.android;
import java.io.*;
import java.net.*;

public class ReleaseTest {
  static int count;
  static void check(boolean ok) {
    if (!ok) throw new AssertionError(count);
    count++;
  }
  static class Stub extends HttpURLConnection {
    int code, size;
    String location, remaining;
    public String getHeaderField(String name) {
      if (name.equals("Location")) return location;
      if (name.equals("X-RateLimit-Remaining")) return remaining;
      return null;
    }
    boolean closed;
    Stub(int code, int size) throws Exception {
      super(new URL(ReleaseCheck.API));
      this.code = code;
      this.size = size;
    }
    public int getResponseCode() { return code; }
    public InputStream getInputStream() { return new ByteArrayInputStream(new byte[size]); }
    public void connect() {}
    public void disconnect() { closed = true; }
    public boolean usingProxy() { return false; }
  }
  public static void main(String[] args) throws Exception {
    check(!ReleaseCheck.newer("v1.1.1", "1.1.2"));
    check(ReleaseCheck.newer("v1.1.2", "1.1.1"));
    check(ReleaseCheck.newer("v1.1.1", "1.1.0"));
    check(!ReleaseCheck.newer("v1.1.1", "1.1.1"));
    check(ReleaseCheck.newer("v1.1.0", "1.0.2"));
    check(ReleaseCheck.newer("v1.1.0", "1.0.3"));
    check(!ReleaseCheck.newer("v1.1.0", "1.1.0"));
    for(String v : new String[]{"v1.0.2","1.0.10","V1.10.0","2.0.0"})
      check(ReleaseCheck.newer(v,"1.0.1"));
    check(!ReleaseCheck.newer("v1.0.1","1.0.1"));
    check(!ReleaseCheck.newer("v1.2.9","1.10.0"));
    for(String v : new String[]{"v1.0.3-beta","v2.0.0/extra","1.0.001","1.2","", "v99999999999.0.0"}) {
      try { ReleaseCheck.newer(v,"1.0.0"); throw new AssertionError(v); }
      catch(IllegalArgumentException ok) { count++; }
    }
    for (String preview : new String[]{"2.0.0-alpha.5", "2.0.0-beta.2", "2.0.0-rc.1"}) {
      check(ReleaseCheck.comparePublishedToInstalled("v2.0.0", preview) > 0);
      check(ReleaseCheck.comparePublishedToInstalled("v2.0.1", preview) > 0);
      check(ReleaseCheck.comparePublishedToInstalled("v1.1.1", preview) < 0);
    }
    check(ReleaseCheck.comparePublishedToInstalled("v2.0.0", "2.0.0") == 0);
    check(ReleaseCheck.comparePublishedToInstalled("v2.0.0", "2.0.1") < 0);
    check(ReleaseCheck.comparePublishedToInstalled("v2.10.0", "2.9.0-rc.1") > 0);
    for (String tag : new String[]{"v2.0.0-rc.1", "v2.0.0-beta.2", "v2.0.0/foo"}) {
      try { ReleaseCheck.comparePublishedToInstalled(tag, "2.0.0-rc.1"); throw new AssertionError(tag); }
      catch (IllegalArgumentException ok) { count++; }
    }
    for (String bad : new String[]{"2.0.0-preview.1", "2.0.0-rc", "2.0.0-rc.01", "2.0.0-rc.1/next"}) {
      try { ReleaseCheck.comparePublishedToInstalled("v2.0.0", bad); throw new AssertionError(bad); }
      catch (IllegalArgumentException ok) { count++; }
    }
    check(!ReleaseCheck.due(false,0,100));
    check(ReleaseCheck.due(true,0,100));
    check(!ReleaseCheck.due(true,100,86400099));
    check(ReleaseCheck.due(true,100,86400100));
    check(ReleaseCheck.due(true,100,50));
    for(int code : new int[]{200,302,403,404,429,500}) {
      Stub stub = new Stub(code,code == 200 ? 524289 : 0);
      try { ReleaseCheck.read(stub); throw new AssertionError(); }
      catch(IOException expected) {
        check(stub.closed && !stub.getInstanceFollowRedirects());
        check((expected instanceof ReleaseCheck.Limit) == (code==429));
        check((expected instanceof ReleaseCheck.Denied) == (code==403));
        check((expected instanceof FileNotFoundException) == (code==404));
      }
    }
    Stub stub = new Stub(200,64);
    check(ReleaseCheck.read(stub).length()==64 && stub.closed);
    Stub limited = new Stub(403,0);
    limited.remaining = "0";
    try { ReleaseCheck.read(limited); throw new AssertionError(); }
    catch(ReleaseCheck.Limit expected){check(limited.closed);}
    for(String location : new String[]{ReleaseCheck.RELEASES+"/tag/v1.0.0",
        "/LInoQIU/NeverLeak/releases/tag/v1.0.0"}) {
      Stub redirect = new Stub(302,0);
      redirect.location = location;
      check(ReleaseCheck.web(redirect).equals("v1.0.0"));
      check(redirect.closed && !redirect.getInstanceFollowRedirects());
    }
    for(String location : new String[]{null, "https://example.com/releases/tag/v2.0.0",
        "/other/NeverLeak/releases/tag/v2.0.0",ReleaseCheck.RELEASES+"/tag/v2.0.0-beta",
        ReleaseCheck.RELEASES+"/tag/v2.0.0?x",ReleaseCheck.RELEASES+"/tag/v2.0.0/extra"}) {
      Stub redirect = new Stub(302,0);
      redirect.location = location;
      try { ReleaseCheck.web(redirect); throw new AssertionError(); }
      catch(IOException expected){ check(redirect.closed); }
    }
    System.out.println(count+" checks passed");
  }
}
