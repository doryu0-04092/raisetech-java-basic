package org.example;

import java.util.ArrayList;
import java.util.List;

public class StudentManager {

  private final List<Student> studentList = new ArrayList<>();

  public void add(Student student) {
    studentList.add(student);
  }

  public Student search(String name) {
    for (Student student : studentList) {
      if (student.getName().equals(name)) {
        return student;
      }
    }
    return null;
  }

  public boolean remove(String name) {
    Student found = search(name);
    if (found == null) {
      return false;
    }
    studentList.remove(found);
    return true;
  }

  public double average() {
    if (studentList.isEmpty()) {
      return 0.0;
    }
    int sum = 0;
    for (Student student : studentList) {
      sum += student.getScore();
    }
    return (double) sum / studentList.size();
  }

  public List<Student> getStudentList() {
    return List.copyOf(studentList);
  }
}
