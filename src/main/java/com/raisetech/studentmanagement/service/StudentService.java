package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.repository.StudentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 受講生情報の業務処理を担う。
 */
@Service
public class StudentService {

  private final StudentRepository repository;

  @Autowired
  public StudentService(StudentRepository repository) {
    this.repository = repository;
  }

  public List<Student> searchStudentList() {
    return repository.searchStudentList();
  }

  public List<StudentCourse> searchStudentCourseList() {
    return repository.searchStudentCourseList();
  }

  /**
   * 受講生と、その受講コース情報を新規登録する。
   *
   * <p>IDはAUTO_INCREMENTではなくUUIDなので、採番はDBではなくここで行う。
   * コース情報は受講生のIDが決まらないと紐付けられないため、受講生を先に登録する。
   *
   * <p>@Transactional が2本のINSERTをひとまとめにする。
   * コース情報の登録で落ちたとき、受講生だけが登録された状態を残さないため。
   */
  @Transactional
  public StudentDetail registerStudent(StudentDetail studentDetail) {
    Student student = studentDetail.getStudent();
    student.setId(UUID.randomUUID().toString());
    repository.registerStudent(student);

    if (studentDetail.getStudentCourses() == null) {
      return studentDetail;
    }

    // 受講開始日は登録時点、受講修了予定日はその1年後とする（画面では入力させない）。
    LocalDateTime startDate = LocalDateTime.now();

    for (StudentCourse studentCourse : studentDetail.getStudentCourses()) {
      studentCourse.setId(UUID.randomUUID().toString());
      // 画面から来るのはコース名だけなので、残り3項目はここで埋める。
      studentCourse.setStudentId(student.getId());
      studentCourse.setStartDate(startDate);
      studentCourse.setEndDate(startDate.plusYears(1));
      repository.registerStudentCourse(studentCourse);
    }

    return studentDetail;
  }

  /**
   * 受講生1人とそのコース情報を、IDで検索する。更新画面の初期表示に使う。
   *
   * <p>一覧表示では全件取得してConverterで突き合わせているが、
   * ここは1人分なのでDBに2回問い合わせて組み立てる。
   */
  public StudentDetail searchStudent(String id) {
    Student student = repository.searchStudent(id);
    List<StudentCourse> studentCourses = repository.searchStudentCourses(student.getId());

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(studentCourses);
    return studentDetail;
  }

  /**
   * 受講生とそのコース情報を更新する。
   *
   * <p>登録と違いIDは採番しない。画面からhiddenで送られてきたIDで対象を特定する。
   * 2本のUPDATEをまとめるため @Transactional を付ける。
   */
  @Transactional
  public void updateStudent(StudentDetail studentDetail) {
    repository.updateStudent(studentDetail.getStudent());

    if (studentDetail.getStudentCourses() == null) {
      return;
    }

    for (StudentCourse studentCourse : studentDetail.getStudentCourses()) {
      repository.updateStudentCourse(studentCourse);
    }
  }
}
