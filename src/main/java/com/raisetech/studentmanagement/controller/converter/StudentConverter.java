package com.raisetech.studentmanagement.controller.converter;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 受講生情報とコース情報を突き合わせ、レスポンス用の {@link StudentDetail} に変換する。
 *
 * <p>DBからは受講生とコースが別々のリストで返ってくる。
 * この2つを受講生ごとにまとめ直し、JSONとして返せる形にするのがこのクラスの役目。
 */
// @Component は省略できない。付けないと Bean として登録されず、
// StudentController のコンストラクタに注入できない（起動時にエラーになる）。
@Component
public class StudentConverter {

  /**
   * 受講生リストとコースリストを突き合わせ、受講生ごとに1件の {@link StudentDetail} を作る。
   *
   * <p>受講生の件数 × コースの件数の回数だけ照合が走る。
   * 件数が増えた場合は、コース側を studentId でグループ化してから引く形に変える余地がある。
   */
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
