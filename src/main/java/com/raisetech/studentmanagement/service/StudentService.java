package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.repository.StudentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
// 下の「省略しているアノテーション」を有効にする場合は、対応する import も一緒に戻す。
// import org.springframework.beans.factory.annotation.Autowired;
// import org.springframework.stereotype.Component;

/**
 * 受講生情報の業務処理を担う。
 */
// @Component
// ↑ @Service はこれに「業務処理の層である」という意味を足しただけのもので、
//   Bean として登録される動きは同じ。層の役割がコードから読み取れるため @Service を使う。
@Service
public class StudentService {

  private final StudentRepository repository;

  // @Autowired
  //
  // コンストラクタが1つだけのクラスでは、Spring 4.3 以降この指定を省略できる。
  // 省略してもコンストラクタインジェクションは働くので、付けても挙動は変わらない。
  // 有効にする場合は上の import も戻す。
  public StudentService(StudentRepository repository) {
    this.repository = repository;
  }

  /**
   * 受講生を全件返す。
   *
   * <p>キャンセル（論理削除）済みの受講生も含む。絞り込みの方針は Repository 側のコメント参照。
   */
  public List<Student> searchStudentList() {
    return repository.searchStudentList();
  }

  /**
   * 受講生コース情報を全件返す。受講生との突き合わせは Converter が行う。
   */
  public List<StudentCourse> searchStudentCourseList() {
    return repository.searchStudentCourseList();
  }

  /**
   * 受講生と、その受講コース情報を新規登録する。
   *
   * <p>IDはAUTO_INCREMENTではなくUUIDなので、採番はDBではなくここで行う。
   * コース情報は受講生のIDが決まらないと紐付けられないため、受講生を先に登録する。
   *
   * <p>{@code @Transactional} が2本のINSERTをひとまとめにする。
   * コース情報の登録で落ちたとき、受講生だけが登録された状態を残さないため。
   *
   * <p>戻り値を {@code void} から {@link StudentDetail} へ変更した。
   * 引数のオブジェクトに採番済みのIDと日付を書き込んでいるので、それをそのまま返せば
   * 呼び出し側（REST APIのレスポンス）が採番結果を受け取れる。
   */
  // @Transactional は省略できない。付けないとINSERTが1本ずつ別のトランザクションで
  // コミットされ、途中で落ちたときに受講生だけが残る。
  @Transactional
  public StudentDetail registerStudent(StudentDetail studentDetail) {
    Student student = studentDetail.getStudent();
    student.setId(UUID.randomUUID().toString());
    repository.registerStudent(student);

    if (studentDetail.getStudentCourses() == null) {
      return studentDetail;
    }

    // 受講開始日は登録時点、受講修了予定日はその1年後とする（リクエストでは受け取らない）。
    LocalDateTime startDate = LocalDateTime.now();

    for (StudentCourse studentCourse : studentDetail.getStudentCourses()) {
      studentCourse.setId(UUID.randomUUID().toString());
      // リクエストのJSONに入っているのはコース名だけなので、残り3項目はここで埋める。
      studentCourse.setStudentId(student.getId());
      studentCourse.setStartDate(startDate);
      studentCourse.setEndDate(startDate.plusYears(1));
      repository.registerStudentCourse(studentCourse);
    }

    return studentDetail;
  }

  /**
   * 受講生1人とそのコース情報を、IDで検索する。
   *
   * <p>GET /student/{id} の応答に使う。
   *
   * <p>一覧表示では全件取得してConverterで突き合わせているが、
   * ここは1人分なのでDBに2回問い合わせて組み立てる。
   * 1回のJOINにまとめる余地はある（未対応）。
   */
  public StudentDetail searchStudent(String id) {
    Student student = repository.searchStudent(id);
    // 未対応: 該当なしのとき repository は null を返すため、次行で NullPointerException になり
    // 500 が返る。本来は 404 を返すべき。docs/adr/0009-partial-update-handling.md 参照。
    // また student.getId() は引数の id と同じ値なので、id をそのまま渡せば足りる。
    List<StudentCourse> studentCourses = repository.searchStudentCourses(student.getId());

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(studentCourses);
    return studentDetail;
  }

  /**
   * 受講生とそのコース情報を更新する。
   *
   * <p>登録と違いIDは採番しない。リクエストのJSONに入っているIDで対象を特定する。
   * 2本のUPDATEをまとめるため {@code @Transactional} を付ける。
   *
   * <p>未対応: 対象が0件でも例外にならず成功扱いになる。存在しないIDを送っても
   * 200 が返る。また項目が欠けたJSONを弾いていない。
   * いずれも docs/adr/0009-partial-update-handling.md 参照。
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
