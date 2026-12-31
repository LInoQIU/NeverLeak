package app.neverleak.android;

import com.google.zxing.common.BitMatrix;
import java.util.*;

public class FrameTest {
  static void check(boolean v) {
    if (!v) throw new AssertionError();
  }

  static void bad(Runnable r) {
    try {
      r.run();
      throw new AssertionError();
    } catch (IllegalArgumentException ok) {
    }
  }

  public static void main(String[] a) throws Exception {
    Random rand = new Random(1298);
    int total = 0;
    for (int len : new int[] {52, 152, 479, 480, 481, 959, 960, 961, 8200, 61440}) {
      byte[] data = new byte[len];
      rand.nextBytes(data);
      String[] block = QrFrames.encode(data);
      List<String> frames = new ArrayList<>(Arrays.asList(block));
      Collections.shuffle(frames, rand);
      QrFrames.Collector d = new QrFrames.Collector();
      byte[] result = null;
      for (String f : frames) {
        BitMatrix code = QrFrames.matrix(f);
        int size = code.getWidth() * 4;
        byte[] image = new byte[size * size];
        Arrays.fill(image, (byte) 255);
        for (int y = 0; y < size; y++)
          for (int x = 0; x < size; x++)
            if (code.get(x / 4, y / 4)) image[(size - 1 - x) * size + y] = 0;
        String read = QrFrames.decode(image, size, size);
        if (!f.equals(read))
          System.out.println("decode failed at " + total + " " + len + " w=" + size);
        check(f.equals(read));
        total++;
        result = d.accept(read);
        if (result == null) check(d.accept(read) == null);
      }
      check(Arrays.equals(data, result));
    }
    QrFrames.Collector c = new QrFrames.Collector();
    String[] f = QrFrames.encode(new byte[500]);
    c.accept(f[0]);
    bad(() -> c.accept(QrFrames.encode(new byte[481])[0]));
    check(c.accept(f[1]).length == 500);
    bad(() -> QrFrames.encode(new byte[61441]));
    bad(() -> c.accept("https://example.org"));
    bad(() -> c.accept(f[0].replace(":2:0:", ":999:0:")));
    c.accept(f[0]);
    bad(() -> c.accept(f[1].substring(0, f[1].length() - 2) + "ZA"));
    check(QrFrames.decode(new byte[1024], 32, 32) == null);
    System.out.println(
        "rotated_frames="
            + total
            + ", cases=10, out-of-order, repeated, mix, oversized, damaged, unrecognized, blank:"
            + " PASS");
  }
}
