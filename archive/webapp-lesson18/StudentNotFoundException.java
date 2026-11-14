package org.example.exception;

public class StudentNotFoundException extends RuntimeException {

  public StudentNotFoundException(int id) {           // String name → int id
    super("ID " + id + " の生徒は存在しません");
  }
}
