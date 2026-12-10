package com.raisetech.studentmanagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.exception.DuplicateEmailException;
import com.raisetech.studentmanagement.exception.StudentCourseNotFoundException;
import com.raisetech.studentmanagement.exception.StudentIdMismatchException;
import com.raisetech.studentmanagement.exception.StudentNotFoundException;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.repository.StudentRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * StudentService のテストです。
 *
 * <p><b>このクラスが検証するのは「経路」だけです。</b>
 * リポジトリとコンバーターはモックなので、SQLの正しさも詰め替えの正しさも見ていません。
 * それぞれ RepositoryTest と ConverterTest の担当です（ADR-0025）。
 *
 * <p>見ているのは次の3つです。
 * <ul>
 *   <li>リポジトリとコンバーターが、正しい引数で、正しい回数呼ばれたか</li>
 *   <li>サーバーが決める値（ID・削除フラグ・日付）が正しく設定されたか</li>
 *   <li>分岐が正しい例外を投げるか</li>
 * </ul>
 *
 * <p><b>ここで検証できないこと。</b>
 * {@code @Transactional} は Spring のプロキシが作る仕組みなので、モックで組んだ
 * このテストでは何もしていません。例外が飛んだときにDBがロールバックされることは
 * <b>結合テストが入るまで検証できません</b>（ADR-0028 で実測した内容）。
 * また {@code @Valid} も同じ理由で効きません。入力検証はコントローラー層の担当です。
 */
