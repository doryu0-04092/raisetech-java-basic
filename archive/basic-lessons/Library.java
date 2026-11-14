package org.example;

import java.util.ArrayList;
import java.util.List;

public class Library {

  private final List<Book> bookList = new ArrayList<>();

  public void add(Book book) {
    bookList.add(book);
  }

  public List<Book> getBookList() {
    return List.copyOf(bookList);
  }

  public List<Book> searchByTitle(String keyword) {
    List<Book> result = new ArrayList<>();
    for (Book book : bookList) {
      if (book.getTitle().contains(keyword)) {
        result.add(book);
      }
    }
    return result;
  }

  public List<Book> searchByAuthor(String keyword) {
    List<Book> result = new ArrayList<>();
    for (Book book : bookList) {
      if (book.getAuthor().contains(keyword)) {
        result.add(book);
      }
    }
    return result;
  }

  public Book searchByNumber(int number) {
    for (Book book : bookList) {
      if (book.getNumber() == number) {
        return book;
      }
    }
    return null;
  }
}
