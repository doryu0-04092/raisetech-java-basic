package com.raisetech.studentmanagement.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.raisetech.studentmanagement.domain.StudentSearchCriteria;
import com.raisetech.studentmanagement.model.CourseStatus;
import com.raisetech.studentmanagement.model.CourseStatusValue;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.boot.test.autoconfigure.MybatisTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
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

  @Test
  void 検索でスネークケースの列がキャメルケースに変換されること() {
    Student actual = sut.searchStudents(emptyCriteria()).stream()
        .filter(s -> FULL_ID.equals(s.getId()))
        .findFirst().orElseThrow();

    // map-underscore-to-camel-case が外れると、この2つだけが null になる。
    assertAll(
        () -> assertThat(actual.getKanaName()).isEqualTo("ヤマダタロウ"),
        () -> assertThat(actual.getIsDeleted()).isFalse());
  }

  // ===== searchStudents（条件検索。ADR-0033）=====

  /** 条件を一つも持たない検索条件。各テストはここから1項目だけ埋める。 */
  private StudentSearchCriteria emptyCriteria() {
    return new StudentSearchCriteria();
  }

  private List<String> searchNames(StudentSearchCriteria criteria) {
    return sut.searchStudents(criteria).stream().map(Student::getName).toList();
  }

  @Test
  void 条件無しの検索が削除済みを除いた8件を名前順で返すこと() {
    List<Student> actual = sut.searchStudents(emptyCriteria());

    assertAll(
        () -> assertThat(actual).hasSize(8),
        () -> assertThat(actual).extracting(Student::getIsDeleted).containsOnly(false),
        // ORDER BY を落としても件数は変わらないため、順序を直接見る
        () -> assertThat(actual).extracting(Student::getName).containsExactly(
            "中村彩", "伊藤良子", "佐藤次郎", "山田太郎",
            "渡辺翔", "田中美咲", "鈴木花子", "高橋健"));
  }

  @Test
  void 名前が部分一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setName("田");

    // 完全一致にすると0件になる
    assertThat(searchNames(criteria)).containsExactlyInAnyOrder("山田太郎", "田中美咲");
  }

  @Test
  void フリガナが部分一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setKanaName("タロウ");

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  @Test
  void ニックネームが部分一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setNickname("ロ");

    // 「タロウ」と「ジロー」が一致する。
    // ニックネームが NULL の行（鈴木花子・伊藤良子ほか）は LIKE に一致しないため落ちる。
    assertThat(searchNames(criteria)).containsExactlyInAnyOrder("山田太郎", "佐藤次郎");
  }

  @Test
  void メールアドレスが部分一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setEmail("yamada@");

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  @Test
  void 地域が部分一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setArea("東京");

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  @Test
  void 備考が部分一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setRemark("最初");

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  @Test
  void IDが完全一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setId(FULL_ID);

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  // 両端を含む。>= と > を取り違えても件数は1件しか変わらないため、境界の値で固定する。
  @Test
  void 年齢の範囲が両端を含むこと() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setAgeFrom(25);
    criteria.setAgeTo(30);

    // 25歳（山田）と30歳（佐藤）が含まれること。28歳（渡辺）も入る
    assertThat(searchNames(criteria))
        .containsExactlyInAnyOrder("山田太郎", "佐藤次郎", "渡辺翔");
  }

  @Test
  void 年齢の下限だけを指定できること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setAgeFrom(35);

    // 年齢が NULL の鈴木花子は落ちる
    assertThat(searchNames(criteria)).containsExactlyInAnyOrder("高橋健", "伊藤良子");
  }

  @Test
  void 年齢の上限だけを指定できること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setAgeTo(22);

    assertThat(searchNames(criteria)).containsExactlyInAnyOrder("田中美咲", "中村彩");
  }

  @Test
  void 性別が完全一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setGender("男性");

    assertThat(searchNames(criteria))
        .containsExactlyInAnyOrder("山田太郎", "佐藤次郎", "高橋健", "渡辺翔");
  }

  // 性別を部分一致にすると「男」で男性が引けてしまう。完全一致であることを固定する。
  @Test
  void 性別が部分一致にならないこと() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setGender("男");

    assertThat(searchNames(criteria)).isEmpty();
  }

  @Test
  void 複数の条件がANDで結合されること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setArea("大阪");
    criteria.setGender("男性");

    assertThat(searchNames(criteria)).containsExactly("佐藤次郎");
  }

  // OR になっていれば大阪の男性以外も返る。AND であることを件数で固定する。
  @Test
  void 複数の条件がORで結合されないこと() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setArea("大阪");
    criteria.setGender("女性");

    assertThat(searchNames(criteria)).isEmpty();
  }

  @Test
  void 削除フラグを指定すると削除済みだけが返ること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setIsDeleted(true);

    assertThat(searchNames(criteria)).containsExactlyInAnyOrder("小林削除", "加藤退会");
  }

  @Test
  void 削除フラグにfalseを指定すると生きている受講生だけが返ること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setIsDeleted(false);

    assertThat(sut.searchStudents(criteria)).hasSize(8);
  }

  @Test
  void コース名が部分一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setCourseName("AWS");

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  // 1受講生が複数コースを持つため、DISTINCT が無いと同じ受講生が複数行返る。
  // 山田太郎は Javaコースと AWSコースの2件を持つ。
  @Test
  void コース名で絞っても受講生が重複しないこと() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setCourseName("コース");

    // 削除済みの小林削除（Javaコース）は is_deleted で落ちる
    assertThat(searchNames(criteria))
        .containsExactlyInAnyOrder("山田太郎", "鈴木花子", "佐藤次郎");
  }

  @Test
  void コース側の受講生IDが完全一致で絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setStudentId(FULL_ID);

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  // コース側の条件と削除フラグを同時に指定した場合。
  // JOIN と is_deleted の両方が効いていることを見る。
  @Test
  void コース名と削除フラグを同時に指定できること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setCourseName("Java");
    criteria.setIsDeleted(true);

    assertThat(searchNames(criteria)).containsExactly("小林削除");
  }

  @Test
  void 一致する受講生がいなければ空のリストを返すこと() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setName("存在しない名前");

    assertThat(sut.searchStudents(criteria)).isEmpty();
  }

  // ===== searchStudentCoursesByStudentIds =====

  @Test
  void 指定した受講生のコースだけが返ること() {
    List<StudentCourse> actual =
        sut.searchStudentCoursesByStudentIds(List.of(FULL_ID, SPARSE_ID));

    assertAll(
        () -> assertThat(actual).hasSize(3),
        () -> assertThat(actual).extracting(StudentCourse::getStudentId)
            .containsOnly(FULL_ID, SPARSE_ID),
        () -> assertThat(actual).extracting(StudentCourse::getCourseName)
            .containsExactlyInAnyOrder("Javaコース", "AWSコース", "Javaコース"));
  }

  @Test
  void 存在しない受講生IDを混ぜても落ちないこと() {
    List<StudentCourse> actual =
        sut.searchStudentCoursesByStudentIds(List.of(FULL_ID, MISSING_ID));

    assertThat(actual).hasSize(2);
  }

  @Test
  void コースを持たない受講生のIDだけを渡すと空のリストを返すこと() {
    assertThat(sut.searchStudentCoursesByStudentIds(List.of(NO_COURSE_ID))).isEmpty();
  }

  // 除外は students 側で済んでいる。ここに渡るIDは絞り込み後のものなので、
  // 削除済みの受講生のコースを引くことも正常な使い方になる。
  @Test
  void 削除済みの受講生のコースも返ること() {
    List<StudentCourse> actual = sut.searchStudentCoursesByStudentIds(List.of(DELETED_ID));

    assertThat(actual).hasSize(1);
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
        () -> assertThat(sut.searchStudents(emptyCriteria())).hasSize(7));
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
    sut.searchStudents(emptyCriteria()).forEach(s -> {
      s.setIsDeleted(true);
      sut.updateStudent(s);
    });

    assertThat(sut.searchStudents(emptyCriteria())).isEmpty();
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

    // 日付2件は DATE 列から LocalDate への変換も兼ねている。消さないこと。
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

  // ===== 受講状態（ADR-0035）=====

  // data.sql は C01→受講中 / C02→仮登録 / C03→本登録 / C04→受講終了 / C05→受講中。
  @Test
  void コースIDの一覧から受講状態を引けること() {
    List<CourseStatus> actual = sut.searchCourseStatusesByCourseIds(List.of(
        "22222222-2222-2222-2222-222222220001",
        "22222222-2222-2222-2222-222222220003"));

    assertThat(actual)
        .extracting(CourseStatus::getStatus)
        .containsExactly(CourseStatusValue.受講中, CourseStatusValue.本登録);
  }

  // ORDER BY course_id が無いと、呼ぶたびに並びが変わる余地が残る。
  @Test
  void 受講状態がコースIDの昇順で返ること() {
    List<CourseStatus> actual = sut.searchCourseStatusesByCourseIds(List.of(
        "22222222-2222-2222-2222-222222220004",
        "22222222-2222-2222-2222-222222220001",
        "22222222-2222-2222-2222-222222220002"));

    assertThat(actual)
        .extracting(CourseStatus::getCourseId)
        .containsExactly(
            "22222222-2222-2222-2222-222222220001",
            "22222222-2222-2222-2222-222222220002",
            "22222222-2222-2222-2222-222222220004");
  }

  // 存在しないコースIDを混ぜても、あるものだけが返る。例外にはならない。
  @Test
  void 存在しないコースIDを混ぜても落ちないこと() {
    List<CourseStatus> actual = sut.searchCourseStatusesByCourseIds(List.of(
        "22222222-2222-2222-2222-222222220001",
        "99999999-9999-9999-9999-999999999999"));

    assertThat(actual).hasSize(1);
  }

  // VARCHAR(20) の文字列と Java の enum が往復できるかを見る。
  // ここがずれると、登録はできるのに読み出しで例外になる。
  @Test
  void 受講状態を登録して読み戻せること() {
    StudentCourse course = new StudentCourse();
    course.setId("22222222-2222-2222-2222-222222229999");
    course.setStudentId("11111111-1111-1111-1111-111111110004");
    course.setCourseName("新コース");
    course.setStartDate(LocalDate.of(2026, 1, 1));
    course.setEndDate(LocalDate.of(2026, 12, 31));
    sut.registerStudentCourse(course);

    CourseStatus status = new CourseStatus();
    status.setId("33333333-3333-3333-3333-333333339999");
    status.setCourseId(course.getId());
    status.setStatus(CourseStatusValue.受講終了);
    status.setUpdatedAt(LocalDateTime.of(2026, 12, 14, 10, 30));
    sut.registerCourseStatus(status);

    List<CourseStatus> actual = sut.searchCourseStatusesByCourseIds(List.of(course.getId()));

    assertThat(actual).singleElement().satisfies(saved -> {
      assertThat(saved.getId()).isEqualTo("33333333-3333-3333-3333-333333339999");
      assertThat(saved.getStatus()).isEqualTo(CourseStatusValue.受講終了);
      assertThat(saved.getUpdatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 14, 10, 30));
    });
  }

  // 1コース1行をDBで保証している。アプリ側のチェックが抜けても2行目は入らない。
  @Test
  void 同じコースに2つ目の状態を入れられないこと() {
    CourseStatus duplicate = new CourseStatus();
    duplicate.setId("33333333-3333-3333-3333-333333339998");
    duplicate.setCourseId("22222222-2222-2222-2222-222222220001");
    duplicate.setStatus(CourseStatusValue.本登録);
    duplicate.setUpdatedAt(LocalDateTime.now());

    assertThatThrownBy(() -> sut.registerCourseStatus(duplicate))
        .isInstanceOf(DuplicateKeyException.class);
  }

  // 存在しないコースの状態は作れない。外部キーが拒否する。
  @Test
  void 存在しないコースの状態を作れないこと() {
    CourseStatus orphan = new CourseStatus();
    orphan.setId("33333333-3333-3333-3333-333333339997");
    orphan.setCourseId("99999999-9999-9999-9999-999999999999");
    orphan.setStatus(CourseStatusValue.仮登録);
    orphan.setUpdatedAt(LocalDateTime.now());

    assertThatThrownBy(() -> sut.registerCourseStatus(orphan))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  // ===== 受講状態での絞り込み（Issue #20）=====
  //
  // data.sql は4つの状態を1件ずつ割り当ててある。
  //   C01（山田太郎のJavaコース）受講中 / C02（山田太郎のAWSコース）仮登録
  //   C03（鈴木花子）本登録 / C04（佐藤次郎）受講終了 / C05（削除済みの小林）受講中

  @Test
  void 受講状態で完全一致に絞れること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setStatus(CourseStatusValue.本登録);

    assertThat(searchNames(criteria)).containsExactly("鈴木花子");
  }

  // 削除済みの小林削除も「受講中」のコースを持つが、受講生側の条件で落ちる。
  @Test
  void 受講状態で絞っても削除済みは返らないこと() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setStatus(CourseStatusValue.受講中);

    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  @Test
  void 受講状態と他の条件がANDになること() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setStatus(CourseStatusValue.受講中);
    criteria.setArea("大阪");

    // 山田太郎は受講中だが東京。佐藤次郎は大阪だが受講終了。
    assertThat(searchNames(criteria)).isEmpty();
  }

  // 状態の JOIN を足したあとも DISTINCT が効いていること。
  // data.sql には「同じ状態のコースを2件持つ受講生」が居ないため、
  // このテストの中で作る（テスト終了時にロールバックされる）。
  @Test
  void 同じ状態のコースを2件持つ受講生が重複しないこと() {
    sut.registerStudentCourse(newCourse(NEW_COURSE_ID, FULL_ID, "Pythonコース"));
    CourseStatus extra = new CourseStatus();
    extra.setId("33333333-3333-3333-3333-333333339001");
    extra.setCourseId(NEW_COURSE_ID);
    extra.setStatus(CourseStatusValue.受講中);
    extra.setUpdatedAt(LocalDateTime.now());
    sut.registerCourseStatus(extra);

    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setStatus(CourseStatusValue.受講中);

    // 山田太郎は C01 と Pythonコースの2件が「受講中」になる。
    // DISTINCT を外すと2行返る。
    assertThat(searchNames(criteria)).containsExactly("山田太郎");
  }

  // 状態で絞るときは students_courses も JOIN される。
  // isCourseConditionPresent() が status を含まないと sc が居ないままになり、
  // 「cst.course_id = sc.id」が解決できずSQLが落ちる。
  @Test
  void 受講状態だけを指定してもSQLが組み立つこと() {
    StudentSearchCriteria criteria = emptyCriteria();
    criteria.setStatus(CourseStatusValue.受講終了);

    assertThat(searchNames(criteria)).containsExactly("佐藤次郎");
  }

  // ===== 受講状態の更新（Issue #19）=====

  @Test
  void 受講状態を更新できること() {
    LocalDateTime updatedAt = LocalDateTime.of(2027, 3, 1, 12, 0);

    int count = sut.updateCourseStatus(COURSE_OF_FULL, FULL_ID,
        CourseStatusValue.受講終了, updatedAt);

    List<CourseStatus> actual = sut.searchCourseStatusesByCourseIds(List.of(COURSE_OF_FULL));
    assertAll(
        () -> assertThat(count).isEqualTo(1),
        () -> assertThat(actual).hasSize(1),
        () -> assertThat(actual.get(0).getStatus()).isEqualTo(CourseStatusValue.受講終了),
        () -> assertThat(actual.get(0).getUpdatedAt()).isEqualTo(updatedAt));
  }

  // 同じ状態への更新も1件。updated_at が変わるため0件にならない（ADR-0035）。
  @Test
  void 同じ受講状態への更新も1件になること() {
    // C01 は既に「受講中」
    int count = sut.updateCourseStatus(COURSE_OF_FULL, FULL_ID,
        CourseStatusValue.受講中, LocalDateTime.of(2027, 3, 1, 12, 0));

    assertThat(count).isEqualTo(1);
  }

  // 他人のコースIDを送っても書き換わらない。副問い合わせが所有者を確かめている。
  // これが無いと、コースIDさえ知っていれば他人の状態を変えられる（ADR-0020 Q8）。
  @Test
  void 他人のコースの受講状態は更新できないこと() {
    // C03 は鈴木花子のコース。山田太郎のIDで送る。
    int count = sut.updateCourseStatus("22222222-2222-2222-2222-222222220003", FULL_ID,
        CourseStatusValue.受講終了, LocalDateTime.now());

    List<CourseStatus> untouched = sut.searchCourseStatusesByCourseIds(
        List.of("22222222-2222-2222-2222-222222220003"));
    assertAll(
        () -> assertThat(count).isZero(),
        () -> assertThat(untouched.get(0).getStatus()).isEqualTo(CourseStatusValue.本登録));
  }

  @Test
  void 存在しないコースの受講状態は更新できないこと() {
    int count = sut.updateCourseStatus(MISSING_ID, FULL_ID,
        CourseStatusValue.受講終了, LocalDateTime.now());

    assertThat(count).isZero();
  }

  // 状態の行が無いコースも0件になる。SQLを直接叩いた場合にだけ起こる状態。
  @Test
  void 状態の行が無いコースの更新は0件になること() {
    sut.registerStudentCourse(newCourse(NEW_COURSE_ID, FULL_ID, "Pythonコース"));

    int count = sut.updateCourseStatus(NEW_COURSE_ID, FULL_ID,
        CourseStatusValue.受講中, LocalDateTime.now());

    assertThat(count).isZero();
  }
}
