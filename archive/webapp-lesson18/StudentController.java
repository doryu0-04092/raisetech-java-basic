package org.example.controller;

import java.util.List;
import org.example.model.Student;
import org.example.service.StudentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/students")
public class StudentController {

  private final StudentService service;

  public StudentController(StudentService service) {
    this.service = service;
  }

  @GetMapping
  public List<Student> findAll() {
    return service.findAll();
  }

  @GetMapping("/average")
  public double average() {
    return service.averageScore();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Student create(@RequestParam String name, @RequestParam int score) {
    return service.register(name, score);
  }

  @PutMapping("/{id}")
  public Student update(@PathVariable int id, @RequestParam int score) {       // name → id
    return service.updateScore(id, score);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable int id) {                                       // name → id
    service.delete(id);
  }
}
