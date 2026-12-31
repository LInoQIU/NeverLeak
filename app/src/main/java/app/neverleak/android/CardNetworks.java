package app.neverleak.android;

import java.util.*;

/** Card networks are routing marks, not the bank icon and never inferred from user text. */
final class CardNetworks {
  static final class Brand {
    final String id,zh,en,code; final int bg,accent;
    Brand(String id,String zh,String en,String code,int bg,int accent){this.id=id;this.zh=zh;this.en=en;this.code=code;this.bg=bg;this.accent=accent;}
    String title(){return Lang.en?en:zh;}
    String mark(){return id.equals("unionpay")&&!Lang.en?"银联":code;}
  }
  static final List<Brand> ALL=Collections.unmodifiableList(Arrays.asList(
    new Brand("unionpay","银联 UnionPay","UnionPay","UP",0xff17535f,0xff63c5ad),
    new Brand("visa","Visa","Visa","VISA",0xff223c72,0xffffc35b),
    new Brand("mastercard","万事达 Mastercard","Mastercard","MC",0xff39333a,0xffffa254),
    new Brand("jcb","JCB","JCB","JCB",0xff25533f,0xff78cca3),
    new Brand("amex","美国运通 Amex","American Express","AMEX",0xff235174,0xff8dd3f8),
    new Brand("discover","发现 Discover","Discover","DISC",0xff493e33,0xffffa352),
    new Brand("diners","大来 Diners Club","Diners Club","DINERS",0xff284766,0xffa3dafa),
    new Brand("maestro","Maestro","Maestro","MST",0xff293d54,0xff70c8ff)));
  static boolean eligible(int style){return style==1||style==7;}
  static Brand get(String id){for(Brand b:ALL)if(b.id.equals(id))return b;return null;}
  static List<String> ordered(Collection<String> ids){
    ArrayList<String> out=new ArrayList<>(2);for(Brand b:ALL)if(ids.contains(b.id)&&out.size()<2)out.add(b.id);
    return out;
  }
  static String names(List<String> ids){
    ArrayList<String> names=new ArrayList<>();for(String id:ids){Brand b=get(id);if(b!=null)names.add(b.title());}
    return String.join(" / ",names);
  }
  /** A picker owns a private draft; Cancel is just dismissal, Done copies the ordered IDs. */
  static final class Selection {
    private final LinkedHashSet<String> set;
    Selection(Collection<String> original){set=new LinkedHashSet<>(ordered(original));}
    boolean toggle(String id){
      if(get(id)==null)return false;
      if(set.remove(id))return true;
      if(set.size()==2)return false;
      return set.add(id);
    }
    void clear(){set.clear();}
    boolean contains(String id){return set.contains(id);}
    int size(){return set.size();}
    List<String> snapshot(){return ordered(set);}
  }
  private CardNetworks(){}
}
