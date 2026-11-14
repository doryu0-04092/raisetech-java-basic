package org.example;

import java.util.Scanner;

public class Calculator {

  public static void main(String[] args) {
    Scanner scanner = new Scanner(System.in);

    System.out.print("1番目の数字を入力してください: ");
    String firstInput = scanner.nextLine().strip();

    System.out.print("演算子を入力してください (+, -, *, /): ");
    String operator = scanner.nextLine().strip();

    System.out.print("2番目の数字を入力してください: ");
    String secondInput = scanner.nextLine().strip();

    try {
      int first = Integer.parseInt(firstInput);
      int second = Integer.parseInt(secondInput);
      int result = calculate(first, operator, second);
      System.out.println("計算結果: " + first + " " + operator + " " + second + " = " + result);
    } catch (NumberFormatException e) {
      System.out.println("数字として読み取れません: " + e.getMessage());
    } catch (ArithmeticException e) {
      System.out.println("0 で割ることはできません");
    } catch (IllegalArgumentException e) {
      System.out.println(e.getMessage());
    }
  }

  private static int calculate(int first, String operator, int second) {
    switch (operator) {
      case "+":
        return first + second;
      case "-":
        return first - second;
      case "*":
        return first * second;
      case "/":
        return first / second;
      default:
        throw new IllegalArgumentException("演算子が正しくありません: " + operator);
    }
  }
}
