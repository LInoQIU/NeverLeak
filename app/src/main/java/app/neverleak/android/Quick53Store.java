package app.neverleak.android;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import static app.neverleak.android.Core.*;

/** Local, authenticated, atomic file. Templates are not part of ledger export/backup/sync. */
final class Quick53Store {
  static final int LIMIT=48, MAX_BYTES=128*1024;
  static File file(Context c){return new File(c.getNoBackupFilesDir(),"quick-templates-53.bin");}
  static String read(Context c)throws Exception {
    synchronized(Vault.FILES){
      File f=file(c);if(!Vault.exists(f))return "[]";
      // AtomicFile.read may restore its backup. Apply a bound to both ciphertext and plaintext.
      if(f.length()>MAX_BYTES+4096)throw new IOException("模板文件超出范围");
      byte[] sealed=Vault.read(f);
      if(sealed.length>MAX_BYTES+4096)throw new IOException("模板文件超出范围");
      byte[] bytes=Vault.open(sealed);if(bytes.length>MAX_BYTES)throw new IOException("模板文件超出范围");
      JSONObject doc=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
      if(doc.getInt("format")!=1)throw new IOException("暂不支持此模板版本");
      JSONArray rows=doc.getJSONArray("templates");validate(rows);return rows.toString();
    }
  }
  static void write(Context c,String seen,JSONArray next)throws Exception{
    synchronized(Vault.FILES){
      if(!seen.equals(read(c)))throw new IOException("模板已改变，请重新打开后再试");
      validate(next);byte[] bytes=obj("format",1,"templates",next).toString().getBytes(StandardCharsets.UTF_8);
      if(bytes.length>MAX_BYTES)throw new IOException("模板文件超出范围");
      byte[] encrypted=Vault.seal(bytes);
      if(!Arrays.equals(bytes,Vault.open(encrypted)))throw new IOException("模板加密验证失败");
      Vault.atomic(file(c),encrypted);
    }
  }
  static void validate(JSONArray rows)throws Exception {
    if(rows.length()>LIMIT)throw new IllegalArgumentException("模板数量过多");
    Set<String> seen=new HashSet<>();
    for(int i=0;i<rows.length();i++){
      JSONObject x=rows.getJSONObject(i);String id=x.getString("id"),kind=x.getString("kind");
      if(!id.matches("[a-z0-9]{1,40}") || !seen.add(id) || !(kind.equals("out")||kind.equals("in")) ||
          x.getString("name").trim().isEmpty() || x.getString("name").length()>50 ||
          !x.getString("a").matches("[a-z0-9]{1,40}") || !FxCurrency.known(x.getString("currency")) ||
          x.getString("cat").isEmpty() || x.getString("cat").length()>180 ||
          x.getString("amount").length()>18 || x.optString("note").length()>100 || x.optString("icon").length()>45)
        throw new IllegalArgumentException("无效的模板设置");
    }
  }
  private Quick53Store(){}
}
