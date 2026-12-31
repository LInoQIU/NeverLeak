package app.neverleak.android;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Uses two unique synthetic file roots, never actual user contents.
 * Runner: -e suite data54 -e disposable53 yes in the identified disposable QA AVD. */
final class Build54DataCases {
  private static char[] pw(){return "Only-synthetic-b54-check".toCharArray();}
  interface Op {void call()throws Exception;}
  static void ok(boolean b,String message){if(!b)throw new AssertionError(message);}
  static void fails(Op op,String message)throws Exception{
    try{op.call();}catch(Exception expected){return;}throw new AssertionError(message);
  }
  static final class BookDir extends ContextWrapper {
    private final File root;
    BookDir(Context base,String tag)throws IOException{
      super(base);root=new File(base.getCacheDir(),"b54-synthetic-"+tag+"-"+UUID.randomUUID());
      if(!root.mkdir())throw new IOException("no synthetic scratch");
    }
    @Override public File getFilesDir(){return root;}
    @Override public SharedPreferences getSharedPreferences(String name,int mode){return getBaseContext().getSharedPreferences(root.getName()+"-"+name,mode);}
  }
  static byte[] image(BookDir c)throws Exception{return Vault.open(Vault.read(Vault.file(c)));}
  static JSONObject view()throws Exception{return Core.ask(Core.obj("op","view","month","2024-03","today","2024-03-31"),Core.EMPTY);}
  static int version(byte[] b)throws Exception{return new JSONObject(new String(b,StandardCharsets.UTF_8)).getInt("version");}
  static byte[] asset(Build50Smoke t,String name)throws IOException{try(InputStream in=t.getContext().getAssets().open("build54/"+name)){return Vault.take(in,8192);}}
  static void run(Build50Smoke t)throws Exception {
    String f=Build.FINGERPRINT.toLowerCase(Locale.ROOT),m=Build.MODEL.toLowerCase(Locale.ROOT);
    ok(t.disposable53 && (f.contains("generic")||m.contains("sdk")) && "app.neverleak.android.alpha".equals(t.getTargetContext().getPackageName()),"synthetic AVD required");
    t.ui(()->{ok(t.a.byId.isEmpty() && t.a.data.optLong("rowCount",-1)==0,"refusing non-empty target");});
    byte[] old=asset(t,"b44-v2-synthetic.json"),legacyBackup=asset(t,"b44-synthetic.island");
    Context base=t.getTargetContext();BookDir local=new BookDir(base,"local"),peer=new BookDir(base,"peer");
    Future<?> test=Core.WORK.submit(()->{
      try{synchronized(Vault.FILES){
        ok(Arrays.equals(old,Vault.importFile(legacyBackup,pw())),"real 44 portable backup import");
        fails(()->Vault.importFile(legacyBackup,"wrong synthetic password".toCharArray()),"wrong secret");
        fails(()->Vault.importFile(Arrays.copyOf(legacyBackup,legacyBackup.length-1),pw()),"truncated backup");
        byte[] cipher=Vault.seal(old);Vault.atomic(Vault.file(local),cipher);
        Core.load(local);ok(Arrays.equals(cipher,Vault.read(Vault.file(local))),"read-only first launch rewrote file");
        ok(view().getLong("total")==135811 && view().getLong("rowCount")==3 && version(image(local))==2,"44 baseline");
        // An OS crash after a partially written temporary file is modeled with a short *.new and a
        // fresh AtomicFile reader; on API36 the previous committed base must remain authoritative.
        AtomicFile af=new AtomicFile(Vault.file(local));
        try(FileOutputStream pending=af.startWrite()){pending.write(cipher,0,17);pending.getFD().sync();}
        ok(Arrays.equals(Vault.read(Vault.file(local)),cipher),"interrupted write replaced old file");
        FileOutputStream aborted=af.startWrite();aborted.write(42);af.failWrite(aborted);
        ok(Arrays.equals(Vault.read(Vault.file(local)),cipher),"failed write replaced old file");
        String cat=new JSONObject(new String(old,StandardCharsets.UTF_8)).getJSONObject("entries").getJSONObject("r/food").getJSONObject("data").getJSONObject("R").getString("cat");
        JSONObject q=Core.obj("op","planSave","kind","subscription","id","p54","a","bank","name","Synthetic","cat",cat,"first","2024-03-06","unit","month","every",1,"count",0,"amount","2.00","auto",false);
        File block=Vault.dir(local);ok(block.createNewFile(),"expected fresh synthetic test path");
        fails(()->Core.save(local,q,Core.EMPTY),"initial v5 write proceeded without fallback snapshot");
        ok(Arrays.equals(cipher,Vault.read(Vault.file(local))) && Core.ask(Core.obj("op","formatTransition"),Core.EMPTY).getInt("next")==2,"failed snapshot didn't roll back");
        if(!block.delete())throw new IOException("cannot remove private synthetic obstruction");
        Core.save(local,q,Core.EMPTY);
        List<File> snapshots=Vault.snapshots(local,"plans-before-v5-");
        ok(snapshots.size()==1 && Arrays.equals(Vault.read(snapshots.get(0)),cipher),"did not preserve exact original ciphertext");
        byte[] next=image(local);ok(version(next)==5 && view().getLong("exp")==1234,"migration changes");
        Core.load(local);ok(Arrays.equals(image(local),next),"v5 re-open");
        // A second isolated logical ledger uses a separately generated transport backup; physical
        // devices and cross-provider camera/network paths are not represented by these contexts.
        Vault.atomic(Vault.file(peer),Vault.seal(old));Core.load(peer);
        Core.save(peer,Core.obj("op","row","id","remote54","a","wallet","kind","out","cat",cat,"amount","3.21","day","2024-03-06","note","synthetic remote"),Core.EMPTY);
        byte[] sender=image(peer),received=Vault.importFile(Vault.portableFile(sender,pw()),pw());
        Core.load(local);Core.ask(Core.obj("op","preview","today","2024-03-31"),received);
        ok(Arrays.equals(next,image(local)),"preview persisted unexpected changes");
        Core.save(local,Core.obj("op","apply","replace",false),received);
        ok(view().getLong("exp")==1555 && view().getLong("rowCount")==4 && version(image(local))==5,"sync merged wrong totals");
        byte[] merged=image(local);Core.save(local,Core.obj("op","apply","replace",false),received);
        ok(Arrays.equals(merged,image(local)),"duplicate replay changed data");
        Core.save(local,Core.obj("op","apply","replace",true),Vault.importFile(legacyBackup,pw()));
        ok(view().getLong("rowCount")==3 && view().getLong("exp")==1234 && view().getLong("total")==135811,"restore did not replace");
        boolean retained=false;for(File snap:Vault.snapshots(local,"before-"))if(Arrays.equals(Vault.open(Vault.read(snap)),merged))retained=true;
        ok(retained,"lost pre-restore ledger");
        // Deliberate restore can advance lineage; compare content facts, not old-format raw bytes.
      }}catch(Exception x){throw new IllegalStateException(x);}finally{
        try{Core.load(base);}catch(Exception x){throw new IllegalStateException(x);}
      }
    });
    test.get(90,TimeUnit.SECONDS);
  }
}
