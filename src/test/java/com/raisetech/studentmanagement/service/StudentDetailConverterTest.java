package com.raisetech.studentmanagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.CourseStatus;
import com.raisetech.studentmanagement.model.CourseStatusValue;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link StudentDetailConverter} のテストです。
 *
 * <p>突き合わせの誤りは例外にならず、コース情報が欠けたレスポンスとして出ます。
 */
class StudentDetailConverterTest {

  private final StudentDetailConverter sut = new StudentDetailConverter();

  private Student 受講生(String id) {
    Student student = new Student();
    student.setId(id);
    return student;
  }

  private StudentCourse コース(String id, String studentId) {
    StudentCourse course = new StudentCourse();
    course.setId(id);
    course.setStudentId(studentId);
    return course;
  }

  @Test
  void 受講生ごとに自分のコースだけを紐づけること() {
    List<Student> students = List.of(受講生("s1"), 受講生("s2"));
    List<StudentCourse> courses = List.of(
        コース("c1", "s1"),
        コース("c2", "s2"),
        コース("c3", "s1"));

    List<StudentDetail> actual = sut.convertStudentDetails(students, courses, List.of());

    assertThat(actual).hasSize(2);

    assertThat(actual.get(0).getStudent()).isSameAs(students.get(0));
    assertThat(actual.get(0).getStudentCourses())
        .extracting(StudentCourse::getId)
        .containsExactly("c1", "c3");

    assertThat(actual.get(1).getStudent()).isSameAs(students.get(1));
    assertThat(actual.get(1).getStudentCourses())
        .extracting(StudentCourse::getId)
        .containsExactly("c2");
  }

  // 一覧検索ではコース側を全件引くため、削除済みの受講生のコースも渡ってくる。
  // 受講生側で絞られてレスポンスに出ないことが、除外ルールを students 側の
  // 1箇所に持たせられる根拠になっている（StudentRepository の Javadoc）。
  @Test
  void 受講生に紐づかないコースを捨てること() {
    List<StudentDetail> actual = sut.convertStudentDetails(
        List.of(受講生("s1")),
        List.of(コース("c1", "s1"), コース("c2", "削除済みの受講生")),
        List.of());

    assertThat(actual.get(0).getStudentCourses())
        .extracting(StudentCourse::getId)
        .containsExactly("c1");
  }

  @Test
  void コースが0件の受講生には空のリストを渡すこと() {
    List<StudentDetail> actual = sut.convertStudentDetails(
        List.of(受講生("s1")),
        List.of(コース("c1", "s2")),
        List.of());

    assertThat(actual).hasSize(1);
    assertThat(actual.get(0).getStudentCourses()).isEmpty();
  }

  @Test
  void 受講生が0件なら空のリストを返すこと() {
    assertThat(sut.convertStudentDetails(
        List.of(), List.of(コース("c1", "s1")), List.of())).isEmpty();
  }

  @Test
  void コースが0件でも受講生を返すこと() {
    List<StudentDetail> actual =
        sut.convertStudentDetails(List.of(受講生("s1")), List.of(), List.of());

    assertThat(actual).hasSize(1);
    assertThat(actual.get(0).getStudentCourses()).isEmpty();
  }

  // 受講生のIDが null だと student.getId().equals(...) で落ちる。
  // DBが NOT NULL なので検索経路では起こらないが、実装が null 安全でないことを記録する。
  @Test
  void 受講生のIDがnullの場合はNullPointerExceptionになること() {
    assertThatThrownBy(() -> sut.convertStudentDetails(
        List.of(受講生(null)),
        List.of(コース("c1", "s1")),
        List.of()))
        .isInstanceOf(NullPointerException.class);
  }

  // コース側の受講生IDが null でも落ちないこと。equals の呼び出し元が
  // 受講生側なので、引数が null でも false になるだけである。
  @Test
  void コースの受講生IDがnullの場合は紐づけずに捨てること() {
    List<StudentDetail> actual = sut.convertStudentDetails(
        List.of(受講生("s1")),
        List.of(コース("c1", null)),
        List.of());

    assertThat(actual.get(0).getStudentCourses()).isEmpty();
  }

  // ===== 受講状態の紐づけ（ADR-0035）=====

  private CourseStatus 状態(String id, String courseId, CourseStatusValue status) {
    CourseStatus courseStatus = new CourseStatus();
    courseStatus.setId(id);
    courseStatus.setCourseId(courseId);
    courseStatus.setStatus(status);
    return courseStatus;
  }

  // 状態は受講生IDを持たない。コース経由で辿れているかを見る。
  // 他人のコースの状態が混ざると、別の受講生の進行状況が漏れる。
  @Test
  void 受講生ごとに自分のコースの状態だけを紐づけること() {
    List<StudentDetail> actual = sut.convertStudentDetails(
        List.of(受講生("s1"), 受講生("s2")),
        List.of(コース("c1", "s1"), コース("c2", "s2"), コース("c3", "s1")),
        List.of(
            状態("t1", "c1", CourseStatusValue.受講中),
            状態("t2", "c2", CourseStatusValue.仮登録),
            状態("t3", "c3", CourseStatusValue.受講終了)));

    assertThat(actual.get(0).getCourseStatuses())
        .extracting(CourseStatus::getCourseId)
        .containsExactly("c1", "c3");
    assertThat(actual.get(1).getCourseStatuses())
        .extracting(CourseStatus::getCourseId)
        .containsExactly("c2");
  }

  // コース1件につき状態1行はDBの一意制約が保証するが、SQLを直接叩けば
  // 状態の無いコースを作れる。そのときコースごと落とすと、
  // レスポンスからコース自体が消えて原因を追えなくなる。
  @Test
  void 状態の無いコースがあってもコースは残ること() {
    List<StudentDetail> actual = sut.convertStudentDetails(
        List.of(受講生("s1")),
        List.of(コース("c1", "s1"), コース("c2", "s1")),
        List.of(状態("t1", "c1", CourseStatusValue.受講中)));

    assertThat(actual.get(0).getStudentCourses()).hasSize(2);
    assertThat(actual.get(0).getCourseStatuses())
        .extracting(CourseStatus::getCourseId)
        .containsExactly("c1");
  }

  // 突き合わせに Set を使っているため、そのまま出すと順番が決まらない。
  // 並びが安定しないとレスポンスが呼ぶたびに変わり、クライアント側で
  // 「同じ条件なのに並びが違う」という再現しない不具合になる。
  @Test
  void 状態がコースIDの昇順で並ぶこと() {
    List<StudentDetail> actual = sut.convertStudentDetails(
        List.of(受講生("s1")),
        List.of(コース("c3", "s1"), コース("c1", "s1"), コース("c2", "s1")),
        List.of(
            状態("t3", "c3", CourseStatusValue.受講終了),
            状態("t1", "c1", CourseStatusValue.仮登録),
            状態("t2", "c2", CourseStatusValue.受講中)));

    assertThat(actual.get(0).getCourseStatuses())
        .extracting(CourseStatus::getCourseId)
        .containsExactly("c1", "c2", "c3");
  }

  // null ではなく空のリストにしないと、レスポンスで courseStatuses が
  // null になり、クライアント側が配列として扱えない。
  @Test
  void 状態が空のリストなら空のリストを返すこと() {
    List<StudentDetail> actual = sut.convertStudentDetails(
        List.of(受講生("s1")),
        List.of(コース("c1", "s1")),
        List.of());

    assertThat(actual.get(0).getCourseStatuses()).isEmpty();
  }
}