@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

  @Mock
  private StudentRepository repository;

  @Mock
  private StudentDetailConverter converter;

  @Captor
  private ArgumentCaptor<Student> studentCaptor;

  @Captor
  private ArgumentCaptor<StudentCourse> courseCaptor;

  private StudentService sut;

  @BeforeEach
  void setUp() {
    // @BeforeEach なのでテストメソッドごとに作り直される。
    // モックの呼び出し履歴もテストごとにリセットされる。
    sut = new StudentService(repository, converter);
  }

  // ------------------------------------------------------------------
  // searchStudentList（全件検索）
  // ------------------------------------------------------------------

  @Test
  void 受講生詳細の一覧検索_リポジトリとコンバーターが適切に呼び出せていること() {
    // 事前準備：目印を付けたインスタンスを仕込む
    List<Student> studentList = new ArrayList<>();
    List<StudentCourse> studentCourseList = new ArrayList<>();
    List<StudentDetail> expected = new ArrayList<>();

    when(repository.searchStudentList()).thenReturn(studentList);
    when(repository.searchStudentCourseList()).thenReturn(studentCourseList);
    when(converter.convertStudentDetails(studentList, studentCourseList)).thenReturn(expected);

    // 実行
    List<StudentDetail> actual = sut.searchStudentList();

    // 検証：入口から中への配線
    verify(repository, times(1)).searchStudentList();
    verify(repository, times(1)).searchStudentCourseList();
    verify(converter, times(1)).convertStudentDetails(studentList, studentCourseList);

    // 検証：中から出口への配線。コンバーターの戻り値を「そのまま」返したか。
    // isSameAs は同一インスタンスかを見る。assertEquals だと expected が空リストのとき、
    // サービスが詰め替えて返しても ArrayList.equals が中身で判定して通ってしまう。
    assertThat(actual).isSameAs(expected);
  }

  // ------------------------------------------------------------------
  // searchStudent（1件検索）
  // ------------------------------------------------------------------

  @Test
  void 受講生詳細の検索_受講生が存在する場合はコース情報と組み合わせて返すこと() {
    Student student = new Student();
    student.setId("id-1");
    List<StudentCourse> studentCourses = List.of(new StudentCourse());

    when(repository.searchStudent("id-1")).thenReturn(student);
    when(repository.searchStudentCourses("id-1")).thenReturn(studentCourses);

    StudentDetail actual = sut.searchStudent("id-1");

    // サービスはテストが渡した student をそのまま詰めている。だから同一インスタンスで検証する。
    // assertEquals でも通るが、それは参照が同じだからで「中身を比べた」わけではない。
    // 中身を比べる必要が出るのは ConverterTest のように別々に組み立てたものを比較する場合で、
    // そのときは equals が無いので usingRecursiveComparison() を使う。
    assertThat(actual.getStudent()).isSameAs(student);
    assertThat(actual.getStudentCourses()).isSameAs(studentCourses);
  }

  @Test
  void 受講生詳細の検索_受講生が存在しない場合はStudentNotFoundExceptionを投げること() {
    when(repository.searchStudent("missing")).thenReturn(null);

    StudentNotFoundException actual =
        assertThrows(StudentNotFoundException.class, () -> sut.searchStudent("missing"));

    assertThat(actual.getStudentId()).isEqualTo("missing");

    // 例外で止まるので、コース検索まで進んでいないこと。
    // 否定の検証なので引数は anyString() で広く取る。"missing" に固定すると、
    // 別の引数で呼ばれていた場合に見逃す。
    verify(repository, never()).searchStudentCourses(anyString());
  }

  // ------------------------------------------------------------------
  // registerStudent（登録）
  // ------------------------------------------------------------------

  @Test
  void 受講生詳細の登録_IDが採番され削除フラグがfalseで登録されること() {
    Student student = new Student();
    student.setEmail("a@example.com");
    student.setIsDeleted(true);        // 送られてきても無視されるべき値

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(new ArrayList<>());

    when(repository.countLivingStudentsByEmail("a@example.com", null)).thenReturn(0);

    sut.registerStudent(studentDetail);

    // ArgumentCaptor でリポジトリに渡された値を取り出して中身を見る
    verify(repository, times(1)).registerStudent(studentCaptor.capture());
    Student captured = studentCaptor.getValue();

    assertThat(captured.getId()).isNotNull();
    assertThat(captured.getId()).hasSize(36);          // UUIDの文字数
    assertThat(captured.getIsDeleted()).isFalse();     // 送られた true を無視したこと
  }

  @Test
  void 受講生詳細の登録_メールアドレスが重複している場合はDuplicateEmailExceptionを投げること() {
    Student student = new Student();
    student.setEmail("taken@example.com");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(new ArrayList<>());

    // 登録時は自分自身が存在しないので excludeId は null
    when(repository.countLivingStudentsByEmail("taken@example.com", null)).thenReturn(1);

    DuplicateEmailException actual =
        assertThrows(DuplicateEmailException.class, () -> sut.registerStudent(studentDetail));

    assertThat(actual.getEmail()).isEqualTo("taken@example.com");

    // 重複判定で止まるので、登録に進んでいないこと
    verify(repository, never()).registerStudent(any());
    verify(repository, never()).registerStudentCourse(any());

    // ID採番は重複チェックより後ろにあるので、採番もされていないこと
    assertThat(student.getId()).isNull();
  }

  @Test
  void 受講生詳細の登録_メールアドレスがnullの場合は重複チェックをせず登録に進むこと() {
    // email を設定しない。サービスは null を重複チェックの対象外にしている。
    // API経由では @NotBlank があるため到達しないが、サービスは
    // コントローラーの検証に依存しない形にしてある。
    Student student = new Student();

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(new ArrayList<>());

    sut.registerStudent(studentDetail);

    verify(repository, never()).countLivingStudentsByEmail(any(), any());
    verify(repository, times(1)).registerStudent(student);
  }

  @Test
  void 受講生詳細の登録_コース情報がnullの場合はコース登録をせず入力をそのまま返すこと() {
    Student student = new Student();
    student.setEmail("a@example.com");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(null);

    when(repository.countLivingStudentsByEmail("a@example.com", null)).thenReturn(0);

    StudentDetail actual = sut.registerStudent(studentDetail);

    verify(repository, times(1)).registerStudent(student);
    verify(repository, never()).registerStudentCourse(any());

    // 入力をそのまま返している
    assertThat(actual).isSameAs(studentDetail);
  }

  @Test
  void 受講生詳細の登録_コース情報にIDと受講生IDと受講期間が設定されること() {
    Student student = new Student();
    student.setEmail("a@example.com");

    StudentCourse courseA = new StudentCourse();
    courseA.setCourseName("Javaコース");
    StudentCourse courseB = new StudentCourse();
    courseB.setCourseName("AWSコース");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(courseA, courseB));

    when(repository.countLivingStudentsByEmail("a@example.com", null)).thenReturn(0);

    // サービスは LocalDate.now() を内部で呼ぶ。固定できないので挟み撃ちにする。
    // 実行の直前と直後の日付を取れば、日付が変わる瞬間に実行されても落ちない。
    LocalDate before = LocalDate.now();
    sut.registerStudent(studentDetail);
    LocalDate after = LocalDate.now();

    verify(repository, times(2)).registerStudentCourse(courseCaptor.capture());
    List<StudentCourse> captured = courseCaptor.getAllValues();
    assertThat(captured).hasSize(2);

    for (StudentCourse course : captured) {
      assertThat(course.getId()).hasSize(36);                      // UUIDが採番された
      assertThat(course.getStudentId()).isEqualTo(student.getId()); // 採番後の受講生IDと一致
      assertThat(course.getStartDate()).isBetween(before, after);   // 実行日
      assertThat(course.getEndDate())
          .isEqualTo(course.getStartDate().plusYears(1));           // 1年後
    }

    // コースIDを使い回していないこと
    assertThat(captured.get(0).getId()).isNotEqualTo(captured.get(1).getId());

    // 受講開始日はループの外で1回だけ決めているので、全件で同じ値になること
    assertThat(captured.get(0).getStartDate()).isEqualTo(captured.get(1).getStartDate());
  }

  // ------------------------------------------------------------------
  // updateStudent（更新）
  // ------------------------------------------------------------------

  @Test
  void 受講生詳細の更新_受講生とコース情報が更新されること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-1");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(1);
    when(repository.updateStudentCourse(course)).thenReturn(1);

    sut.updateStudent(studentDetail);

    // 重複チェックに「自分のID」を除外対象として渡していること。
    // 自分のメールをそのまま送っても409にならないのはこのため。
    // 実際に除外されるかはSQLの責任なので RepositoryTest の担当。
    verify(repository, times(1)).countLivingStudentsByEmail("a@example.com", "id-1");
    verify(repository, times(1)).updateStudent(student);
    verify(repository, times(1)).updateStudentCourse(course);
  }

  @Test
  void 受講生詳細の更新_他人のコースを指定した場合はStudentIdMismatchExceptionを投げること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-2");        // 他人の受講生ID

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    StudentIdMismatchException actual =
        assertThrows(StudentIdMismatchException.class, () -> sut.updateStudent(studentDetail));

    assertThat(actual.getCourseId()).isEqualTo("course-1");
    assertThat(actual.getExpectedStudentId()).isEqualTo("id-1");
    assertThat(actual.getActualStudentId()).isEqualTo("id-2");

    // 所有者チェックが最初にあるので、重複チェックにも更新にも到達していないこと。
    // これは「400 が 409 より優先される」より強い主張になる。
    // メール重複（409）の判定そのものが実行されないので、メールが重複していようが
    // いまいが、結果は必ず 400 になる。
    //
    // 所有者チェック（400）が先に来る理由は ADR-0029 にある。
    // リクエスト単体で判断できる検証を、DBの状態が必要な検証より先に行う。
    verify(repository, never()).countLivingStudentsByEmail(any(), any());
    verify(repository, never()).updateStudent(any());
    verify(repository, never()).updateStudentCourse(any());
  }

  @Test
  void 受講生詳細の更新_コースの受講生IDがnullの場合は違反とせずサーバーが埋めること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    // studentId を設定しない。クライアントは送らなくてよい（サーバーが埋める）。

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(1);
    when(repository.updateStudentCourse(course)).thenReturn(1);

    sut.updateStudent(studentDetail);

    // 所有者チェックで落とさず、サーバー側で受講生IDを埋めたこと
    verify(repository, times(1)).updateStudentCourse(courseCaptor.capture());
    assertThat(courseCaptor.getValue().getStudentId()).isEqualTo("id-1");
  }

  @Test
  void 受講生詳細の更新_受講生IDがnullの場合は所有者チェックをスキップすること() {
    // 比較相手が無いので所有者チェックを行わない（ADR-0020 Q6）。
    // 実装 228 行目の明示的なスキップを検証する。
    Student student = new Student();   // id を設定しない
    student.setEmail("a@example.com");

    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-2");       // 食い違っているが、違反にならないこと

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    when(repository.countLivingStudentsByEmail("a@example.com", null)).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(1);
    when(repository.updateStudentCourse(course)).thenReturn(1);

    // StudentIdMismatchException が飛ばず、更新まで到達すること。
    // 実際のDBでは id = NULL は0件なので404になるが、それは副作用であって
    // 実装された分岐ではない。ここで見たいのはスキップしたことだけなので
    // 更新は成功させている。
    sut.updateStudent(studentDetail);

    verify(repository, times(1)).updateStudent(student);
  }

  @Test
  void 受講生詳細の更新_メールアドレスが重複している場合はDuplicateEmailExceptionを投げること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("taken@example.com");

    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-1");       // 所有者チェックは通す

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    when(repository.countLivingStudentsByEmail("taken@example.com", "id-1")).thenReturn(1);

    DuplicateEmailException actual =
        assertThrows(DuplicateEmailException.class, () -> sut.updateStudent(studentDetail));

    assertThat(actual.getEmail()).isEqualTo("taken@example.com");

    // 重複判定で止まるので、更新に進んでいないこと
    verify(repository, never()).updateStudent(any());
    verify(repository, never()).updateStudentCourse(any());
  }

  @Test
  void 受講生詳細の更新_該当する受講生が0件の場合はStudentNotFoundExceptionを投げること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-1");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(0);   // 更新件数0

    StudentNotFoundException actual =
        assertThrows(StudentNotFoundException.class, () -> sut.updateStudent(studentDetail));

    assertThat(actual.getStudentId()).isEqualTo("id-1");

    // 受講生が居ないので、コース更新に進んでいないこと
    verify(repository, never()).updateStudentCourse(any());
  }

  @Test
  void 受講生詳細の更新_該当するコースが0件の場合はStudentCourseNotFoundExceptionを投げること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-1");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(1);
    when(repository.updateStudentCourse(course)).thenReturn(0);   // 更新件数0

    StudentCourseNotFoundException actual =
        assertThrows(StudentCourseNotFoundException.class, () -> sut.updateStudent(studentDetail));

    assertThat(actual.getCourseId()).isEqualTo("course-1");
    assertThat(actual.getStudentId()).isEqualTo("id-1");
  }

  @Test
  void 受講生詳細の更新_コース情報がnullの場合はコース更新をせず正常終了すること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(null);

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(1);

    sut.updateStudent(studentDetail);

    verify(repository, times(1)).updateStudent(student);
    verify(repository, never()).updateStudentCourse(any());
  }

  @Test
  void 受講生詳細の更新_コースの2件目が0件だった場合は3件目に進まないこと() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    StudentCourse courseA = new StudentCourse();
    courseA.setId("course-1");
    courseA.setStudentId("id-1");
    StudentCourse courseB = new StudentCourse();
    courseB.setId("course-2");
    courseB.setStudentId("id-1");
    StudentCourse courseC = new StudentCourse();
    courseC.setId("course-3");
    courseC.setStudentId("id-1");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(courseA, courseB, courseC));

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(1);
    when(repository.updateStudentCourse(courseA)).thenReturn(1);
    when(repository.updateStudentCourse(courseB)).thenReturn(0);
    // courseC はスタブを置かない。到達しないことを下で検証する。

    StudentCourseNotFoundException actual =
        assertThrows(StudentCourseNotFoundException.class, () -> sut.updateStudent(studentDetail));

    assertThat(actual.getCourseId()).isEqualTo("course-2");

    verify(repository, times(1)).updateStudentCourse(courseA);
    verify(repository, times(1)).updateStudentCourse(courseB);
    verify(repository, never()).updateStudentCourse(courseC);

    // この時点で1件目の更新は実行済みである。整合性を保つのは @Transactional の
    // ロールバックだが、それはこの単体テストでは動いていない（結合テスト待ち）。
  }
}
