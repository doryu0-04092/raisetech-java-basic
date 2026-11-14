package org.example;

import java.util.List;
import java.util.Scanner;

public class StudentMenu {

  public static void main(String[] args) {
    Scanner scanner = new Scanner(System.in);
    StudentManager manager = new StudentManager();

    while (true) {
      printMenu();
      String choice = scanner.nextLine().strip();

      switch (choice) {
        case "1":
          addStudent(scanner, manager);
          break;
        case "2":
          removeStudent(scanner, manager);
          break;
        case "3":
          updateScore(scanner, manager);
          break;
        case "4":
          printAverage(manager);
          break;
        case "5":
          printAll(manager);
          break;
        case "6":
          System.out.println("プログラムを終了します。");
          return;
        default:
          System.out.println("1〜6 の数字を入力してください。");
      }
    }
  }

  private static void printMenu() {
    System.out.println();
    System.out.println("1. 学生を追加");
    System.out.println("2. 学生を削除");
    System.out.println("3. 点数を更新");
    System.out.println("4. 平均点を計算");
    System.out.println("5. 全学生の情報を表示");
    System.out.println("6. 終了");
    System.out.print("選択してください: ");
  }

  private static void addStudent(Scanner scanner, StudentManager manager) {
    String name = readName(scanner, "学生");
    if (name.isEmpty()) {
      System.out.println("姓と名の両方を入力してください。");
      return;
    }
    if (manager.search(name) != null) {
      System.out.println(name + " はすでに登録されています。");
      return;
    }

    System.out.print(name + "の点数を入力してください: ");
    String scoreInput = scanner.nextLine().strip();
    try {
      manager.add(new Student(name, parseScore(scoreInput)));
      System.out.println(name + " を追加しました。");
    } catch (IllegalArgumentException e) {
      System.out.println(e.getMessage());
    }
  }

  private static void removeStudent(Scanner scanner, StudentManager manager) {
    String name = readName(scanner, "削除する学生");
    if (name.isEmpty()) {
      System.out.println("姓と名の両方を入力してください。");
      return;
    }
    if (manager.remove(name)) {
      System.out.println(name + " を削除しました。");
    } else {
      System.out.println(name + " は登録されていません。");
    }
  }

  private static void updateScore(Scanner scanner, StudentManager manager) {
    String name = readName(scanner, "点数を更新する学生");
    if (name.isEmpty()) {
      System.out.println("姓と名の両方を入力してください。");
      return;
    }
    Student student = manager.search(name);
    if (student == null) {
      System.out.println(name + " は登録されていません。");
      return;
    }

    System.out.print(name + "の新しい点数を入力してください: ");
    String scoreInput = scanner.nextLine().strip();
    try {
      student.setScore(parseScore(scoreInput));
      System.out.println(name + " の点数を " + student.getScore() + " に更新しました。");
    } catch (IllegalArgumentException e) {
      System.out.println(e.getMessage());
    }
  }

  private static void printAverage(StudentManager manager) {
    if (manager.getStudentList().isEmpty()) {
      System.out.println("学生が登録されていません。");
      return;
    }
    System.out.println("平均点: " + manager.average() + "点");
  }

  private static void printAll(StudentManager manager) {
    List<Student> studentList = manager.getStudentList();
    if (studentList.isEmpty()) {
      System.out.println("学生が登録されていません。");
      return;
    }
    System.out.println("学生一覧:");
    for (Student student : studentList) {
      System.out.println(student);
    }
  }

  private static String readName(Scanner scanner, String label) {
    System.out.print(label + "の姓を入力してください: ");
    String lastName = scanner.nextLine().strip();
    System.out.print(label + "の名を入力してください: ");
    String firstName = scanner.nextLine().strip();
    if (lastName.isEmpty() || firstName.isEmpty()) {
      return "";
    }
    return lastName + "　" + firstName;
  }

  private static int parseScore(String input) {
    int score;
    try {
      score = Integer.parseInt(input);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("点数は数字で入力してください: " + input);
    }
    if (score < 0 || score > 100) {
      throw new IllegalArgumentException("点数は 0〜100 で入力してください: " + score);
    }
    return score;
  }
}
