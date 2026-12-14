package com.raisetech.studentmanagement.service;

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
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 受講生詳細を扱うサービスです。検索、登録、更新を行います。
 *
 * <p>入力検証は行いません。{@code controller.request} 配下のリクエストクラスが
 * 担当します（ADR-0021）。
 */
@Service
public class StudentService {

  private final StudentRepository repository;
  private final StudentDetailConverter converter;

  public StudentService(StudentRepository repository,
      StudentDetailConverter converter) {
    this.repository = repository;
    this.converter = converter;
  }

  /**
   * 条件を指定して受講生詳細を検索します（ADR-0033）。
   *
   * <p>条件を一つも指定しなければ、生きている受講生を全件返します。
   * 「削除済みを除く」の判定はSQL側にあり、ここには分岐がありません（ADR-0020 Q3）。
   *
   * <p><b>コース情報は、一致した受講生の分だけを引きます。</b>
   * 全件引いてから突き合わせると、絞り込んだ意味が無くなります。
   * 0件のときに引かないのは、{@code IN ()} というSQLになり構文エラーで落ちるためです。
   *
   * <p>コース名で絞った場合も、その受講生のコースは全部返します。
   * 条件に一致したコースだけに絞ると、同じ受講生が条件によって
   * 別の中身で返ることになります（ADR-0033）。
   *
   * @param criteria 検索条件。全項目 null なら削除済みを除く全件
   * @return 条件に一致した受講生詳細
   */
  public List<StudentDetail> searchStudentList(StudentSearchCriteria criteria) {
    List<Student> students = repository.searchStudents(criteria);

    if (students.isEmpty()) {
      return List.of();
    }

    List<String> studentIds = students.stream().map(Student::getId).toList();
    List<StudentCourse> studentCourses =
        repository.searchStudentCoursesByStudentIds(studentIds);

    return converter.convertStudentDetails(students, studentCourses,
        searchCourseStatuses(studentCourses));
  }

  /**
   * コース一覧に対応する受講状態をまとめて取得します。
   *
   * <p>コースが0件のときは問い合わせません。{@code IN ()} が文法エラーになるためです。
   *
   * @param studentCourses コース一覧
   * @return 受講状態の一覧。コースが0件なら空のリスト
   */
  private List<CourseStatus> searchCourseStatuses(List<StudentCourse> studentCourses) {
    if (studentCourses.isEmpty()) {
      return List.of();
    }
    List<String> courseIds = studentCourses.stream().map(StudentCourse::getId).toList();
    return repository.searchCourseStatusesByCourseIds(courseIds);
  }

  /**
   * 受講生詳細の登録を行います。
   *
   * <p>メールアドレスの重複を先に確認します。生きている受講生に同じものがあれば
   * 409で、削除済みの受講生のものは再利用できます（ADR-0020 Q13・Q18）。
   *
   * <p><b>サーバーが決める6項目をここで設定します。</b>
   * {@code student.id} / {@code student.isDeleted} と、コース側の {@code id} /
   * {@code studentId} / {@code startDate} / {@code endDate} です。
   * リクエストクラスにフィールドが無いため、クライアントの値は届きません。
   *
   * @param studentDetail 受講生詳細
   * @return 登録した受講生詳細（採番したIDを含む）
   * @throws DuplicateEmailException そのメールアドレスが既に使われている場合
   */
  @Transactional
  public StudentDetail registerStudent(StudentDetail studentDetail) {
    Student student = studentDetail.getStudent();

    verifyEmailIsNotTaken(student.getEmail(), null);

    student.setId(UUID.randomUUID().toString());

    // 登録SQLは is_deleted に false を直書きしている。ここで同じ値を入れないと
    // レスポンスだけが null を映す（ADR-0020 Q7。段階7で検出した食い違い）。
    student.setIsDeleted(false);
    repository.registerStudent(student);

    // @NotEmpty（StudentDetailCreateRequest）があるため、API経由では null が来ない。
    // サービス層はコントローラーの検証に依存しない形にしておく。
    if (studentDetail.getStudentCourses() == null) {
      studentDetail.setCourseStatuses(List.of());
      return studentDetail;
    }

    LocalDate startDate = LocalDate.now();
    LocalDateTime statusUpdatedAt = LocalDateTime.now();
    List<CourseStatus> courseStatuses = new ArrayList<>();

    for (StudentCourse studentCourse : studentDetail.getStudentCourses()) {
      initStudentCourse(studentCourse, student, startDate);
      repository.registerStudentCourse(studentCourse);

      // コースと状態を同じトランザクションで作る。状態を持たないコースを残さない（ADR-0035）。
      courseStatuses.add(registerInitialCourseStatus(studentCourse, statusUpdatedAt));
    }

    studentDetail.setCourseStatuses(courseStatuses);
    return studentDetail;
  }

