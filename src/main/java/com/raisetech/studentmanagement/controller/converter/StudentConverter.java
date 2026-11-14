package com.raisetech.studentmanagement.controller.converter;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 受講生情報とコース情報を突き合わせ、画面表示用の StudentDetail に変換する。
 */
@Component
public class StudentConverter {

  public List<StudentDetail> convertStudentDetails(List<Student> students,
      List<StudentCourse> studentCourses) {
    return students.stream()
        .map(student -> {
          StudentDetail studentDetail = new StudentDetail();
          studentDetail.setStudent(student);

          // この受講生のIDと一致するコースだけを集める。
          studentDetail.setStudentCourses(studentCourses.stream()
              .filter(studentCourse -> student.getId().equals(studentCourse.getStudentId()))
              .toList());

          return studentDetail;
        })
        .toList();
  }
}
