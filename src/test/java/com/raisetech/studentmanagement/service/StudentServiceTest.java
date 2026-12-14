package com.raisetech.studentmanagement.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.domain.StudentSearchCriteria;
import com.raisetech.studentmanagement.exception.DuplicateEmailException;
import com.raisetech.studentmanagement.exception.StudentCourseNotFoundException;
import com.raisetech.studentmanagement.exception.StudentNotFoundException;
import com.raisetech.studentmanagement.model.CourseStatus;
import com.raisetech.studentmanagement.model.CourseStatusValue;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.repository.StudentRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
 * {@link StudentService} のテストです。
 *
 * <p>検証するのは経路だけです。リポジトリとコンバーターはモックなので、
 * SQLの正しさも詰め替えの正しさも見ていません（ADR-0025）。
 *
 * <ul>
 *   <li>リポジトリとコンバーターが、正しい引数で、正しい回数呼ばれたか</li>
 *   <li>サーバーが決める値（ID・削除フラグ・日付）が正しく設定されたか</li>
 *   <li>分岐が正しい例外を投げるか</li>
 * </ul>
 *
 * <p><b>{@code @Transactional} は効いていません。</b> Spring のプロキシが作る
 * 仕組みなので、モックで組んだこのテストでは何もしていません。例外が飛んだときに
 * ロールバックされることは結合テストが入るまで検証できません（ADR-0028）。
 * {@code @Valid} も同じ理由で効きません。
 *
 * <p><b>API経由では作れない入力を、あえて渡しているテストがあります。</b>
 * サービス層をコントローラーの検証に依存させないためです。
 *
 * <pre>
 * student.isDeleted に値がある    StudentCreateRequest にフィールドが無い
 * student.email が null          StudentCreateRequest の @NotBlank
 * studentCourses が null         StudentDetailCreateRequest の @NotEmpty
 * </pre>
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

  @Captor
  private ArgumentCaptor<CourseStatus> statusCaptor;

  private StudentService sut;

  @BeforeEach
  void setUp() {
    // @BeforeEach なのでテストメソッドごとに作り直される。
    // モックの呼び出し履歴もテストごとにリセットされる。
    sut = new StudentService(repository, converter);
  }

  // ------------------------------------------------------------------
  // searchStudentList（条件検索。条件無しなら全件）
  // ------------------------------------------------------------------

  @Test
  void 受講生詳細の検索_リポジトリとコンバーターが適切に呼び出せていること() {
    // 事前準備：目印を付けたインスタンスを仕込む
    StudentSearchCriteria criteria = new StudentSearchCriteria();
    Student student = new Student();
    student.setId("id-1");
    List<Student> studentList = List.of(student);
    List<StudentCourse> studentCourseList = new ArrayList<>();
    List<StudentDetail> expected = new ArrayList<>();

    when(repository.searchStudents(criteria)).thenReturn(studentList);
    when(repository.searchStudentCoursesByStudentIds(List.of("id-1")))
        .thenReturn(studentCourseList);
    when(converter.convertStudentDetails(studentList, studentCourseList, List.of()))
        .thenReturn(expected);

    // 実行
    List<StudentDetail> actual = sut.searchStudentList(criteria);

    // 検証：入口から中への配線
    verify(repository, times(1)).searchStudents(criteria);
    verify(converter, times(1))
        .convertStudentDetails(studentList, studentCourseList, List.of());

    // 検証：中から出口への配線。コンバーターの戻り値を「そのまま」返したか。
    // isSameAs は同一インスタンスかを見る。assertEquals だと expected が空リストのとき、
    // サービスが詰め替えて返しても ArrayList.equals が中身で判定して通ってしまう。
    assertThat(actual).isSameAs(expected);
  }

  // コース情報は一致した受講生の分だけを引く。全件引くとフィルタした意味が無くなる。
  @Test
  void 受講生詳細の検索_一致した受講生のIDだけでコースを引くこと() {
    StudentSearchCriteria criteria = new StudentSearchCriteria();
    Student first = new Student();
    first.setId("id-1");
    Student second = new Student();
    second.setId("id-2");

    when(repository.searchStudents(criteria)).thenReturn(List.of(first, second));
    when(repository.searchStudentCoursesByStudentIds(any())).thenReturn(List.of());

    sut.searchStudentList(criteria);

    verify(repository, times(1)).searchStudentCoursesByStudentIds(List.of("id-1", "id-2"));
    // 全件を引くメソッドは使わないこと
    // 全件を引くSQLは ADR-0033 で削除した。復活させないこと
  }

  // 空のリストで IN () というSQLになり、構文エラーで落ちる。
  // 0件のときにコースを引かないことが、落ちない唯一の根拠である。
  @Test
  void 受講生詳細の検索_0件ならコースを引かずに空のリストを返すこと() {
    StudentSearchCriteria criteria = new StudentSearchCriteria();

    when(repository.searchStudents(criteria)).thenReturn(List.of());

    List<StudentDetail> actual = sut.searchStudentList(criteria);

    assertThat(actual).isEmpty();
    verify(repository, never()).searchStudentCoursesByStudentIds(any());
    verify(converter, never()).convertStudentDetails(any(), any(), any());
  }

  // ------------------------------------------------------------------
  // searchStudent（1件取得）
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
    // API経由ではこの状態を作れない。StudentCreateRequest に isDeleted フィールドが
    // 無いため、常に null で届く（ADR-0021 段階2）。サービスが入力を見ずに
    // false を入れることを固定するため、あえて true を渡している。
    student.setIsDeleted(true);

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
    // 入力の true ではなく false になったこと。レスポンスとDBを一致させる
    // （ADR-0020 Q7。段階7で見つかった食い違いの再発防止）
    assertThat(captured.getIsDeleted()).isFalse();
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

  // API経由では @NotBlank で400になり到達しない。到達した場合は呼び出し側のバグで、
  // 素通りさせるとDBの NOT NULL 違反で500になり原因が追えなくなる。
  @Test
  void 受講生詳細の登録_メールアドレスがnullの場合はNullPointerExceptionを投げること() {
    Student student = new Student();

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(new ArrayList<>());

    assertThrows(NullPointerException.class, () -> sut.registerStudent(studentDetail));

    verify(repository, never()).registerStudent(any());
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
  // updateStudent（受講生自身の更新）
  // ------------------------------------------------------------------

  @Test
  void 受講生の更新_受講生が更新されること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(1);

    sut.updateStudent(student);

    // 重複チェックに「自分のID」を除外対象として渡していること。
    // 自分のメールをそのまま送っても409にならないのはこのため。
    // 実際に除外されるかはSQLの責任なので RepositoryTest の担当。
    verify(repository, times(1)).countLivingStudentsByEmail("a@example.com", "id-1");
    verify(repository, times(1)).updateStudent(student);

    // コースには触らないこと（ADR-0022 の案B改で別のメソッドに分けた）
    verify(repository, never()).updateStudentCourse(any());
  }

  @Test
  void 受講生の更新_メールアドレスが重複している場合はDuplicateEmailExceptionを投げること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("taken@example.com");

    when(repository.countLivingStudentsByEmail("taken@example.com", "id-1")).thenReturn(1);

    DuplicateEmailException actual =
        assertThrows(DuplicateEmailException.class, () -> sut.updateStudent(student));

    assertThat(actual.getEmail()).isEqualTo("taken@example.com");

    // 重複判定で止まるので、DBを1行も書き換えていないこと（ADR-0029）
    verify(repository, never()).updateStudent(any());
  }

  @Test
  void 受講生の更新_該当する受講生が0件の場合はStudentNotFoundExceptionを投げること() {
    Student student = new Student();
    student.setId("id-1");
    student.setEmail("a@example.com");

    when(repository.countLivingStudentsByEmail("a@example.com", "id-1")).thenReturn(0);
    when(repository.updateStudent(student)).thenReturn(0);   // 更新件数0

    StudentNotFoundException actual =
        assertThrows(StudentNotFoundException.class, () -> sut.updateStudent(student));

    assertThat(actual.getStudentId()).isEqualTo("id-1");
  }

  // ------------------------------------------------------------------
  // updateStudentCourse（コース1件の更新）
  // ------------------------------------------------------------------

  @Test
  void コースの更新_コースが更新されること() {
    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-1");

    when(repository.searchStudent("id-1")).thenReturn(new Student());
    when(repository.updateStudentCourse(course)).thenReturn(1);

    sut.updateStudentCourse(course);

    verify(repository, times(1)).updateStudentCourse(course);
  }

  // コースの更新SQLは students_courses しか見ないため、受講生の生存確認を
  // ここで行わないと削除済みの受講生のコースが書き換わる（ADR-0020 Q19）。
  @Test
  void コースの更新_受講生がいない場合はStudentNotFoundExceptionを投げること() {
    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-1");

    when(repository.searchStudent("id-1")).thenReturn(null);

    StudentNotFoundException actual =
        assertThrows(StudentNotFoundException.class, () -> sut.updateStudentCourse(course));

    assertThat(actual.getStudentId()).isEqualTo("id-1");

    // 受講生が居ないので、コース更新に進んでいないこと
    verify(repository, never()).updateStudentCourse(any());
  }

  @Test
  void コースの更新_該当するコースが0件の場合はStudentCourseNotFoundExceptionを投げること() {
    StudentCourse course = new StudentCourse();
    course.setId("course-1");
    course.setStudentId("id-1");

    when(repository.searchStudent("id-1")).thenReturn(new Student());
    when(repository.updateStudentCourse(course)).thenReturn(0);   // 更新件数0

    StudentCourseNotFoundException actual =
        assertThrows(StudentCourseNotFoundException.class, () -> sut.updateStudentCourse(course));

    assertThat(actual.getCourseId()).isEqualTo("course-1");
    assertThat(actual.getStudentId()).isEqualTo("id-1");
  }

  // ===== 受講状態（ADR-0035）=====

  // コースを作ったら必ず状態も作る。状態の無いコースを残さないという決定。
  // これが漏れると、取得時に courseStatuses だけが欠けたレスポンスになる。
  @Test
  void 受講生詳細の登録_コースごとに仮登録の状態が作られること() {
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

    sut.registerStudent(studentDetail);

    verify(repository, times(2)).registerCourseStatus(statusCaptor.capture());
    List<CourseStatus> captured = statusCaptor.getAllValues();

    assertThat(captured).hasSize(2).allSatisfy(status -> {
      assertThat(status.getId()).hasSize(36);
      assertThat(status.getStatus()).isEqualTo(CourseStatusValue.仮登録);
      assertThat(status.getUpdatedAt()).isNotNull();
    });

    // 状態IDを使い回していないこと
    assertThat(captured.get(0).getId()).isNotEqualTo(captured.get(1).getId());

    // それぞれのコースに紐づいていること。両方が同じコースを指していたら
    // 一意制約で落ちるが、落ちる前にここで止める。
    assertThat(captured)
        .extracting(CourseStatus::getCourseId)
        .containsExactly(courseA.getId(), courseB.getId());

    // updated_at はループの外で1回だけ決めているので、全件で同じ値になること
    assertThat(captured.get(0).getUpdatedAt()).isEqualTo(captured.get(1).getUpdatedAt());
  }

  // 状態はレスポンスにも載る。登録直後に取り直さなくても「仮登録」と分かるようにする。
  @Test
  void 受講生詳細の登録_作った状態をレスポンスに載せること() {
    Student student = new Student();
    student.setEmail("a@example.com");

    StudentCourse course = new StudentCourse();
    course.setCourseName("Javaコース");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(List.of(course));

    when(repository.countLivingStudentsByEmail("a@example.com", null)).thenReturn(0);

    StudentDetail actual = sut.registerStudent(studentDetail);

    assertThat(actual.getCourseStatuses())
        .singleElement()
        .satisfies(status -> {
          assertThat(status.getStatus()).isEqualTo(CourseStatusValue.仮登録);
          assertThat(status.getCourseId()).isEqualTo(course.getId());
        });
  }

  // コースが null のときに courseStatuses を null のまま返すと、
  // クライアント側が配列として扱えない。
  @Test
  void 受講生詳細の登録_コースがnullなら状態は空のリストになること() {
    Student student = new Student();
    student.setEmail("a@example.com");

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(null);

    when(repository.countLivingStudentsByEmail("a@example.com", null)).thenReturn(0);

    StudentDetail actual = sut.registerStudent(studentDetail);

    assertThat(actual.getCourseStatuses()).isEmpty();
    verify(repository, never()).registerCourseStatus(any());
  }

  // コースが0件なら IN () になり、SQLの文法エラーで落ちる。問い合わせないこと。
  @Test
  void 受講生詳細の検索_コースが0件なら状態を問い合わせないこと() {
    StudentSearchCriteria criteria = new StudentSearchCriteria();
    Student student = new Student();
    student.setId("id-1");

    when(repository.searchStudents(criteria)).thenReturn(List.of(student));
    when(repository.searchStudentCoursesByStudentIds(List.of("id-1"))).thenReturn(List.of());

    sut.searchStudentList(criteria);

    verify(repository, never()).searchCourseStatusesByCourseIds(any());
  }

  // 単体取得でも状態を返す。一覧だけ対応して単体が漏れると、
  // 画面で「一覧には出るが詳細に出ない」という形で現れる。
  @Test
  void 受講生詳細の検索_単体取得でも状態を返すこと() {
    Student student = new Student();
    student.setId("id-1");

    StudentCourse course = new StudentCourse();
    course.setId("c1");

    CourseStatus status = new CourseStatus();
    status.setCourseId("c1");
    status.setStatus(CourseStatusValue.受講中);

    when(repository.searchStudent("id-1")).thenReturn(student);
    when(repository.searchStudentCourses("id-1")).thenReturn(List.of(course));
    when(repository.searchCourseStatusesByCourseIds(List.of("c1"))).thenReturn(List.of(status));

    StudentDetail actual = sut.searchStudent("id-1");

    assertThat(actual.getCourseStatuses()).containsExactly(status);
  }

  // 単体取得でコースが0件の場合も IN () を避ける。
  @Test
  void 受講生詳細の検索_単体取得でコースが0件なら状態を問い合わせないこと() {
    Student student = new Student();
    student.setId("id-1");

    when(repository.searchStudent("id-1")).thenReturn(student);
    when(repository.searchStudentCourses("id-1")).thenReturn(List.of());

    StudentDetail actual = sut.searchStudent("id-1");

    assertThat(actual.getCourseStatuses()).isEmpty();
    verify(repository, never()).searchCourseStatusesByCourseIds(any());
  }

  // ===== コースの追加（Issue #18）=====

  @Test
  void コース追加_受講生がいなければ404で何も書き込まないこと() {
    when(repository.searchStudent("id-1")).thenReturn(null);

    assertThrows(StudentNotFoundException.class,
        () -> sut.addStudentCourse("id-1", new StudentCourse()));

    verify(repository, never()).registerStudentCourse(any());
    verify(repository, never()).registerCourseStatus(any());
  }

  // 受講生の生存確認を先に行うことが守られているか。
  // 削除済みの受講生は searchStudent が null を返すため、ここで止まる（ADR-0020 Q19）。
  @Test
  void コース追加_サーバーが決める4項目を設定すること() {
    Student student = new Student();
    student.setId("id-1");
    when(repository.searchStudent("id-1")).thenReturn(student);

    StudentCourse request = new StudentCourse();
    request.setCourseName("AWSコース");

    StudentCourse actual = sut.addStudentCourse("id-1", request);

    verify(repository).registerStudentCourse(courseCaptor.capture());
    StudentCourse saved = courseCaptor.getValue();
    LocalDate today = LocalDate.now();
    assertAll(
        () -> assertThat(saved.getId()).isNotNull(),
        () -> assertThat(saved.getStudentId()).isEqualTo("id-1"),
        () -> assertThat(saved.getStartDate()).isEqualTo(today),
        () -> assertThat(saved.getEndDate()).isEqualTo(today.plusYears(1)),
        () -> assertThat(saved.getCourseName()).isEqualTo("AWSコース"),
        // 返すのは登録したものそのもの。採番したIDを呼び出し側が受け取れる。
        () -> assertThat(actual).isSameAs(request));
  }

  // コースだけ作って状態を作らない経路を残さない（ADR-0035）。
  @Test
  void コース追加_状態を仮登録で同時に作ること() {
    Student student = new Student();
    student.setId("id-1");
    when(repository.searchStudent("id-1")).thenReturn(student);

    StudentCourse request = new StudentCourse();
    request.setCourseName("AWSコース");

    sut.addStudentCourse("id-1", request);

    verify(repository).registerCourseStatus(statusCaptor.capture());
    CourseStatus saved = statusCaptor.getValue();
    assertAll(
        () -> assertThat(saved.getId()).isNotNull(),
        () -> assertThat(saved.getCourseId()).isEqualTo(request.getId()),
        () -> assertThat(saved.getStatus()).isEqualTo(CourseStatusValue.仮登録),
        () -> assertThat(saved.getUpdatedAt()).isNotNull());
  }

  // ===== 受講状態の更新（Issue #19）=====

  @Test
  void 状態更新_受講生がいなければ404で更新しないこと() {
    when(repository.searchStudent("id-1")).thenReturn(null);

    assertThrows(StudentNotFoundException.class,
        () -> sut.updateCourseStatus("id-1", "course-1", CourseStatusValue.受講中));

    verify(repository, never()).updateCourseStatus(anyString(), anyString(), any(), any());
  }

  // 他人のコースと存在しないコースはどちらも0件。区別せず404にする（ADR-0020 Q8・Q10）。
  @Test
  void 状態更新_更新が0件なら404になること() {
    when(repository.searchStudent("id-1")).thenReturn(new Student());
    when(repository.updateCourseStatus(anyString(), anyString(), any(), any())).thenReturn(0);

    assertThrows(StudentCourseNotFoundException.class,
        () -> sut.updateCourseStatus("id-1", "course-1", CourseStatusValue.受講中));
  }

  @Test
  void 状態更新_受け取った値をそのままリポジトリに渡すこと() {
    ArgumentCaptor<String> courseIdCaptor = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<String> studentIdCaptor = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<CourseStatusValue> valueCaptor =
        ArgumentCaptor.forClass(CourseStatusValue.class);
    ArgumentCaptor<LocalDateTime> updatedAtCaptor =
        ArgumentCaptor.forClass(LocalDateTime.class);

    when(repository.searchStudent("id-1")).thenReturn(new Student());
    when(repository.updateCourseStatus(anyString(), anyString(), any(), any())).thenReturn(1);

    sut.updateCourseStatus("id-1", "course-1", CourseStatusValue.受講終了);

    verify(repository).updateCourseStatus(courseIdCaptor.capture(), studentIdCaptor.capture(),
        valueCaptor.capture(), updatedAtCaptor.capture());
    assertAll(
        () -> assertThat(courseIdCaptor.getValue()).isEqualTo("course-1"),
        // 受講生IDはURLのパスの値。クライアントのボディから来た値ではない。
        () -> assertThat(studentIdCaptor.getValue()).isEqualTo("id-1"),
        () -> assertThat(valueCaptor.getValue()).isEqualTo(CourseStatusValue.受講終了),
        // updated_at はサーバーが入れる。クライアントは送れない。
        () -> assertThat(updatedAtCaptor.getValue()).isNotNull());
  }

  // 同じ状態への更新も通る。updated_at が変わるため0件にならない（ADR-0035）。
  @Test
  void 状態更新_同じ状態への更新も例外にならないこと() {
    when(repository.searchStudent("id-1")).thenReturn(new Student());
    when(repository.updateCourseStatus(anyString(), anyString(), any(), any())).thenReturn(1);

    sut.updateCourseStatus("id-1", "course-1", CourseStatusValue.仮登録);

    verify(repository).updateCourseStatus(anyString(), anyString(), any(), any());
  }
}
