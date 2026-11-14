package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.controller.converter.StudentConverter;
import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.repository.StudentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 受講生情報を扱うサービスです。 検索、登録、更新を行います。
 */
// @Component ← @Service はこれに層の意味を足したもの
@Service
public class StudentService {

  private final StudentRepository repository;
  private final StudentConverter converter;

  // @Autowired ← コンストラクタが1つなので省略可

  public StudentService(StudentRepository repository, StudentConverter converter) {
    this.repository = repository;
    this.converter = converter;
  }

  /**
   * 受講生の全件検索を行います。 キャンセル済みの受講生も含みます。
   *
   * @return 受講生（全件）
   */
  public List<StudentDetail> searchStudentList() {
    List<Student> students = repository.searchStudentList();
    List<StudentCourse> studentCourses = repository.searchStudentCourseList();
    List<StudentDetail> studentDetails = converter.convertStudentDetails(students, studentCourses);
    return studentDetails;
  }

  /**
   * 受講生のコース情報の全件検索を行います。
   *
   * @return 受講生のコース情報（全件）
   */
  public List<StudentCourse> searchStudentCourseList() {
    return repository.searchStudentCourseList();
  }

  /**
   * 受講生とそのコース情報の登録を行います。 IDはUUIDでここで採番し、受講開始日と修了予定日も登録時に設定します。
   *
   * @param studentDetail 受講生詳細
   * @return 登録した受講生詳細（採番したIDを含む）
   */
  @Transactional
  public StudentDetail registerStudent(StudentDetail studentDetail) {
    Student student = studentDetail.getStudent();
    student.setId(UUID.randomUUID().toString());
    repository.registerStudent(student);

    if (studentDetail.getStudentCourses() == null) {
      return studentDetail;
    }

    LocalDateTime startDate = LocalDateTime.now();

    for (StudentCourse studentCourse : studentDetail.getStudentCourses()) {
      studentCourse.setId(UUID.randomUUID().toString());
      studentCourse.setStudentId(student.getId());
      studentCourse.setStartDate(startDate);
      studentCourse.setEndDate(startDate.plusYears(1));
      repository.registerStudentCourse(studentCourse);
    }

    return studentDetail;
  }

  /**
   * 受講生検索です。 IDに紐づく受講生と、その受講生のコース情報を取得します。
   *
   * @param id 受講生ID
   * @return 受講生詳細
   */
  public StudentDetail searchStudent(String id) {
    Student student = repository.searchStudent(id);
    // TODO 該当なしのとき student が null になり NPE で500。404を返すようにする（ADR-0009）
    List<StudentCourse> studentCourses = repository.searchStudentCourses(student.getId());

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(studentCourses);
    return studentDetail;
  }

  /**
   * 受講生とそのコース情報の更新を行います。 キャンセルフラグの更新もここで行います。
   *
   * @param studentDetail 受講生詳細
   */
  // TODO 項目が欠けたJSONを弾いていない。対象0件でも成功を返す（ADR-0009）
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
