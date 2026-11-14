package org.example;

public class Lesson12 {

  public static void main(String[] args) {
    Library library = new Library();
    library.add(new Book("Java入門", "田中太郎", 1));
    library.add(new Book("Java実践", "田中太郎", 2));
    library.add(new Book("データベース設計", "佐藤花子", 3));
    library.add(new Book("ネットワーク基礎", "鈴木一郎", 4));
    library.add(new Book("アルゴリズム図鑑", "佐藤花子", 5));

    System.out.println("タイトルに「Java」を含む本");
    for (Book book : library.searchByTitle("Java")) {
      System.out.println("  " + book);
    }

    System.out.println("著者が「佐藤」の本");
    for (Book book : library.searchByAuthor("佐藤")) {
      System.out.println("  " + book);
    }

    System.out.println("番号 3 の本");
    System.out.println("  " + library.searchByNumber(3));

    System.out.println("番号 99 の本");
    System.out.println("  " + library.searchByNumber(99));

    System.out.println("蔵書一覧");
    for (Book book : library.getBookList()) {
      System.out.println("  " + book);
    }
  }
}
