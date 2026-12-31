package app.neverleak.android;

/** ASCII minor-unit decimal display for our two app locales (zh-CN / en-US).
 * Pure presentation, no state, no amount or locale cache, no binary floating point.
 */
final class DisplayAmount57 {
  private DisplayAmount57() {}
  static String format(long value, boolean cents, boolean grouped, boolean signed) {
    // Preserve the former presentation even for the out-of-domain long minimum.
    // Valid accounting values never reach this sentinel, but formatting stays
    // byte-compatible with the historical Math.abs(value) fallback.
    if(cents&&value==Long.MIN_VALUE)
      return (signed?"-":"")+String.format(java.util.Locale.ROOT,grouped?"%,d.%02d":"%d.%02d",value/100,value%100);
    String raw=Long.toString(value);
    boolean neg=value<0;
    int start=neg?1:0, end=raw.length(), n=end-start, whole=cents?n-2:n;
    StringBuilder text=new StringBuilder(n+10);
    if(neg&&signed)text.append('-');
    if(whole<=0)text.append('0');
    for(int i=0;i<whole;i++){
      if(grouped&&i>0&&(whole-i)%3==0)text.append(',');
      text.append(raw.charAt(start+i));
    }
    if(cents){
      text.append('.');
      if(n==1)text.append('0');
      text.append(raw,Math.max(start,end-2),end);
    }
    return text.toString();
  }
}
