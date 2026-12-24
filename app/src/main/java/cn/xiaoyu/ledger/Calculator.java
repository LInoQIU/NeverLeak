package cn.xiaoyu.ledger;

import java.math.BigInteger;

// The keypad supplies a single positive amount to the Rust ledger.
// Terms are integer cents. Round multiplication and division half up to a cent.
final class Calculator {
  private static final long MAX = 999_999_999_999L;
  private static final BigInteger SCALE = BigInteger.valueOf(100);
  private final String input;
  private int pos;

  private Calculator(String input) { this.input = input; }

  static long evaluate(String expression) {
    if (expression.length() > 64) throw new IllegalArgumentException("算式过长");
    Calculator c = new Calculator(expression);
    long value = c.term();
    while (c.pos < expression.length()) {
      char op = expression.charAt(c.pos++);
      if (op != '+' && op != '-') throw new IllegalArgumentException("请检查算式");
      value += (op == '+' ? 1 : -1) * c.term();
    }
    if (value <= 0) throw new IllegalArgumentException("金额必须大于 0");
    if (value > MAX) throw new IllegalArgumentException("金额超过上限");
    return value;
  }

  private long term() {
    long value = number();
    while (pos < input.length()) {
      char op = input.charAt(pos);
      if (op != '×' && op != '÷') break;
      pos++;
      long n = number();
      if (op == '÷' && n == 0) throw new IllegalArgumentException("不能除以零");
      BigInteger right = BigInteger.valueOf(n);
      BigInteger numerator = BigInteger.valueOf(value).multiply(op == '×' ? right : SCALE);
      BigInteger divisor = op == '×' ? SCALE : right;
      BigInteger result = numerator.add(divisor.shiftRight(1)).divide(divisor);
      if (result.compareTo(BigInteger.valueOf(MAX)) > 0)
        throw new IllegalArgumentException("金额超过上限");
      value = result.longValue();
    }
    return value;
  }

  private long number() {
    int start = pos;
    while (pos < input.length() && "0123456789.".indexOf(input.charAt(pos)) >= 0) pos++;
    String token = input.substring(start, pos);
    if (!token.matches("[0-9]{0,10}([.][0-9]{0,2})?") || token.isEmpty() || token.equals("."))
      throw new IllegalArgumentException("请检查金额，最多 10 位整数和 2 位小数");
    String[] parts = token.split("[.]", -1);
    String fraction = parts.length == 1 ? "00" : (parts[1] + "00").substring(0, 2);
    return Long.parseLong(parts[0] + fraction);
  }
}
