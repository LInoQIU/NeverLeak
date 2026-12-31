package app.neverleak.android;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.*;

/** No network or Android framework is needed for catalogue/localization regression. */
public final class Build50Test {
  static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
  public static void main(String[] args)throws Exception{
    check(AccountIcons.ALL.size()==102 && AccountIcons.BY_ID.size()==102,"102 unique catalogue IDs");
    String[] defaults={"wechat","debit","cash","passbook","wallet","other","alipay","credit"};
    check(new HashSet<>(Arrays.asList(defaults)).size()==8,"one matching catalogue item per type");
    for(int style=0;style<defaults.length;style++){
      AccountIcons.Item catalog=AccountIcons.get(defaults[style]);
      check(catalog!=null && AccountIcons.defaultForStyle(style)==catalog,"same catalogue object "+style);
      check(AccountIcons.resolve(style,"")==catalog,"follow type "+style);
      check(AccountIcons.resolve(style,"unknown_future_id")==catalog,"unknown preference "+style);
      check(AccountIcons.resolve(style,defaults[style])==catalog,"same explicit and default "+style);
      check(AccountIcons.resolve(style,"cmb")==AccountIcons.get("cmb"),"explicit brand independent of type "+style);
    }
    check(AccountIcons.defaultForStyle(-1)==AccountIcons.get("other"),"safe fallback");
    Set<String> vectors=new HashSet<>();int[] counts=new int[7];
    for(AccountIcons.Item item:AccountIcons.ALL){
      counts[item.group]++;
      for(String name:new String[]{item.zh,item.en,item.id})
        check(!name.isBlank() && item.matches(name),"missing search "+item.id);
      String xml=Files.readString(Path.of("app/src/main/res/drawable",item.glyph()+".xml"));
      check(xml.contains("viewportWidth=\"24\"")&&xml.contains("android:pathData="),"non-vector "+item.id);
      check(vectors.add(xml),"same drawing as another icon: "+item.id);
    }
    for(int count:counts)check(count>0,"empty region");
    for(String query:new String[]{"招行","招商","CMB","merchants bank","中国大陆","Mainland China"})
      check(AccountIcons.get("cmb").matches(query),"search "+query);
    check(AccountIcons.get("sg").matches("societe generale"),"accent-insensitive search");
    check(AccountIcons.suggest("我的招行工资卡").id.equals("cmb"),"optional suggestion");
    check(AccountIcons.suggest("unrelated name")==null,"no arbitrary suggestion");
    check(AccountIcons.get("not_a_real_id")==null,"fallback for missing icon");
    check(!Lang.useEnglish("system",Locale.CHINA)&&Lang.useEnglish("system",Locale.US)
      &&Lang.useEnglish("en",Locale.CHINA)&&!Lang.useEnglish("zh",Locale.US),"language preferences");
    int leaves=0;
    Lang.en=true;
    for(String l:Files.readAllLines(Path.of("engine/src/categories.txt"))){
      if(l.isBlank()||l.startsWith("#"))continue;
      String[] words=l.trim().split("\\s+");
      for(int i=1;i<=3;i++)if(!words[i].equals("-"))check(!Lang.t(words[i]).equals(words[i]),"missing built-in translation "+words[i]);
      if(!words[2].equals("-"))leaves++;
    }
    check(Lang.month(YearMonth.of(2026,12)).equals("Dec 2026"),"month");
    check(Lang.error("金额必须大于 0").contains("greater than"),"localized validator");
    String opaque="unrecognized user text";check(Lang.t(opaque).equals(opaque),"no global replacement");
    Lang.en=false;
    check(Lang.t("现金").equals("现金"),"Chinese fallback");
    System.out.println("PASS: all 8 follow-type and explicit identities; 102 distinct drawings, region groups "+Arrays.toString(counts)+", "+leaves+" built-in subcategory rows, bilingual search, display-only locale and date/errors.");
  }
}
