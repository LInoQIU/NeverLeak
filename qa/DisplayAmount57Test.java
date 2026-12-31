package app.neverleak.android;
import java.util.*;
/** Compare with exact former formatter, including unsupported sentinel values. */
public final class DisplayAmount57Test {
  static String old(Locale loc,long n,boolean cents,boolean group,boolean signed){
    if(!cents)return String.format(loc,group?"%,d":"%d",signed?n:Math.abs(n));
    long abs=Math.abs(n);
    return (signed&&n<0?"-":"")+String.format(loc,group?"%,d.%02d":"%d.%02d",abs/100,abs%100);
  }
  static int checks;
  static void eq(String a,String b){checks++;if(!a.equals(b))throw new AssertionError(a+" != "+b);}
  static void verify(Locale l,long n){
    eq(old(l,n,true,true,false),DisplayAmount57.format(n,true,true,false));
    eq(old(l,n,true,false,true),DisplayAmount57.format(n,true,false,true));
    for(String c:FxCurrency.CODES)for(boolean group:new boolean[]{false,true})
      eq(old(l,n,FxCurrency.digits(c)!=0,group,true),FxCurrency.format(n,c,group));
  }
  static volatile int sink;
  static long round(boolean fast,long[] vs){
    int sum=0;long start=System.nanoTime();
    for(long n:vs)sum+=(fast?DisplayAmount57.format(n,true,true,true):old(Locale.US,n,true,true,true)).length();
    sink=sum;return System.nanoTime()-start;
  }
  public static void main(String[] args){
    long[] ends={Long.MIN_VALUE,Long.MIN_VALUE+1,Long.MAX_VALUE,-8000000000000000L,8000000000000000L,0,1,-1,9,-9,10,-10,99,-99,100,-100,999,-999,100000,-100000};
    for(Locale l:new Locale[]{Locale.US,Locale.SIMPLIFIED_CHINESE}){
      Lang.en=l.equals(Locale.US);for(long n:ends)verify(l,n);
      Random r=new Random(5756);for(int i=0;i<800;i++)verify(l,r.nextLong());
    }
    long[] vs=new long[50000];Random r=new Random(57);for(int i=0;i<vs.length;i++)vs[i]=r.nextLong()%8000000000000000L;
    round(false,vs);round(true,vs);long[] slow=new long[5],quick=new long[5];
    for(int i=0;i<5;i++){if(i%2==0){slow[i]=round(false,vs);quick[i]=round(true,vs);}else{quick[i]=round(true,vs);slow[i]=round(false,vs);}}
    Arrays.sort(slow);Arrays.sort(quick);
    System.out.println("PASS "+checks+" exact comparisons; 50k JVM formats median reference="+(slow[2]/1000000.0)+"ms new="+(quick[2]/1000000.0)+"ms; not device FPS");
  }
}
