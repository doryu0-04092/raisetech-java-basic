package com.raisetech.studentmanagement.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.TestPropertySource;

/**
 * {@link StudentRepository} のテストです。
 *
 * <p><b>ここで検証するのはSQLの振る舞いだけです。</b>
 * 業務ルールの判断は {@code StudentServiceTest}、HTTPへの変換は
 * {@code StudentControllerTest} の担当です。
 *
 * <p>DBは H2 のインメモリDBで、{@code src/test/resources} の
 * {@code schema.sql} と {@code data.sql} が起動時に流れます。
 * MySQLとは方言が異なるため、両ファイルは {@code db/migration} の写しであって
 * コピーではありません。<b>マイグレーションを変更したら手で合わせてください。</b>
 *
 * <p>各テストは終了時にロールバックされるため、書き込み系のテストが
 * 後続に影響することはありません。
 *
 * <p>Flyway は無効にしています。{@code db/migration} はMySQL構文のため、
 * H2に対して流すと {@code COMMENT} 句で構文エラーになります。
 */
@MybatisTest
@TestPropertySource(properties = "spring.flyway.enabled=false")
class StudentRepositoryTest {

  /** 全項目に値が入っている受講生。コースを2件持つ。 */
  private static final String FULL_ID = "11111111-1111-1111-1111-111111110001";

  /** 任意項目がすべてNULLの受講生。コースを1件持つ。 */
  private static final String SPARSE_ID = "11111111-1111-1111-1111-111111110002";

  /** コースを持たない受講生。 */
  private static final String NO_COURSE_ID = "11111111-1111-1111-1111-111111110004";

  /** 論理削除済みの受講生。 */
  private static final String DELETED_ID = "11111111-1111-1111-1111-111111110009";

  /** DBに存在しないID。 */
  private static final String MISSING_ID = "99999999-9999-9999-9999-999999999999";

  /** FULL_ID が持つコースのID。 */
  private static final String COURSE_OF_FULL = "22222222-2222-2222-2222-222222220001";

  /** 登録テストで新しく作る受講生のID。data.sql には存在しない。 */
  private static final String NEW_STUDENT_ID = "33333333-3333-3333-3333-333333339001";

  /** 登録テストで新しく作るコースのID。data.sql には存在しない。 */
  private static final String NEW_COURSE_ID = "44444444-4444-4444-4444-444444449001";

  @Autowired
  private StudentRepository sut;

  // ===== searchStudentList =====

  @Test
  void 一覧が削除済みを除いた8件を返すこと() {
    List<Student> actual = sut.searchStudentList();

    // 条件を落としても例外は出ないため、件数でしか検出できない。
    assertAll(
        () -> assertThat(actual).hasSize(8),
        () -> assertThat(actual).extracting(Student::getId).doesNotContain(DELETED_ID),
        () -> assertThat(actual).extracting(Student::getIsDeleted).containsOnly(false));
  }

  @Test
  void 一覧でスネークケースの列がキャメルケースに変換されること() {
    Student actual = sut.searchStudentList().stream()
        .filter(s -> FULL_ID.equals(s.getId()))
        .findFirst().orElseThrow();

    // map-underscore-to-camel-case が外れると、この2つだけが null になる。
    assertAll(
        () -> assertThat(actual.getKanaName()).isEqualTo("ヤマダタロウ"),
        () -> assertThat(actual.getIsDeleted()).isFalse());
  }

  // ===== searchStudent =====

