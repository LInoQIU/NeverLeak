package app.neverleak.android;

import java.util.*;
import java.time.LocalDate;

public class Home53RulesTest {
  static int checks;
  static void check(boolean v){if(!v)throw new AssertionError("case "+checks);checks++;}
  public static void main(String[] args){
    LocalDate d=LocalDate.of(2028,2,28);
    for(int n=-7;n<=14;n++)check(Home53Rules.withinWeek(d.plusDays(n).toString(),d.toString(),d.plusDays(6).toString())==(n<=6));
    check(!Home53Rules.withinWeek("null",d.toString(),d.plusDays(6).toString()));
    check(!Home53Rules.withinWeek(null,d.toString(),d.plusDays(6).toString()));
    System.out.println("PASS "+checks+" assertions (leap-day upcoming window, overdue and invalid dates)");
  }
}
