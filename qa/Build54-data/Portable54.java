package app.neverleak.android;
import java.nio.file.*;
import java.util.*;
import java.io.*;
public final class Portable54 {
  static void check(boolean b){if(!b)throw new AssertionError();}
  static char[] pass(){return "Only-synthetic-b54-check".toCharArray();}
  static void reject(byte[] raw,char[] p)throws Exception{try{Vault.importFile(raw,p);throw new AssertionError("Invalid backup accepted");}catch(IOException correct){}}
  public static void main(String[] argv)throws Exception{
    Path dir=Paths.get(argv[1]);byte[] orig=Files.readAllBytes(dir.resolve("b44-v2-synthetic.json"));
    Path backup=dir.resolve("b44-synthetic.island");
    if("generate".equals(argv[0])){byte[] old=Vault.portableFile(orig,pass());check(Arrays.equals(orig,Vault.importFile(old,pass())));Files.write(backup,old);System.out.println("Build44 portable synthetic backup generated and verified: "+old.length+" bytes");return;}
    byte[] source=Files.readAllBytes(backup);check(Vault.portable(source));check(Arrays.equals(Vault.importFile(source,pass()),orig));
    byte[] portable=Vault.portableFile(orig,pass());check(Arrays.equals(orig,Vault.importFile(portable,pass())));
    reject(portable,"wrong synthetic password".toCharArray());
    for (int n:new int[]{0,7,24,portable.length-1})reject(Arrays.copyOf(portable,n),pass());
    ByteArrayInputStream in=new ByteArrayInputStream(new byte[4]);try{Vault.take(in,3);throw new AssertionError("size excess accepted");}catch(IOException correct){}
    System.out.println("PASS production portable backup Build44->candidate, current roundtrip, wrong secret, four truncation cases, size guard");
  }
}
