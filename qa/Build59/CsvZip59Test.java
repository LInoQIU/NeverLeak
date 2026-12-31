package app.neverleak.android;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.lingala.zip4j.io.inputstream.ZipInputStream;

public final class CsvZip59Test {
  public static void main(String[] args) throws Exception {
    char[] password="test-zip-59".toCharArray();
    byte[] page="sample,12.34,备注\r\n".getBytes(StandardCharsets.UTF_8);
    ByteArrayOutputStream destination=new ByteArrayOutputStream();
    int count=CsvZip.write(destination,password,out->{
      for(int i=0;i<6000;i++)out.write(page);
      return 6000;
    });
    if(count!=6000)throw new AssertionError();
    try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(destination.toByteArray()),password)){
      if(!zip.getNextEntry().isEncrypted())throw new AssertionError();
      byte[] decoded=zip.readAllBytes();
      if(decoded.length!=page.length*count)throw new AssertionError();
      for(int i=0;i<decoded.length;i++)if(decoded[i]!=page[i%page.length])throw new AssertionError();
    }
    destination.reset();
    try{
      CsvZip.write(destination,password,out->{out.write(page);throw new IOException("cancelled");});
      throw new AssertionError("Cancelled job succeeded");
    }catch(IOException expected){if(!"cancelled".equals(expected.getMessage()))throw expected;}
    if(new String(destination.toByteArray(),StandardCharsets.ISO_8859_1).contains("PK"+(char)5+(char)6))
      throw new AssertionError("Cancelled job finalized its archive");
    destination.reset();
    try{
      CsvZip.write(destination,null,out->1);
      throw new AssertionError("Missing password accepted");
    }catch(IOException expected){if(destination.size()!=0)throw new AssertionError();}
    Arrays.fill(password,(char)0);
    System.out.println("PASS ZIP: 6000 rows, interrupted stream, no-password refusal");
  }
}
