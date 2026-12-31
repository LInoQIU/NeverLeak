package app.neverleak.android;

import java.io.IOException;
import java.io.OutputStream;
import net.lingala.zip4j.io.outputstream.ZipOutputStream;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.AesKeyStrength;
import net.lingala.zip4j.model.enums.AesVersion;
import net.lingala.zip4j.model.enums.EncryptionMethod;

/** The archive directory is public. Never put account names, dates or filters in it. */
final class CsvZip {
  private CsvZip() {}

  interface Rows {
    int writeTo(ZipOutputStream destination) throws Exception;
  }

  static int write(OutputStream destination, char[] password, Rows rows) throws Exception {
    if (password == null || password.length < 8) throw new IOException("Missing ZIP password");
    ZipParameters file = new ZipParameters();
    file.setFileNameInZip("NeverLeak.csv");
    file.setEncryptFiles(true);
    file.setEncryptionMethod(EncryptionMethod.AES);
    file.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);
    file.setAesVersion(AesVersion.TWO);
    // Zip4j normally finalizes the directory on close, even if the page producer failed.
    // Let close release its state, but never finish a seemingly valid partial archive.
    ArchiveSink sink = new ArchiveSink(destination);
    try (ZipOutputStream zip = new ZipOutputStream(sink, password)) {
      boolean complete = false;
      try {
        zip.putNextEntry(file);
        int count = rows.writeTo(zip);
        zip.closeEntry();
        complete = true;
        return count;
      } finally {
        sink.aborted = !complete;
      }
    }
  }

  private static final class ArchiveSink extends OutputStream {
    private final OutputStream target;
    boolean aborted;

    ArchiveSink(OutputStream target) { this.target = target; }
    @Override public void write(int b) throws IOException {
      if (!aborted) target.write(b);
    }
    @Override public void write(byte[] bytes, int off, int len) throws IOException {
      if (!aborted) target.write(bytes, off, len);
    }
    // The caller owns the destination and handles flush/close failures.
  }
}
