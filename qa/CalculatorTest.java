package app.neverleak.android;

public final class CalculatorTest {
  static void check(String input, long cents) {
    if (Calculator.evaluate(input) != cents) throw new AssertionError(input);
  }

  public static void main(String[] args) {
    check("12.30+4×2-1.05", 1925);
    check("1÷3", 33);
    check("0.01×0.5", 1);
    check("9999999999.99×1", 999999999999L);
    check(".5+0.5", 100);
    check("10-3-2", 500);
    for (String bad : new String[]{"", "1÷0", "1+", "0.123", "1.2.3", "1-2", "0", "-1",
        "1++2", "9999999999.99+0.01", "9999999999.99×9999999999.99", "2abc"}) {
      try {
        Calculator.evaluate(bad);
        throw new AssertionError(bad);
      } catch (IllegalArgumentException expected) {}
    }
    System.out.println("CalculatorTest OK");
  }
}