  /**
   * コースの初期状態（仮登録）を登録して返します。
   *
   * <p>新しく作られたコースは必ず「仮登録」から始まります。そこから先は
   * どの状態へも移れます（ADR-0035）。
   *
   * @param studentCourse 登録済みのコース。IDが設定されている必要があります
   * @param updatedAt この状態になった日時
   * @return 登録した受講状態
   */
  private CourseStatus registerInitialCourseStatus(StudentCourse studentCourse,
      LocalDateTime updatedAt) {
    CourseStatus courseStatus = new CourseStatus();
    courseStatus.setId(UUID.randomUUID().toString());
    courseStatus.setCourseId(studentCourse.getId());
    courseStatus.setStatus(CourseStatusValue.仮登録);
    courseStatus.setUpdatedAt(updatedAt);

    repository.registerCourseStatus(courseStatus);

    return courseStatus;
  }
  /**
   * 受講生コース情報を登録する際の初期情報を設定します。
   *
   * <p>同じ登録で作られるコースの開始日をそろえるため、開始日は呼び出し元から
   * 受け取ります。ここで {@code LocalDate.now()} を呼ぶと件数分ずれる余地が出ます。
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
   * 受講生詳細の検索です。IDに紐づく受講生と、その受講生のコース情報を取得します。
   *
   * <p>削除済みの受講生は見つかりません。存在しないIDと同じ扱いです（ADR-0020 Q2・Q4）。
   *
   * @param id 受講生ID
   * @return 受講生詳細
   * @throws StudentNotFoundException 該当する受講生がいない場合（削除済みを含む）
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
    studentDetail.setCourseStatuses(searchCourseStatuses(studentCourses));
    return studentDetail;
  }

  /**
   * 受講生の更新を行います。
   * 現段階ではキャンセルフラグ（論理削除）の更新もここで行います。
   *
   * <p><b>処理の順序を入れ替えてはいけません。</b>
   * 重複の検査を先に回すのは、DBを1行も書き換える前に弾くためです（ADR-0029）。
   * <ol>
   *   <li>メールアドレスの重複を検査する（409。ADR-0026）</li>
   *   <li>受講生を更新する（0件なら404）</li>
   * </ol>
   *
   * <p>更新が0件になるのは、存在しないIDと削除済みの受講生です
   * （ADR-0020 Q4・Q19）。IDはURLのパスで受け取るため省略できません（ADR-0022）。
   *
   * <p>コース情報はここでは触りません。{@link #updateStudentCourse} が1件ずつ受け持ちます
   * （ADR-0022 の案B改）。
   *
   * <p>論理削除の操作自体はここを通ります。SQLの条件が見るのは更新前の状態なので、
   * {@code isDeleted} を true にする更新は成立します。復活はできません（Q18）。
   *
   * <p>送られなかった項目はSQLの {@code COALESCE} が現在値を維持します
   * （ADR-0009 案C）。そのため {@code age} を未入力に戻すことはできません。
   * 挙動は全置換（PUT）ではなく部分更新（PATCH）です（ADR-0022）。
   *
   * @param student 受講生。{@code id} はURLのパスの値が入っていること
   * @throws DuplicateEmailException そのメールアドレスが他の受講生に使われている場合
   * @throws StudentNotFoundException 更新対象の受講生がいない場合（削除済みを含む）
   */
  @Transactional
  public void updateStudent(Student student) {
    verifyEmailIsNotTaken(student.getEmail(), student.getId());

    if (repository.updateStudent(student) == 0) {
      throw new StudentNotFoundException(student.getId());
    }
  }

  /**
   * コース情報を1件更新します。
   *
   * <p><b>受講生の生存確認を先に行います。</b> コースの更新SQLは
   * {@code students_courses} しか見ないため、削除済みの受講生のコースでも
   * 書き換わってしまいます。削除済みは存在しない扱いにする判断（ADR-0020 Q19）を
   * 守るため、ここで404にします。
   *
   * <p>コースの更新が0件になるのは、他人のコースIDと存在しないコースIDです
   * （ADR-0020 Q8・Q10）。どちらも区別せず404にします。区別して返すと
   * 「そのコースは存在するが他人のものだ」と伝えてしまいます。
   *
   * @param studentCourse コース情報。{@code id} と {@code studentId} は
   *     URLのパスの値が入っていること
   * @throws StudentNotFoundException 受講生がいない場合（削除済みを含む）
   * @throws StudentCourseNotFoundException そのコースがその受講生のものとして
   *     存在しない場合
   */
  @Transactional
  public void updateStudentCourse(StudentCourse studentCourse) {
    String studentId = studentCourse.getStudentId();

    if (repository.searchStudent(studentId) == null) {
      throw new StudentNotFoundException(studentId);
    }

    if (repository.updateStudentCourse(studentCourse) == 0) {
      throw new StudentCourseNotFoundException(studentCourse.getId(), studentId);
    }
  }

