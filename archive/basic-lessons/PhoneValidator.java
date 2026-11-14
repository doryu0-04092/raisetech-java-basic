package org.example;

import java.util.Scanner;

public class PhoneValidator {

  private static final int LABEL = 0;
  private static final int PATTERN = 1;
  private static final int FORMAT = 2;

  // 上から順に照合し、最初に一致したルールを採用する
  // 0800 は携帯のパターンにも一致するため、携帯より上に置く
  private static final String[][] PHONE_RULES = {
      {"フリーダイヤル", "0120\\d{6}", "(\\d{4})(\\d{3})(\\d{3})"},
      {"フリーダイヤル", "0800\\d{7}", "(\\d{4})(\\d{3})(\\d{4})"},
      {"ナビダイヤル", "0570\\d{6}", "(\\d{4})(\\d{3})(\\d{3})"},
      {"携帯電話番号", "0[789]0\\d{8}", "(\\d{3})(\\d{4})(\\d{4})"},
  };

  public static void main(String[] args) {
    Scanner scanner = new Scanner(System.in);

    System.out.print("電話番号を入力してください (例 080-1234-5678): ");
    String input = scanner.nextLine().strip();

    if (input.isEmpty()) {
      System.out.println("番号が入力されていません。");
      return;
    }

    String digits = input.replaceAll("[-－ー−‐ 　]", "");

    for (String[] rule : PHONE_RULES) {
      if (digits.matches(rule[PATTERN])) {
        String formatted = digits.replaceAll(rule[FORMAT], "$1-$2-$3");
        System.out.println(formatted + " は有効な" + rule[LABEL] + "です。");
        return;
      }
    }

    System.out.println(input + " は無効な電話番号です。");
  }
}
