package org.example;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class Main {

  public static void main(String[] args) {
    List<String> studentNameList = List.of("田中", "井之上", "城ケ崎", "佐藤", "工藤", "高木",
        "北条", "大久保", "佐々木", "一瀬");
    for (String name : studentNameList) {
      if (name.length() >= 3) {
        System.out.println(name);
      }
    }

    Map<Integer, String> studentNameMap = new HashMap<>();
    studentNameMap.put(1, "田中");
    studentNameMap.put(2, "井之上");
    studentNameMap.put(3, "城ケ崎");
    studentNameMap.put(4, "佐藤");
    studentNameMap.put(5, "工藤");
    studentNameMap.put(6, "高木");
    studentNameMap.put(7, "北条");
    studentNameMap.put(8, "大久保");
    studentNameMap.put(9, "佐々木");
    studentNameMap.put(10, "一瀬");

    studentNameMap.keySet().removeIf(key -> key % 2 == 0);

    for (Map.Entry<Integer, String> entry : studentNameMap.entrySet()) {
      System.out.println(entry.getKey() + " : " + entry.getValue());
    }

    String names = studentNameList.stream()
        .filter(name -> name.length() >= 2)
        .collect(Collectors.joining(","));
    System.out.println(names);

    List<Integer> numberList = List.of(12, 7, 3, 40, 25, 18, 9, 31, 6, 55);

    double average = numberList.stream()
        .mapToInt(Integer::intValue)
        .filter(number -> number % 2 != 0)
        .average()
        .orElse(0);
    System.out.println(average);
  }
}