  /**
   * そのメールアドレスが他の生きている受講生に使われていないかを検査します。
   *
   * <p>一意性を保証するのはDBの {@code uk_students_email_live} です。
   * ここは通常のケースで409を返すためのもので、check-then-act の隙間は塞げません
   * （ADR-0020 Q13、ADR-0026）。
   *
   * @param email 調べるメールアドレス。<b>null を渡してはいけません</b>
   * @param excludeId 数から除くID。更新時は自分のID、登録時は null
   * @throws NullPointerException email が null の場合
   * @throws DuplicateEmailException 他の生きている受講生に使われている場合
   */
  private void verifyEmailIsNotTaken(String email, String excludeId) {
    // 素通りさせるとDBの NOT NULL 違反で500になり、原因が
    // 「DBアクセスに失敗」としか残らない。
    Objects.requireNonNull(email, "email は必須です。呼び出し側のバグ");

    if (repository.countLivingStudentsByEmail(email, excludeId) > 0) {
      throw new DuplicateEmailException(email);
    }
  }

  /**
   * 受講生にコースを1件追加します。
   *
   * <p>登録時と同じく、受講期間はサーバーが当日と1年後を入れ、状態は「仮登録」で
   * 作ります（ADR-0035）。<b>コースと状態は同じトランザクションで作ります。</b>
   * 状態を持たないコースを残さないためです。
   *
   * <p><b>受講生の生存確認を先に行います。</b> コースの登録SQLは
   * {@code students_courses} しか見ないため、削除済みの受講生にもコースを
   * 足せてしまいます（{@link #updateStudentCourse} と同じ理由。ADR-0020 Q19）。
   *
   * <p>同じコース名を2回追加できてしまう点は未決のまま残しています
   * （ADR-0020 Q12）。このメソッドでは防ぎません。
   *
   * @param studentId 受講生ID。URLのパスで受け取った値
   * @param studentCourse コース情報。{@code courseName} だけが入っていること
   * @return 登録したコース情報（採番したIDと受講期間を含む）
   * @throws StudentNotFoundException 受講生がいない場合（削除済みを含む）
   */
  @Transactional
  public StudentCourse addStudentCourse(String studentId, StudentCourse studentCourse) {
    Student student = repository.searchStudent(studentId);
    if (student == null) {
      throw new StudentNotFoundException(studentId);
    }

    initStudentCourse(studentCourse, student, LocalDate.now());
    repository.registerStudentCourse(studentCourse);
    registerInitialCourseStatus(studentCourse, LocalDateTime.now());

    return studentCourse;
  }

  /**
   * コースの受講状態を更新します。
   *
   * <p>どの状態からどの状態へも移れます。同じ状態への更新も通ります（ADR-0035）。
   * {@code updated_at} は毎回現在時刻で上書きするため、同じ状態を何度送っても
   * 0件にはならず、結果は同じになります。
   *
   * <p><b>確認の順序は {@link #updateStudentCourse} と同じです。</b>
   * <ol>
   *   <li>受講生がいなければ404（削除済みを含む。ADR-0020 Q19）</li>
   *   <li>更新が0件なら404（他人のコース・存在しないコース。ADR-0020 Q8・Q10）</li>
   * </ol>
   * 2つを区別して返さないのは、「そのコースは存在するが他人のものだ」を
   * 伝えないためです。
   *
   * @param studentId 受講生ID。URLのパスで受け取った値
   * @param courseId コースID。URLのパスで受け取った値
   * @param status 新しい受講状態
   * @throws StudentNotFoundException 受講生がいない場合（削除済みを含む）
   * @throws StudentCourseNotFoundException そのコースがその受講生のものとして
   *     存在しない場合
   */
  @Transactional
  public void updateCourseStatus(String studentId, String courseId,
      CourseStatusValue status) {
    if (repository.searchStudent(studentId) == null) {
      throw new StudentNotFoundException(studentId);
    }

    if (repository.updateCourseStatus(courseId, studentId, status, LocalDateTime.now()) == 0) {
      throw new StudentCourseNotFoundException(courseId, studentId);
    }
  }
}
