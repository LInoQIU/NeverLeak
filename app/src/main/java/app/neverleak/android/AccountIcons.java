package app.neverleak.android;

import java.text.Normalizer;
import java.util.*;

/** Offline catalogue. IDs are stable preference values, not ledger account types. */
final class AccountIcons {
  static final String[] GROUP_ZH={"中国大陆","港澳台","北美与欧洲","亚太及其他地区","支付平台","卡组织","通用账户"};
  static final String[] GROUP_EN={"Mainland China","Hong Kong, Macao & Taiwan","North America & Europe","Asia-Pacific & other regions","Payment platforms","Card networks","Generic accounts"};
  static final class Item {
    final String id, zh, en, aliases, search; final int group, color;
    Item(String id, String zh, String en, String aliases, int group, int color, String country) {
      this.id=id;this.zh=zh;this.en=en;this.aliases=aliases;this.group=group;this.color=color;
      search=norm(id+" "+zh+" "+en+" "+aliases+" "+country+" "+GROUP_ZH[group]+" "+GROUP_EN[group]);
    }
    String title() {return Lang.en?en:zh;}
    boolean matches(String q) {
      String[] words=norm(q).split(" ");
      for(String w:words)if(!search.contains(w))return false;
      return true;
    }
    String glyph(){return "inst_"+id;}
  }
  static String group(int i){return Lang.en?GROUP_EN[i]:GROUP_ZH[i];}
  static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFKD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
  // Persisted account style enum: do not reorder when the type chooser changes its visual order.
  // An empty/unknown preference remains "follow type"; never store a derived ID in the ledger.
  private static final String[] TYPE_DEFAULTS={
      "wechat","debit","cash","passbook","wallet","other","alipay","credit"
  };
  static final List<Item> ALL;
  static final Map<String,Item> BY_ID;
  static {
    ArrayList<Item> items=new ArrayList<>(102);
    items.add(new Item("icbc","工商银行","Industrial and Commercial Bank of China","工行 工商 ICBC",0,0xffCD393F,"中国大陆 China Mainland PRC"));
    items.add(new Item("abc","农业银行","Agricultural Bank of China","农行 农业 ABC",0,0xff258474,"中国大陆 China Mainland PRC"));
    items.add(new Item("boc","中国银行","Bank of China","中行 BOC",0,0xffBB3040,"中国大陆 China Mainland PRC"));
    items.add(new Item("ccb","建设银行","China Construction Bank","建行 建设 CCB",0,0xff327FC5,"中国大陆 China Mainland PRC"));
    items.add(new Item("cmb","招商银行","China Merchants Bank","招行 招商 CMB",0,0xffC33E41,"中国大陆 China Mainland PRC"));
    items.add(new Item("bcm","交通银行","Bank of Communications","交行 交通 BOCOM BOCO",0,0xff3A74B5,"中国大陆 China Mainland PRC"));
    items.add(new Item("psbc","邮储银行","Postal Savings Bank of China","邮储 邮政 PSBC",0,0xff398153,"中国大陆 China Mainland PRC"));
    items.add(new Item("citic","中信银行","China CITIC Bank","中信 CITIC",0,0xffBE494F,"中国大陆 China Mainland PRC"));
    items.add(new Item("ceb","光大银行","China Everbright Bank","光大 CEB",0,0xff7857A7,"中国大陆 China Mainland PRC"));
    items.add(new Item("cmbc","民生银行","China Minsheng Bank","民生 CMBC",0,0xff358895,"中国大陆 China Mainland PRC"));
    items.add(new Item("cib","兴业银行","Industrial Bank","兴业 CIB",0,0xff387BC0,"中国大陆 China Mainland PRC"));
    items.add(new Item("spdb","浦发银行","Shanghai Pudong Development Bank","浦发 SPDB",0,0xff506CB1,"中国大陆 China Mainland PRC"));
    items.add(new Item("pab","平安银行","Ping An Bank","平安 PAB",0,0xffDE773A,"中国大陆 China Mainland PRC"));
    items.add(new Item("hxb","华夏银行","Hua Xia Bank","华夏 HXB",0,0xffB24B4C,"中国大陆 China Mainland PRC"));
    items.add(new Item("cgb","广发银行","China Guangfa Bank","广发 CGB",0,0xffB9494F,"中国大陆 China Mainland PRC"));
    items.add(new Item("bob","北京银行","Bank of Beijing","北京 BOB",0,0xffAB444F,"中国大陆 China Mainland PRC"));
    items.add(new Item("bos","上海银行","Bank of Shanghai","上海 BOS",0,0xff477EAC,"中国大陆 China Mainland PRC"));
    items.add(new Item("njcb","南京银行","Bank of Nanjing","南京 NJCB",0,0xffC95046,"中国大陆 China Mainland PRC"));
    items.add(new Item("hzb","杭州银行","Bank of Hangzhou","杭州 HZB",0,0xff3A90AA,"中国大陆 China Mainland PRC"));
    items.add(new Item("nbcb","宁波银行","Bank of Ningbo","宁波 NBCB",0,0xffD88C38,"中国大陆 China Mainland PRC"));
    items.add(new Item("hsbc","汇丰银行","HSBC","汇丰 香港 Hong Kong",1,0xffBC3645,"香港 香港特别行政区 Hong Kong HK"));
    items.add(new Item("hsb","恒生银行","Hang Seng Bank","恒生 香港 Hong Kong HSB",1,0xff388253,"香港 香港特别行政区 Hong Kong HK"));
    items.add(new Item("bochk","中银香港","BOC Hong Kong","中银香港 香港 Hong Kong BOCHK",1,0xffAA3C46,"香港 香港特别行政区 Hong Kong HK"));
    items.add(new Item("sc","渣打银行","Standard Chartered","渣打 香港 英国 Hong Kong UK SCB",1,0xff2F9C9B,"香港 香港特别行政区 Hong Kong HK"));
    items.add(new Item("bea","东亚银行","Bank of East Asia","东亚 香港 Hong Kong BEA",1,0xffBD4651,"香港 香港特别行政区 Hong Kong HK"));
    items.add(new Item("bocm","澳门中银","Bank of China Macau","澳门中银 Macau Macao 澳门 澳門",1,0xffAC4145,"澳门 澳門 Macau Macao"));
    items.add(new Item("esun","玉山银行","E.SUN Bank","玉山 台湾 Taiwan ESUN",1,0xff308A77,"台湾 臺灣 Taiwan"));
    items.add(new Item("ctbc","中国信托","CTBC Bank","中信银 台湾 Taiwan CTBC",1,0xff388575,"台湾 臺灣 Taiwan"));
    items.add(new Item("cathay","国泰世华","Cathay United Bank","国泰 台湾 Taiwan Cathay",1,0xff498849,"台湾 臺灣 Taiwan"));
    items.add(new Item("taishin","台新银行","Taishin Bank","台新 台湾 Taiwan",1,0xffBE3E48,"台湾 臺灣 Taiwan"));
    items.add(new Item("chase","大通银行","Chase","大通 摩根大通 JPMorgan USA America",2,0xff3A7EC4,"美国 美國 United States USA America"));
    items.add(new Item("citi","花旗银行","Citi","花旗 Citibank USA America",2,0xff4685B9,"美国 美國 United States USA America"));
    items.add(new Item("bofa","美国银行","Bank of America","美银 美国 BofA BOA USA",2,0xffAF4859,"美国 美國 United States USA America"));
    items.add(new Item("wells","富国银行","Wells Fargo","富国 WF USA",2,0xffAD5141,"美国 美國 United States USA America"));
    items.add(new Item("capone","第一资本","Capital One","第一资本 USA",2,0xff3C789A,"美国 美國 United States USA America"));
    items.add(new Item("usb","美国合众银行","U.S. Bank","合众银行 USB USA",2,0xff4665A1,"美国 美國 United States USA America"));
    items.add(new Item("rbc","加拿大皇家银行","Royal Bank of Canada","皇家银行 加拿大 RBC Canada",2,0xff427ABC,"加拿大 Canada"));
    items.add(new Item("td","道明银行","TD Bank","加拿大 道明 Canada TD",2,0xff499071,"加拿大 Canada"));
    items.add(new Item("bmo","蒙特利尔银行","Bank of Montreal","蒙特利尔 加拿大 BMO Canada",2,0xff428BB6,"加拿大 Canada"));
    items.add(new Item("scotia","加拿大丰业银行","Scotiabank","丰业 加拿大 Canada",2,0xffBC4C51,"加拿大 Canada"));
    items.add(new Item("barclays","巴克莱银行","Barclays","巴克莱 英国 UK Britain",2,0xff3D92AA,"英国 英國 United Kingdom Britain UK"));
    items.add(new Item("lloyds","劳埃德银行","Lloyds Bank","劳埃德 英国 UK Britain",2,0xff55896B,"英国 英國 United Kingdom Britain UK"));
    items.add(new Item("natwest","国民西敏银行","NatWest","西敏 英国 UK Britain",2,0xff76518B,"英国 英國 United Kingdom Britain UK"));
    items.add(new Item("db","德意志银行","Deutsche Bank","德银 德国 Germany DB",2,0xff5379B7,"德国 Germany Deutschland"));
    items.add(new Item("commerz","德国商业银行","Commerzbank","德国 商业银行 Germany",2,0xffAB853E,"德国 Germany Deutschland"));
    items.add(new Item("santander","桑坦德银行","Santander","桑坦德 西班牙 Spain",2,0xffBC5655,"西班牙 Spain España"));
    items.add(new Item("bbva","西班牙对外银行","BBVA","西班牙 Spain BBVA",2,0xff507DAC,"西班牙 Spain España"));
    items.add(new Item("ing","荷兰国际集团","ING","荷兰 国际 Netherlands ING",2,0xffCA7D40,"荷兰 Netherlands"));
    items.add(new Item("bnp","法国巴黎银行","BNP Paribas","法巴 法国 France BNP",2,0xff518F74,"法国 France"));
    items.add(new Item("sg","法国兴业银行","Société Générale","法国 兴业 法兴 France Societe Generale",2,0xffAF4E5E,"法国 France"));
    items.add(new Item("ubs","瑞银","UBS","瑞士银行 Switzerland 瑞士 UBS",2,0xffAD5158,"瑞士 Switzerland"));
    items.add(new Item("unicredit","裕信银行","UniCredit","意大利 Italy 裕信",2,0xffAD4650,"意大利 Italy"));
    items.add(new Item("nordea","北欧联合银行","Nordea","北欧 芬兰 Finland Nordea",2,0xff517FA9,"芬兰 Finland 北欧 Nordic"));
    items.add(new Item("mufg","三菱日联银行","MUFG Bank","三菱日联 日本 Japan MUFG",3,0xffB34B53,"日本 Japan"));
    items.add(new Item("smbc","三井住友银行","Sumitomo Mitsui Banking Corp.","三井住友 日本 Japan SMBC",3,0xff5B8A56,"日本 Japan"));
    items.add(new Item("mizuho","瑞穗银行","Mizuho Bank","瑞穗 日本 Japan Mizuho",3,0xff536594,"日本 Japan"));
    items.add(new Item("japanpost","日本邮储银行","Japan Post Bank","ゆうちょ 日本 Japan JP",3,0xff6A944E,"日本 Japan"));
    items.add(new Item("kb","国民银行","KB Kookmin Bank","韩国国民 韩国 Korea KB",3,0xffAD8840,"韩国 South Korea"));
    items.add(new Item("shinhan","新韩银行","Shinhan Bank","新韩 韩国 Korea",3,0xff4477A3,"韩国 South Korea"));
    items.add(new Item("hana","韩亚银行","Hana Bank","韩亚 韩国 Korea",3,0xff388B80,"韩国 South Korea"));
    items.add(new Item("dbs","星展银行","DBS Bank","星展 新加坡 Singapore DBS",3,0xffAD4952,"新加坡 Singapore"));
    items.add(new Item("ocbc","华侨银行","OCBC Bank","华侨 新加坡 Singapore OCBC",3,0xffBD5153,"新加坡 Singapore"));
    items.add(new Item("uob","大华银行","United Overseas Bank","大华 新加坡 Singapore UOB",3,0xff5073A3,"新加坡 Singapore"));
    items.add(new Item("maybank","马来亚银行","Maybank","马来亚 马来西亚 Malaysia",3,0xffAE8A3D,"马来西亚 Malaysia"));
    items.add(new Item("cimb","联昌银行","CIMB Bank","联昌 马来西亚 Malaysia CIMB",3,0xffA4474D,"马来西亚 Malaysia"));
    items.add(new Item("cba","澳洲联邦银行","Commonwealth Bank","澳洲联邦 澳大利亚 Australia CommBank CBA",3,0xffAC8A44,"澳大利亚 Australia"));
    items.add(new Item("anz","澳新银行","ANZ","澳新 澳大利亚 新西兰 Australia New Zealand",3,0xff368AA1,"澳大利亚 Australia"));
    items.add(new Item("sbi","印度国家银行","State Bank of India","印度 India SBI",3,0xff5889AC,"印度 India"));
    items.add(new Item("hdfc","HDFC 银行","HDFC Bank","印度 India HDFC",3,0xff55799E,"印度 India"));
    items.add(new Item("nubank","努银行","Nubank","巴西 Brazil Nu",3,0xff8955B8,"巴西 Brazil"));
    items.add(new Item("itau","伊塔乌银行","Itaú Unibanco","巴西 Brazil Itau",3,0xffBC7840,"巴西 Brazil"));
    items.add(new Item("qnb","卡塔尔国民银行","Qatar National Bank","卡塔尔 Qatar QNB",3,0xff805785,"卡塔尔 Qatar"));
    items.add(new Item("stdbank","标准银行","Standard Bank","南非 South Africa 标准银行",3,0xff5076AD,"南非 South Africa"));
    items.add(new Item("enbd","迪拜国民银行","Emirates NBD","阿联酋 迪拜 UAE Dubai ENBD",3,0xff4A6E9D,"阿联酋 United Arab Emirates UAE"));
    items.add(new Item("wechat","微信支付","WeChat Pay","微信 Weixin WeChat 财付通",4,0xff429968,"支付 platform e-wallet"));
    items.add(new Item("alipay","支付宝","Alipay","支付宝 Zhifubao",4,0xff4095C0,"支付 platform e-wallet"));
    items.add(new Item("quickpass","云闪付","UnionPay QuickPass","云闪付 银联闪付 QuickPass",4,0xffAF4B55,"支付 platform e-wallet"));
    items.add(new Item("paypal","贝宝","PayPal","贝宝 Paypal",4,0xff4B78AF,"支付 platform e-wallet"));
    items.add(new Item("wise","Wise 汇款","Wise","TransferWise 国际汇款",4,0xff648747,"支付 platform e-wallet"));
    items.add(new Item("revolut","Revolut","Revolut","左轮 Revolut",4,0xff656E85,"支付 platform e-wallet"));
    items.add(new Item("applepay","苹果支付","Apple Pay","苹果 Apple Pay",4,0xff6D7785,"支付 platform e-wallet"));
    items.add(new Item("googlepay","谷歌支付","Google Pay","谷歌 Google Pay GPay",4,0xff5088A5,"支付 platform e-wallet"));
    items.add(new Item("samsungpay","三星支付","Samsung Pay","三星 Samsung Wallet",4,0xff5678A5,"支付 platform e-wallet"));
    items.add(new Item("paypay","PayPay","PayPay","日本 Japan PayPay",4,0xffBA5657,"支付 platform e-wallet"));
    items.add(new Item("grabpay","GrabPay","GrabPay","新加坡 东南亚 Singapore Grab",4,0xff439465,"支付 platform e-wallet"));
    items.add(new Item("visa","Visa 卡","Visa","VISA 维萨 信用卡",5,0xff416EAD,"卡组织 card network"));
    items.add(new Item("mastercard","万事达卡","Mastercard","万事达 MasterCard MC",5,0xffBD7350,"卡组织 card network"));
    items.add(new Item("unionpay","中国银联","UnionPay","银联 CUP",5,0xff598579,"卡组织 card network"));
    items.add(new Item("jcb","JCB 卡","JCB","日本 JCB",5,0xff497EA2,"卡组织 card network"));
    items.add(new Item("amex","美国运通","American Express","运通 Amex",5,0xff448CB1,"卡组织 card network"));
    items.add(new Item("discover","发现卡","Discover","发现卡 Discover Card",5,0xffBF804A,"卡组织 card network"));
    items.add(new Item("passbook","存折","Passbook","存摺 存款簿 储蓄本",6,0xffB16A62,"通用 generic"));
    items.add(new Item("cash","现金","Cash","現金 纸币 零钱",6,0xffAC8746,"通用 generic"));
    items.add(new Item("campus","校园卡","Campus card","学生卡 校园饭卡 Student",6,0xff8778B7,"通用 generic"));
    items.add(new Item("transit","交通卡","Transit card","公交 地铁 交通一卡通 Metro",6,0xff4F8DA4,"通用 generic"));
    items.add(new Item("gift","礼品卡","Gift card","礼券 购物卡 voucher",6,0xffA37196,"通用 generic"));
    items.add(new Item("reserve","备用金","Reserve fund","应急金 Emergency Fund",6,0xff649077,"通用 generic"));
    items.add(new Item("wallet","钱包","Wallet","电子钱包 E-wallet",6,0xff7C76A7,"通用 generic"));
    items.add(new Item("savings","储蓄","Personal savings","存款 Savings",6,0xff5A9292,"通用 generic"));
    items.add(new Item("debit","储蓄卡","Debit card","借记卡 储蓄卡 Debit Bank card",6,0xff567DAA,"通用 generic"));
    items.add(new Item("other","其他账户","Other account","其他 未分类 通用 Miscellaneous Other",6,0xff718695,"通用 generic"));
    items.add(new Item("credit","信用卡","Credit card","贷记卡 Credit",6,0xff9B7594,"通用 generic"));
    Map<String,Item> byId=new LinkedHashMap<>();for(Item item:items)if(byId.put(item.id,item)!=null)throw new IllegalStateException(item.id);
    for(String id:TYPE_DEFAULTS)if(!byId.containsKey(id))throw new IllegalStateException("Missing account type icon: "+id);
    ALL=Collections.unmodifiableList(items); BY_ID=Collections.unmodifiableMap(byId);
  }
  static Item get(String id){return BY_ID.get(id);}
  static Item defaultForStyle(int style){
    return get(style>=0 && style<TYPE_DEFAULTS.length ? TYPE_DEFAULTS[style] : "other");
  }
  static Item resolve(int style,String explicitId){
    Item picked=get(explicitId);
    return picked!=null ? picked : defaultForStyle(style);
  }
  static Item suggest(String name) {
    String input=norm(name); if(input.length()<2)return null;
    Item winner=null; int best=0;
    for(Item i:ALL){
      if(i.group==6 || i.group==5)continue;
      ArrayList<String> aliases=new ArrayList<>(Arrays.asList(i.aliases.split(" ")));
      aliases.add(i.zh);aliases.add(i.en);aliases.add(i.id);
      for(String raw:aliases){
        String a=norm(raw);
        if(a.length()<2 || i.search.isEmpty() || !(input.equals(a)||input.contains(a)))continue;
        // Regional search tags alone should not choose an institution.
        if(!i.zh.contains(raw) && !i.en.toLowerCase(Locale.ROOT).contains(a) && !i.id.equals(a)
             && !("招行 工行 农行 中行 建行 交行 法巴 美银 德银 瑞银 法兴".contains(raw)))continue;
        if(a.length()>best){best=a.length();winner=i;}
      }
    }
    return winner;
  }
  private AccountIcons(){}
}