  @Test
  void 受講生1件の全項目が取得できること() {
    Student actual = sut.searchStudent(FULL_ID);

    assertAll(
        () -> assertThat(actual.getId()).isEqualTo(FULL_ID),
        () -> assertThat(actual.getName()).isEqualTo("山田太郎"),
        () -> assertThat(actual.getKanaName()).isEqualTo("ヤマダタロウ"),
        () -> assertThat(actual.getNickname()).isEqualTo("タロウ"),
        () -> assertThat(actual.getEmail()).isEqualTo("yamada@example.com"),
        () -> assertThat(actual.getArea()).isEqualTo("東京"),
        () -> assertThat(actual.getAge()).isEqualTo(25),
        () -> assertThat(actual.getGender()).isEqualTo("男性"),
        () -> assertThat(actual.getRemark()).isEqualTo("最初の受講生"),
        () -> assertThat(actual.getIsDeleted()).isFalse());
  }

  @Test
  void 存在しないIDではnullが返ること() {
    assertThat(sut.searchStudent(MISSING_ID)).isNull();
  }

  @Test
  void 削除済みのIDでもnullが返ること() {
    // 存在しないIDと同じ結果にする（ADR-0020 Q2）。
    // 区別すると「存在したが削除された」という事実を外部に伝えてしまう。
    assertThat(sut.searchStudent(DELETED_ID)).isNull();
  }

  // ===== searchStudentCourses =====

  @Test
  void コース検索が指定した受講生の分だけを返すこと() {
    List<StudentCourse> actual = sut.searchStudentCourses(FULL_ID);

    assertAll(
        () -> assertThat(actual).hasSize(2),
        () -> assertThat(actual).extracting(StudentCourse::getStudentId).containsOnly(FULL_ID),
        () -> assertThat(actual).extracting(StudentCourse::getCourseName)
            .containsExactlyInAnyOrder("Javaコース", "AWSコース"));
  }

  @Test
  void コースを持たない受講生では空リストが返ること() {
    assertThat(sut.searchStudentCourses(NO_COURSE_ID)).isEmpty();
  }

  // ===== updateStudent =====

  @Test
  void 送られなかった項目が現在値のまま維持されること() {
    // COALESCE を1つでも外すと、その列が NULL で上書きされる。
    // 200が返り例外も出ないため、ここでしか検出できない（ADR-0009）。
    Student update = new Student();
    update.setId(FULL_ID);
    update.setName("山田次郎");
    update.setKanaName("ヤマダジロウ");
    update.setEmail("yamada@example.com");

    int count = sut.updateStudent(update);
    Student actual = sut.searchStudent(FULL_ID);

    assertAll(
        () -> assertThat(count).isEqualTo(1),
        () -> assertThat(actual.getName()).isEqualTo("山田次郎"),
        () -> assertThat(actual.getNickname()).isEqualTo("タロウ"),
        () -> assertThat(actual.getArea()).isEqualTo("東京"),
        () -> assertThat(actual.getAge()).isEqualTo(25),
        () -> assertThat(actual.getGender()).isEqualTo("男性"),
        () -> assertThat(actual.getRemark()).isEqualTo("最初の受講生"),
        () -> assertThat(actual.getIsDeleted()).isFalse());
  }

  @Test
  void 論理削除ができること() {
    int count = sut.updateStudent(deletionOf(FULL_ID));

    assertAll(
        () -> assertThat(count).isEqualTo(1),
        () -> assertThat(sut.searchStudent(FULL_ID)).isNull(),
        () -> assertThat(sut.searchStudentList()).hasSize(7));
  }

  @Test
  void 削除済みの受講生はその後どの更新も0件になること() {
    sut.updateStudent(deletionOf(FULL_ID));

    Student revive = new Student();
    revive.setId(FULL_ID);
    revive.setName("山田太郎");
    revive.setKanaName("ヤマダタロウ");
    revive.setEmail("yamada@example.com");
    revive.setIsDeleted(false);

    // WHERE is_deleted = false が復活を禁じている（ADR-0020 Q18・Q19）。
    assertThat(sut.updateStudent(revive)).isZero();
  }

  @Test
  void 存在しないIDの更新が0件になること() {
    Student update = new Student();
    update.setId(MISSING_ID);
    update.setName("存在しない人");
    update.setKanaName("ソンザイシナイヒト");
    update.setEmail("missing@example.com");

    assertThat(sut.updateStudent(update)).isZero();
  }

