package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 受講生とコース情報から受講生詳細を組み立てるコンバーターです。
 *
 * <p>package-private です。他の層から使う必要が出たら public にします（ADR-0011）。
 */
@Component
class StudentDetailConverter {

  /**
   * 受講生に紐づくコース情報をマッピングします。
   *
   * <p>受講生に紐づかないコースは捨てます。一覧検索ではコース側を全件引くため、
   * 削除済みの受講生のコースも渡ってきます。ここで絞られることが、
   * 除外ルールを {@code students} 側の1箇所に持たせられる根拠です。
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
