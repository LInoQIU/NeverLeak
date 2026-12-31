package app.neverleak.android;
import java.util.*;
import java.net.URI;
public final class Fx51Test {
  static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
  public static void main(String[] args)throws Exception{
    Set<String> ids=new HashSet<>();for(String c:FxCurrency.CODES){check(ids.add(c)&&FxCurrency.known(c),"unique");
      check(Currency.getInstance(c).getDefaultFractionDigits()==FxCurrency.digits(c),"ISO minor units for "+c);
      Lang.en=false;check(!FxCurrency.name(c).isEmpty(),"Chinese "+c);Lang.en=true;check(!FxCurrency.name(c).isEmpty(),"English "+c);}
    check(FxCurrency.CODES[0].equals("CNY"),"RMB first");
    for(String src:ids)for(String dst:ids){
      String ex=FxCurrency.rateExample(src,dst);check(new java.math.BigDecimal(ex).signum()>0&&!ex.contains("%"),"decimal example");
      Lang.en=true;check(FxCurrency.rateHint(src,dst).equals("e.g. "+ex),"English format example");
      Lang.en=false;check(FxCurrency.rateHint(src,dst).equals("例如 "+ex),"Chinese format example");
    }
    check(FxCurrency.rateExample("USD","CNY").equals("6.71")&&FxCurrency.rateExample("JPY","CNY").equals("0.04"),"directional examples");
    Lang.en=true;check(ids.size()==22,"22 currencies");check(FxCurrency.format(1234567,"JPY",true).equals("1,234,567"),"JPY grouped");
    check(FxCurrency.format(-12345,"USD",false).equals("-123.45"),"USD");
    check(FxCurrency.decimalRate(123456789L).equals("1.23456789"),"8 precise decimals");
    check(Calculator.evaluate("100÷3",0)==33&&Calculator.evaluate("5÷2",0)==3,"zero-digit expression rounding");
    check(Calculator.evaluate("10.50×2",2)==2100,"standard calculator");
    try{Calculator.evaluate("1.50",0);throw new AssertionError("fractional JPY");}catch(IllegalArgumentException expected){}
    long t=1700000000000L,n=t+FxPolicy.DAY;
    check(FxPolicy.enabled(null)&&!FxPolicy.enabled(false)&&FxPolicy.enabled(true),"default-on, explicit off preserved");
    check(FxPolicy.due(true,false,t,0,0,0),"missing cache triggers on demand");
    check(!FxPolicy.due(false,true,t,0,0,0)&&!FxPolicy.due(false,false,t,0,0,0),"disabled even on manual tap");
    check(!FxPolicy.due(true,false,t+100,t,n,0)&&FxPolicy.due(true,false,n,t,n,0),"server next publication");
    check(FxPolicy.due(true,true,t+7200000,t,n,t),"explicit refresh after cooldown");
    check(!FxPolicy.due(true,true,t+3000,0,0,t)&&!FxPolicy.due(true,false,t+3000,0,0,t),"repeated failure and manual throttling");
    check(!FxPolicy.accept(false,5,5,t,n)&&!FxPolicy.accept(true,5,6,t,n)&&!FxPolicy.accept(true,5,5,n,t),"disable race and older cache rejected");
    check(FxPolicy.accept(true,5,5,t,n),"newer valid snapshot");
    URI uri=new URI(FxPolicy.ENDPOINT);check(uri.getScheme().equals("https")&&uri.getHost().equals("open.er-api.com")&&uri.getRawQuery()==null&&uri.getUserInfo()==null&&uri.getPath().equals("/v6/latest/CNY"),"one fixed public endpoint");
    System.out.println("PASS: 22 ISO minor-unit definitions, decimal formatting, zero-digit and two-digit calculator, explicit-off/default-on, expiry, retry/refresh and a fixed data-free GET URL");
  }
}