  @Test
  void 空文字で送られた項目は空文字として保存されること() {
    // '' は NULL ではないため COALESCE を通過する。NULL と '' は別の状態（ADR-0009）。
    Student update = new Student();
    update.setId(FULL_ID);
    update.setName("山田太郎");
    update.setKanaName("ヤマダタロウ");
    update.setEmail("yamada@example.com");
    update.setNickname("");

    sut.updateStudent(update);

    assertThat(sut.searchStudent(FULL_ID).getNickname()).isEmpty();
  }

  @Test
  void 必須項目をnullにする更新ができないこと() {
    // name / kana_name / email に COALESCE が無いため、NULL がそのままSQLに届く。
    Student update = new Student();
    update.setId(FULL_ID);
    update.setKanaName("ヤマダタロウ");
    update.setEmail("yamada@example.com");

    assertThatThrownBy(() -> sut.updateStudent(update))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  // ===== updateStudentCourse =====

  @Test
  void 存在しないコースIDの更新が0件になること() {
    StudentCourse update = new StudentCourse();
    update.setId("55555555-5555-5555-5555-555555555555");
    update.setStudentId(FULL_ID);
    update.setCourseName("存在しないコース");

    assertThat(sut.updateStudentCourse(update)).isZero();
  }

  @Test
  void 他人のコースは更新できないこと() {
    // WHERE から student_id を外すと、他人のコースIDを送るだけで書き換えられる。
    // 他のテストは全部通るため、ここが唯一の検出手段（ADR-0020 Q8）。
    StudentCourse hijack = new StudentCourse();
    hijack.setId(COURSE_OF_FULL);
    hijack.setStudentId(SPARSE_ID);
    hijack.setCourseName("乗っ取られたコース");

    int count = sut.updateStudentCourse(hijack);

    assertAll(
        () -> assertThat(count).isZero(),
        () -> assertThat(sut.searchStudentCourses(FULL_ID))
            .extracting(StudentCourse::getCourseName)
            .doesNotContain("乗っ取られたコース"));
  }

  @Test
  void 正しい組み合わせならコース名が更新されること() {
    StudentCourse update = new StudentCourse();
    update.setId(COURSE_OF_FULL);
    update.setStudentId(FULL_ID);
    update.setCourseName("Java上級コース");

    int count = sut.updateStudentCourse(update);

    assertAll(
        () -> assertThat(count).isEqualTo(1),
        () -> assertThat(sut.searchStudentCourses(FULL_ID))
            .extracting(StudentCourse::getCourseName)
            .contains("Java上級コース"));
  }

  @Test
  void 全員が削除済みになると一覧が空リストを返すこと() {
    sut.searchStudentList().forEach(s -> {
      s.setIsDeleted(true);
      sut.updateStudent(s);
    });

    assertThat(sut.searchStudentList()).isEmpty();
  }

  // ===== searchStudentCourseList =====

  @Test
  void コースの全件検索に削除済み受講生の分も含まれること() {
    // 除外ルールは students 側の1箇所に持たせている。ここに書くと2箇所に散る。
    List<StudentCourse> actual = sut.searchStudentCourseList();

    assertAll(
        () -> assertThat(actual).hasSize(5),
        () -> assertThat(actual).extracting(StudentCourse::getStudentId)
            .contains(DELETED_ID));
  }

  @Test
  void 受講期間がLocalDateに変換されること() {
    StudentCourse actual = sut.searchStudentCourses(FULL_ID).stream()
        .filter(c -> COURSE_OF_FULL.equals(c.getId()))
        .findFirst().orElseThrow();

    assertAll(
        () -> assertThat(actual.getStartDate()).isEqualTo(LocalDate.of(2026, 1, 1)),
        () -> assertThat(actual.getEndDate()).isEqualTo(LocalDate.of(2026, 6, 30)));
  }

  // ===== registerStudent =====

  @Test
  void 登録した受講生を読み直せること() {
    Student student = newStudent(NEW_STUDENT_ID, "新規太郎", "シンキタロウ", "shinki@example.com");
    student.setNickname("シンキ");
    student.setArea("沖縄");
    student.setAge(20);
    student.setGender("男性");
    student.setRemark("新規登録");

    sut.registerStudent(student);
    Student actual = sut.searchStudent(NEW_STUDENT_ID);

    // 例外が出ないことは成功を意味しない。読み直して初めて入ったと言える。
    assertAll(
        () -> assertThat(actual.getName()).isEqualTo("新規太郎"),
        () -> assertThat(actual.getKanaName()).isEqualTo("シンキタロウ"),
        () -> assertThat(actual.getNickname()).isEqualTo("シンキ"),
        () -> assertThat(actual.getEmail()).isEqualTo("shinki@example.com"),
        () -> assertThat(actual.getArea()).isEqualTo("沖縄"),
        () -> assertThat(actual.getAge()).isEqualTo(20),
        () -> assertThat(actual.getGender()).isEqualTo("男性"),
        () -> assertThat(actual.getRemark()).isEqualTo("新規登録"));
  }

  @Test
  void 登録時にisDeletedがfalseで入ること() {
    // SQLに false を直書きしているため、Student 側の値は使われない。
    Student student = newStudent(NEW_STUDENT_ID, "新規太郎", "シンキタロウ", "shinki@example.com");
    student.setIsDeleted(true);

    sut.registerStudent(student);

    assertThat(sut.searchStudent(NEW_STUDENT_ID).getIsDeleted()).isFalse();
  }

  @Test
  void 任意項目がnullでも登録できること() {
    Student student = newStudent(NEW_STUDENT_ID, "新規太郎", "シンキタロウ", "shinki@example.com");

    sut.registerStudent(student);
    Student actual = sut.searchStudent(NEW_STUDENT_ID);

    assertAll(
        () -> assertThat(actual.getNickname()).isNull(),
        () -> assertThat(actual.getArea()).isNull(),
        () -> assertThat(actual.getAge()).isNull(),
        () -> assertThat(actual.getGender()).isNull(),
        () -> assertThat(actual.getRemark()).isNull());
  }

  @Test
  void 必須項目がnullなら登録できないこと() {
    Student student = newStudent(NEW_STUDENT_ID, null, "シンキタロウ", "shinki@example.com");

    assertThatThrownBy(() -> sut.registerStudent(student))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  // ===== registerStudentCourse =====

  @Test
  void 登録したコースを読み直せること() {
    StudentCourse course = newCourse(NEW_COURSE_ID, FULL_ID, "Python コース");

    sut.registerStudentCourse(course);
    StudentCourse actual = sut.searchStudentCourses(FULL_ID).stream()
        .filter(c -> NEW_COURSE_ID.equals(c.getId()))
        .findFirst().orElseThrow();

    assertAll(
        () -> assertThat(sut.searchStudentCourses(FULL_ID)).hasSize(3),
        () -> assertThat(actual.getCourseName()).isEqualTo("Python コース"),
        () -> assertThat(actual.getStartDate()).isEqualTo(LocalDate.of(2026, 1, 1)),
        () -> assertThat(actual.getEndDate()).isEqualTo(LocalDate.of(2026, 6, 30)));
  }

  @Test
  void 受講期間がnullならコースを登録できないこと() {
    StudentCourse course = newCourse(NEW_COURSE_ID, FULL_ID, "Python コース");
    course.setStartDate(null);

    assertThatThrownBy(() -> sut.registerStudentCourse(course))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  // ===== countLivingStudentsByEmail =====

  @Test
  void 生きている受講生のアドレスが1件として数えられること() {
    assertThat(sut.countLivingStudentsByEmail("yamada@example.com", null)).isEqualTo(1);
  }

  @Test
  void 削除済みの受講生のアドレスは数えられないこと() {
    // email_key は削除済みの行だけ <id>@<email> になるため、素のアドレスと一致しない。
    // is_deleted = false を書かずに除外が成立している（ADR-0026）。
    assertThat(sut.countLivingStudentsByEmail("kobayashi@example.com", null)).isZero();
  }

  @Test
  void 存在しないアドレスが0件になること() {
    assertThat(sut.countLivingStudentsByEmail("nobody@example.com", null)).isZero();
  }

  @Test
  void 自分のIDを除外すると自分自身は数えられないこと() {
    // 更新時に「自分のアドレスを自分の重複」と判定しないための除外（ADR-0020 Q13）。
    assertThat(sut.countLivingStudentsByEmail("yamada@example.com", FULL_ID)).isZero();
  }

  @Test
  void 他人のIDを除外しても自分は数えられること() {
    // <if> が常に効いてしまうと、除外対象が誰であれ0件になる。
    // 自分のIDを渡した場合との対比で、条件が正しく働いていることを示す。
    assertThat(sut.countLivingStudentsByEmail("yamada@example.com", SPARSE_ID)).isEqualTo(1);
  }

  @Test
  void アドレスの大文字小文字を区別しないこと() {
    // 本番は照合順序 utf8mb4_0900_ai_ci、H2 は VARCHAR_IGNORECASE で合わせている。
    assertThat(sut.countLivingStudentsByEmail("YAMADA@example.com", null)).isEqualTo(1);
  }

  // ===== 制約 =====

  @Test
  void 生きている受講生のアドレスが重複すると登録できないこと() {
    Student duplicate = newStudent("33333333-3333-3333-3333-333333330001",
        "重複太郎", "チョウフクタロウ", "yamada@example.com");

    assertThatThrownBy(() -> sut.registerStudent(duplicate))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void 削除済みの受講生と同じアドレスなら登録できること() {
    // 退会した人のアドレスで新規登録できる。復活ではなく別人として扱う（ADR-0020 Q18）。
    Student reuse = newStudent("33333333-3333-3333-3333-333333330002",
        "再入会太郎", "サイニュウカイタロウ", "kobayashi@example.com");

    sut.registerStudent(reuse);

    assertThat(sut.searchStudent("33333333-3333-3333-3333-333333330002")).isNotNull();
  }

  @Test
  void 存在しない受講生のコースは登録できないこと() {
    StudentCourse orphan = new StudentCourse();
    orphan.setId("44444444-4444-4444-4444-444444440001");
    orphan.setStudentId(MISSING_ID);
    orphan.setCourseName("Javaコース");
    orphan.setStartDate(LocalDate.of(2026, 1, 1));
    orphan.setEndDate(LocalDate.of(2026, 6, 30));

    assertThatThrownBy(() -> sut.registerStudentCourse(orphan))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  /** 受講期間を埋めたコース情報を作ります。 */
  private StudentCourse newCourse(String id, String studentId, String courseName) {
    StudentCourse course = new StudentCourse();
    course.setId(id);
    course.setStudentId(studentId);
    course.setCourseName(courseName);
    course.setStartDate(LocalDate.of(2026, 1, 1));
    course.setEndDate(LocalDate.of(2026, 6, 30));
    return course;
  }

  /** 必須項目だけを埋めた受講生を作ります。任意項目はすべて null です。 */
  private Student newStudent(String id, String name, String kanaName, String email) {
    Student student = new Student();
    student.setId(id);
    student.setName(name);
    student.setKanaName(kanaName);
    student.setEmail(email);
    return student;
  }

  /** 論理削除のための更新内容を組み立てます。必須3項目は現在値をそのまま渡します。 */
  private Student deletionOf(String id) {
    Student student = sut.searchStudent(id);
    student.setIsDeleted(true);
    return student;
  }
}
