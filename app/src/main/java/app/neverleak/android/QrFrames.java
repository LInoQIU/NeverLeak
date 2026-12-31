package app.neverleak.android;

import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.security.*;
import java.util.*;

// The payload is an already sealed portable file. The tag detects mixed sequences,
// and is not used as a substitute for authenticated decryption.
final class QrFrames {
  static final int CHUNK = 480, MAX_FRAMES = 128, MAX_BYTES = CHUNK * MAX_FRAMES;
  private static final String PREFIX = "NL1";

  private static String tag(byte[] all) {
    try {
      return Base64.getUrlEncoder()
          .withoutPadding()
          .encodeToString(Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(all), 12));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  static String[] encode(byte[] encrypted) {
    if (encrypted.length > MAX_BYTES || encrypted.length < 52)
      throw new IllegalArgumentException("同步包大小无效");
    int count = (encrypted.length + CHUNK - 1) / CHUNK;
    String[] frames = new String[count];
    String head = PREFIX + ":" + tag(encrypted) + ":" + count + ":";
    for (int i = 0; i < count; i++)
      frames[i] =
          head
              + i
              + ":"
              + Base64.getUrlEncoder()
                  .withoutPadding()
                  .encodeToString(
                      Arrays.copyOfRange(
                          encrypted, i * CHUNK, Math.min(encrypted.length, (i + 1) * CHUNK)));
    return frames;
  }

  static BitMatrix matrix(String frame) throws WriterException {
    Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
    hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
    hints.put(EncodeHintType.MARGIN, 4);
    return new QRCodeWriter().encode(frame, BarcodeFormat.QR_CODE, 1, 1, hints);
  }

  static String decode(byte[] plane, int w, int h) {
    if (w <= 0 || h <= 0 || plane == null || plane.length < (long) w * h) return null;
    try {
      LuminanceSource src = new PlanarYUVLuminanceSource(plane, w, h, 0, 0, w, h, false);
      BinaryBitmap binary = new BinaryBitmap(new HybridBinarizer(src));
      try {
        return new QRCodeReader().decode(binary).getText();
      } catch (ReaderException missed) {
        // An accidental finder-like pattern may win the first direction's scan.
        BitMatrix matrix = binary.getBlackMatrix();
        matrix.rotate180();
        return new QRCodeReader()
            .decode(binary, Collections.singletonMap(DecodeHintType.TRY_HARDER, Boolean.TRUE))
            .getText();
      }
    } catch (ReaderException | RuntimeException ignored) {
      return null;
    }
  }

  static final class Collector {
    private byte[][] parts;
    private String id;
    int seen;

    int count() {
      return parts == null ? 0 : parts.length;
    }

    byte[] accept(String value) {
      if (value == null || value.length() > 680)
        throw new IllegalArgumentException("请扫描 NeverLeak 同步码");
      String[] v = value.split(":", 5);
      if (v.length != 5
          || !PREFIX.equals(v[0])
          || !v[1].matches("[a-zA-Z0-9_-]{16}")
          || !v[2].matches("[0-9]{1,3}")
          || !v[3].matches("[0-9]{1,3}")
          || !v[4].matches("[a-zA-Z0-9_-]{1,640}"))
        throw new IllegalArgumentException("请扫描 NeverLeak 同步码");
      int n = Integer.parseInt(v[2]), i = Integer.parseInt(v[3]);
      if (n < 1 || n > MAX_FRAMES || i >= n) throw new IllegalArgumentException("同步码序号无效");
      byte[] part;
      try {
        part = Base64.getUrlDecoder().decode(v[4]);
      } catch (IllegalArgumentException e) {
        throw new IllegalArgumentException("无法读取这一张码");
      }
      if (part.length < 1 || part.length > CHUNK || i < n - 1 && part.length != CHUNK)
        throw new IllegalArgumentException("同步码不完整");
      if (parts == null) {
        parts = new byte[n][];
        id = v[1];
      }
      if (!id.equals(v[1]) || n != parts.length)
        throw new IllegalArgumentException("另一组同步码，请继续扫描原组或重新开始");
      if (parts[i] != null) return null;
      parts[i] = part;
      if (++seen < n) return null;
      byte[] all = new byte[(n - 1) * CHUNK + parts[n - 1].length];
      for (int j = 0; j < n; j++) System.arraycopy(parts[j], 0, all, j * CHUNK, parts[j].length);
      String expected = id;
      parts = null;
      id = null;
      seen = 0;
      if (!expected.equals(tag(all))) throw new IllegalArgumentException("同步码校验失败，请重新扫描");
      return all;
    }
  }
}
