package app.neverleak.android;

public class PaneTest {
  static int plans;
  static void verify(int width, float d, int x, int end) {
    PanePlan p = new PanePlan(width, d, x, end);
    int right = p.start + p.master;
    int dialog = p.sheetWidth(width, d), left = (width - dialog)/2 + p.sheetOffset(width);
    boolean valid = p.start >= 0 && right <= width && p.master > 0
        && left >= -1 && left+dialog <= width+1 && dialog > 0;
    if (p.dual()) valid &= right <= p.detailStart && p.detailStart + p.detail <= width
        && Math.min(p.master, p.detail) >= Math.round(274*d);
    if (p.separated) valid &= (right <= x || p.start >= end)
        && (!p.dual() || p.detailStart >= end)
        && (left+dialog <= x || left >= end);
    else valid &= p.dual() == (width >= Math.round(600*d));
    if (!valid) throw new AssertionError(width+" "+d+" "+x+" "+end);
    plans++;
  }
  public static void main(String[] args) {
    for (float d : new float[]{1,1.5f,2,2.625f,2.75f,3,3.5f,4})
      for (int dp=260; dp<=2000; dp++) {
        int width=Math.round(dp*d);
        verify(width,d,0,0);
        if(dp>=550) for(float split:new float[]{.33f,.45f,.5f,.57f,.67f}) {
          int mid=Math.round(width*split);
          verify(width,d,mid,mid);
          verify(width,d,mid-Math.round(12*d),mid+Math.round(12*d));
        }
      }
    System.out.println("PASS "+plans+" window plans");
  }
}
