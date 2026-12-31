package app.neverleak.android;

// Geometry used by the actual root layout. No Android stubs or changes to the device.
public final class Dock56Test {
  public static void main(String[] args) {
    int tested = 0;
    for (float d : new float[]{1,1.125f,1.5f,2,2.625f,2.75f,3,3.5f,4}) {
      int hit = Math.round(48*d), edge = Math.round(4*d), gap = Math.round(8*d);
      for (int dp = 260; dp <= 1440; dp++) for (int hinge : new int[]{0,Math.round(dp*d*.55f)}) {
        PanePlan p = new PanePlan(Math.round(dp*d),d,hinge,hinge == 0 ? 0 : hinge+Math.round(4*d));
        for (int safeDp : new int[]{0,1,4,16,24,40,48,72}) for (boolean low : new boolean[]{false,true}) {
          int safe=Math.round(safeDp*d), minRail = 4*hit+2*Math.round(3*d);
          int fab=low?hit:Math.round(54*d), required = minRail + gap + fab;
          int total=p.dockWidth(Math.round((p.dual()?436:392)*d),required);
          int margin=PanePlan.dockBottom(safe,edge);
          if (margin!=Math.max(safe,edge) || total>p.master || total<1 ||
              (required<=p.master && total-fab-gap<minRail))
            throw new AssertionError("safe, targets or master pane");
          tested++;
        }
      }
    }
    System.out.println("PASS "+tested+" actual dock geometry combinations");
  }
}
