package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.exception.StudentNotFoundException;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.repository.StudentRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 受講生詳細を扱うサービスです。 検索、登録、更新を行います。
 */
// @Component ← @Service はこれに層の意味を足したもの
@Service
public class StudentService {

  private final StudentRepository repository;
  private final StudentDetailConverter converter;

  // @Autowired ← コンストラクタが1つなので省略可
  public StudentService(StudentRepository repository,
      StudentDetailConverter converter) {
    this.repository = repository;
    this.converter = converter;
  }

  /**
   * 受講生詳細の一覧検索です。 全件検索を行うので、条件指定は行いません。 キャンセル済みの受講生も含みます。
   *
   * @return 受講生詳細一覧（全件）
   */
  public List<StudentDetail> searchStudentList() {
    List<Student> students = repository.searchStudentList();
    List<StudentCourse> studentCourses = repository.searchStudentCourseList();
    return converter.convertStudentDetails(students, studentCourses);
  }

  /**
   * 受講生詳細の登録を行います。 受講生と受講生コース情報を個別に登録し、受講生コース情報には
   * 受講生を紐づける値とコース開始日・コース終了日を設定します。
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

    LocalDate startDate = LocalDate.now();

    for (StudentCourse studentCourse : studentDetail.getStudentCourses()) {
      initStudentCourse(studentCourse, student, startDate);
      repository.registerStudentCourse(studentCourse);
    }

    return studentDetail;
  }

  /**
   * 受講生コース情報を登録する際の初期情報を設定します。
   * 同じ登録で作られるコースの開始日をそろえるため、開始日は呼び出し元から受け取ります。
   *
   * @param studentCourse 受講生コース情報
   * @param student 紐づけ先の受講生
   * @param startDate コース開始日
   */
  private void initStudentCourse(StudentCourse studentCourse, Student student,
      LocalDate startDate) {
    studentCourse.setId(UUID.randomUUID().toString());
    studentCourse.setStudentId(student.getId());
    studentCourse.setStartDate(startDate);
    studentCourse.setEndDate(startDate.plusYears(1));
  }

  /**
   * 受講生詳細の検索です。 IDに紐づく受講生と、その受講生のコース情報を取得します。
   *
   * @param id 受講生ID
   * @return 受講生詳細
   * @throws StudentNotFoundException 該当する受講生がいない場合
   */
  public StudentDetail searchStudent(String id) {
    Student student = repository.searchStudent(id);
    if (student == null) {
      throw new StudentNotFoundException(id);
    }
    List<StudentCourse> studentCourses = repository.searchStudentCourses(student.getId());

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(studentCourses);
    return studentDetail;
  }

  /**
   * 受講生詳細の更新を行います。 受講生と受講生コース情報をそれぞれ更新します。
   * 現段階ではキャンセルフラグ（論理削除）の更新もここで行います。
   *
   * <p>更新件数が0件のときは例外を投げます。存在しないIDを送った場合と、
   * IDを送っていない場合（{@code WHERE id = NULL}）の両方がここに入り、
   * どちらも404になります（ADR-0020 Q4・Q6）。
   *
   * @param studentDetail 受講生詳細
   * @throws StudentNotFoundException 更新対象の受講生がいない場合
   */
  // TODO 項目が欠けたJSONを弾いていない。送られなかった項目の値が消える（ADR-0009 案C）
  @Transactional
  public void updateStudent(StudentDetail studentDetail) {
    Student student = studentDetail.getStudent();
    if (repository.updateStudent(student) == 0) {
      throw new StudentNotFoundException(student.getId());
    }

    if (studentDetail.getStudentCourses() == null) {
      return;
    }

    studentDetail.getStudentCourses().forEach(repository::updateStudentCourse);
  }
}
