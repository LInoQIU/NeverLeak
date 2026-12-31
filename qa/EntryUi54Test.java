package app.neverleak.android;
import java.util.*;
public final class EntryUi54Test {
 private static int checks;
 private static void ck(boolean b){++checks;if(!b)throw new AssertionError("case "+checks);}
 public static void main(String[] args){
  for(boolean diff:new boolean[]{false,true}) for(boolean exact:new boolean[]{true,false}) {
   ck(!EntryUi54.showMatchOptions("",exact,diff));
   ck(EntryUi54.showMatchOptions("coffee",exact,diff)==(diff||exact));
  }
  List<String> ids=Arrays.asList("餐饮·饮品","餐饮·外卖","餐饮·早餐","餐饮·午餐","餐饮·晚餐","餐饮·咖啡","餐饮·@custom","餐饮·夜宵");
  for(int mask=0;mask<256;mask++){
   List<String> visible=new ArrayList<>();for(int i=0;i<8;i++)if((mask&(1<<i))!=0)visible.add(ids.get(i));
   for(boolean ordered:new boolean[]{true,false}){
    var choice=EntryUi54.inlineChoices("餐饮",List.of("曾选"),visible,!ordered);
    ck(choice.size()<=6&&choice.iterator().next().equals("曾选"));
    ck(choice.stream().skip(1).allMatch(d->visible.contains("餐饮·"+d)));
    if(ordered)ck(new ArrayList<>(choice).subList(1,choice.size()).equals(visible.stream().limit(5).map(s->s.substring(3)).collect(java.util.stream.Collectors.toList())));
    if(!ordered&&visible.contains("餐饮·早餐"))ck(new ArrayList<>(choice).get(1).equals("早餐"));
   }
  }
  ck(EntryUi54.inlineChoices("旅行",List.of(),List.of("餐饮·外卖","旅行·","旅行·@custom"),true).equals(new LinkedHashSet<>(List.of("@custom"))));
  System.out.println("PASS EntryUi54Test: "+checks+" policy checks");
 }
}
