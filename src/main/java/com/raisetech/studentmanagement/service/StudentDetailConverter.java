package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 受講生とコース情報から受講生詳細を組み立てるコンバーターです。
 */
// public を付けていないため同じパッケージ（service）からしか参照できない。
// 他の層から使う必要が出たら public にする。
@Component
class StudentDetailConverter {

  /**
   * 受講生に紐づくコース情報をマッピングします。
   * コース情報は受講生に対して複数存在するので、ループを回して受講生詳細情報を組み立てます。
   *
   * @param students 受講生一覧
   * @param studentCourses 受講生のコース情報一覧
   * @return 受講生詳細情報のリスト
   */
  public List<StudentDetail> convertStudentDetails(List<Student> students,
      List<StudentCourse> studentCourses) {
    return students.stream()
        .map(student -> {
          StudentDetail studentDetail = new StudentDetail();
          studentDetail.setStudent(student);

          studentDetail.setStudentCourses(studentCourses.stream()
              .filter(studentCourse -> student.getId().equals(studentCourse.getStudentId()))
              .toList());

          return studentDetail;
        })
        .toList();
  }
}
