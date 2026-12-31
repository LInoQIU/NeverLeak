package app.neverleak.android;

import java.util.*;

/** Codes and formatting only. All conversion and ledger arithmetic belongs to Rust. */
final class FxCurrency {
  static final String[] CODES={"CNY","USD","HKD","MOP","TWD","JPY","KRW","EUR","GBP","SGD","CAD","AUD","NZD","CHF","THB","MYR","INR","IDR","VND","PHP","RUB","AED"};
  static final String[] ZH={"人民币","美元","港元","澳门元","新台币","日元","韩元","欧元","英镑","新加坡元","加拿大元","澳元","新西兰元","瑞士法郎","泰铢","马来西亚林吉特","印度卢比","印度尼西亚卢比","越南盾","菲律宾比索","俄罗斯卢布","阿联酋迪拉姆"};
  static final String[] EN={"Chinese yuan","US dollar","Hong Kong dollar","Macanese pataca","New Taiwan dollar","Japanese yen","South Korean won","Euro","Pound sterling","Singapore dollar","Canadian dollar","Australian dollar","New Zealand dollar","Swiss franc","Thai baht","Malaysian ringgit","Indian rupee","Indonesian rupiah","Vietnamese dong","Philippine peso","Russian ruble","UAE dirham"};
  static int index(String code){for(int i=0;i<CODES.length;i++)if(CODES[i].equals(code))return i;return -1;}
  static boolean known(String code){return index(code)>=0;}
  static int digits(String c){return "JPY".equals(c)||"KRW".equals(c)||"VND".equals(c)?0:2;}
  static String name(String c){int i=index(c);return i<0?c:(Lang.en?EN:ZH)[i];}
  static String format(long n,String c,boolean group){
    return DisplayAmount57.format(n,digits(c)!=0,group,true);
  }
  static String decimalRate(long fixed){if(fixed<=0)return "";String s=String.format(Locale.ROOT,"%d.%08d",fixed/100000000L,fixed%100000000L);return s.replaceFirst("0+$","").replaceFirst("[.]$","");}
  // Typing examples only: never a quote, default value, or input to ledger arithmetic.
  static String rateExample(String from,String to){
    if(from.equals(to))return "1";
    switch(from+"/"+to){
      case "USD/CNY":return "6.71";case "JPY/CNY":return "0.04";
      case "CNY/USD":return "0.15";case "CNY/JPY":return "22.5";
      case "USD/JPY":return "150.25";case "JPY/USD":return "0.0067";
      default:return "1.25";
    }
  }
  static String rateHint(String from,String to){return (Lang.en?"e.g. ":"例如 ")+rateExample(from,to);}
  private FxCurrency(){}
}
