package app.neverleak.android;
import java.util.*;
public final class CardNetworksTest {
  static void check(boolean v,String msg){if(!v)throw new AssertionError(msg);}
  public static void main(String[] args){
    Set<String> ids=new HashSet<>();
    for(CardNetworks.Brand b:CardNetworks.ALL){
      check(ids.add(b.id),"unique wire ID");check(!b.zh.isBlank()&&!b.en.isBlank()&&!b.code.isBlank(),"labels");
      check(CardNetworks.get(b.id)==b,"stable look-up");Lang.en=true;check(b.title().equals(b.en),"English");Lang.en=false;check(b.title().equals(b.zh),"Chinese");
    }
    check(ids.size()==8,"eight networks");
    for(int s=0;s<8;s++)check(CardNetworks.eligible(s)==(s==1||s==7),"only debit/credit");
    List<String> original=new ArrayList<>(List.of("visa"));
    CardNetworks.Selection draft=new CardNetworks.Selection(original);
    check(draft.toggle("unionpay")&&!draft.toggle("mastercard"),"max two, no silent replacement");
    check(draft.snapshot().equals(List.of("unionpay","visa")),"stable wire order");
    check(original.equals(List.of("visa")),"original unchanged before completion/cancel");
    draft.clear();check(draft.snapshot().isEmpty()&&original.size()==1,"clear draft only");
    check(!draft.toggle("bogus"),"invalid ID rejected");
    for(String a:ids)for(String b:ids)if(!a.equals(b)){
      CardNetworks.Selection ab=new CardNetworks.Selection(List.of()),ba=new CardNetworks.Selection(List.of());
      check(ab.toggle(a)&&ab.toggle(b)&&ba.toggle(b)&&ba.toggle(a),"selection");
      check(ab.snapshot().equals(ba.snapshot()),"order doesn't create sync conflicts");
      check(ab.toggle(a)&&ab.snapshot().equals(List.of(b)),"remove one");
    }
    check(AccountIcons.get("visa")!=null && AccountIcons.suggest("Visa")==null,"keep legacy mark without promoting it to issuer");
    check(AccountIcons.resolve(1,"visa")==AccountIcons.get("visa"),"old explicit icon not rewritten");
    check(AccountIcons.resolve(1,"")==AccountIcons.get("debit"),"default stays independent");
    System.out.println("PASS: 8 networks, 56 ordered pairs, two-card limit, clear/cancel, eight types, bilingual names, legacy issuer separation");
  }
}
