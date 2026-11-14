package org.example;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Lesson10 {

  public static void main(String[] args) {
    List<String> textList = List.of(
        "apple123", "注文番号A7788", "tokyo2026", "45個入り", "code-XY9",
        "ver2.14", "サイズM", "box500g", "ID00123", "test",
        "7月8日", "price3200yen", "AB-99", "ひらがな42", "zone9",
        "item_77", "data2026/10/24", "グレードS1", "no9999", "alpha",
        "ticket12345", "重さ18kg", "Lv3", "backup_20261024", "rate0.95",
        "section8", "メモ123abc", "x1y2z3", "final", "count0"
    );

    System.out.println("数字だけ     : " + extract(textList, "\\d+"));
    System.out.println("英字だけ     : " + extract(textList, "[a-zA-Z]+"));
    System.out.println("英大文字だけ : " + extract(textList, "[A-Z]+"));
    System.out.println("日本語だけ   : " + extract(textList, "[ぁ-んァ-ヶ一-龥]+"));
    System.out.println("英数字以外   : " + extract(textList, "[^a-zA-Z0-9]+"));
  }

  private static List<String> extract(List<String> textList, String regex) {
    List<String> result = new ArrayList<>();
    Pattern pattern = Pattern.compile(regex);
    for (String text : textList) {
      for (Matcher matcher = pattern.matcher(text); matcher.find(); ) {
        result.add(matcher.group());
      }
    }
    return result;
  }
}
