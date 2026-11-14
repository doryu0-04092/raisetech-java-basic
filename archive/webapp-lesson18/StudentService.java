package org.example.service;

import java.util.List;
import org.example.exception.StudentNotFoundException;
import org.example.model.Student;
import org.example.repository.StudentRepository;
import org.springframework.stereotype.Service;

@Service
public class StudentService {

  private final StudentRepository repository;

  public StudentService(StudentRepository repository) {
    this.repository = repository;
  }

  public List<Student> findAll() {                    // 変更なし
    return repository.findAll();
  }

  public Student register(String name, int score) {   // 変更なし
    Student student = new Student(name, score);
    repository.save(student);                         // save の中で id が採番されて student に入る
    return student;
  }

  public Student updateScore(int id, int score) {     // String name → int id
    Student student = repository.findById(id);
    if (student == null) {
      throw new StudentNotFoundException(id);
    }
    repository.updateScore(id, score);                // ★追加：UPDATE文を発行（メモリ版では不要だった）
    student.setScore(score);                          // 返す値を最新にする（保存はもう済んでいる）
    return student;
  }

  public void delete(int id) {                        // String name → int id
    if (!repository.deleteById(id)) {                 // ★「行数」が出てこなくなった
      throw new StudentNotFoundException(id);
    }
  }

  public double averageScore() {                      // 変更なし
    List<Student> studentList = repository.findAll();
    if (studentList.isEmpty()) {
      return 0.0;
    }
    int sum = 0;
    for (Student student : studentList) {
      sum += student.getScore();
    }
    return (double) sum / studentList.size();
  }
}
