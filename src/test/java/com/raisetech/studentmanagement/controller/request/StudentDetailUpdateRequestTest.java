package com.raisetech.studentmanagement.controller.request;

import static org.assertj.core.api.Assertions.assertThat;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.StudentCourse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * {@link StudentDetailUpdateRequest} のテストです。
 *
 * <p><b>Springを起動しません。</b> {@code Validation.buildDefaultValidatorFactory()} で
 * Validator を直接作ります。モックもDBも使わないため、ミリ秒で終わります。
 *
 * <p><b>ここが入力検証の責任を持つ唯一の場所です。</b>
 * 分割前は {@code Student} 側の制約が {@code @Valid} の伝播で評価されていましたが、
 * 更新経路では {@link StudentUpdateRequest#toStudent()} が Java コードで
 * {@code Student} を組むため、そちらの制約は<b>一度も評価されません</b>。
 * （登録経路は現在も {@code StudentDetail} を使うため、そちらでは評価されます。
 * ADR-0021 段階2が終わるまで、モデル側の制約は外せません。）
 *
 * <p><b>検証しているのは2種類です。</b>
 * <ol>
 *   <li>制約が意図通りに発火すること。特に {@code student.id} の必須化は、これが
 *       唯一の固定箇所です。消されてもコンパイルは通り、他のテストも通ります</li>
 *   <li>{@code toStudentDetail()} に詰め替え漏れが無いこと。項目を足して代入を
 *       書き忘れると、その項目だけが静かに更新されなくなります。型では止められません</li>
 * </ol>
 *
 * <p><b>ここで検証できないこと。</b>
 * <b>JSONとの対応は確認できません。</b> このテストはJavaのオブジェクトを直接組むため、
 * Jackson が通りません。2026-12-12 に平坦な構造で実装したときは、このテストが
 * 15件すべて通る一方で、実際のリクエストでは {@code student} 配下の値が束縛されず
 * 400になりました。JSONの形はコントローラーのテスト（{@code @WebMvcTest}）か、
 * アプリを起動しての確認が必要です。
 */
class StudentDetailUpdateRequestTest {

  private static ValidatorFactory factory;
  private static Validator validator;

  @BeforeAll
  static void Validatorを用意する() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void Validatorを閉じる() {
    factory.close();
  }

  /** 全項目を正しく埋めたリクエストを返します。各テストはここから1項目だけ崩します。 */
  private StudentDetailUpdateRequest 正常なリクエスト() {
    StudentUpdateRequest student = new StudentUpdateRequest();
    student.setId("3f2504e0-4f89-41d3-9a0c-0305e82c3301");
    student.setName("山田太郎");
    student.setKanaName("ヤマダタロウ");
    student.setEmail("yamada@example.com");
    student.setNickname("たろう");
    student.setArea("東京都");
    student.setAge(25);
    student.setGender("男性");
    student.setRemark("特になし");
    student.setIsDeleted(false);

    StudentCourseUpdateRequest course = new StudentCourseUpdateRequest();
    course.setId("7f8a9b0c-1d2e-4f30-8a1b-000000000001");
    course.setCourseName("Javaコース");

    List<StudentCourseUpdateRequest> courses = new ArrayList<>();
    courses.add(course);

    StudentDetailUpdateRequest request = new StudentDetailUpdateRequest();
    request.setStudent(student);
    request.setStudentCourses(courses);

    return request;
  }

  /** 違反した項目のパスを集めます。 */
  private List<String> 違反した項目(StudentDetailUpdateRequest request) {
    Set<ConstraintViolation<StudentDetailUpdateRequest>> violations = validator.validate(request);

    return violations.stream()
        .map(v -> v.getPropertyPath().toString())
        .toList();
  }

  @Test
  void 全項目を正しく埋めた場合は違反がないこと() {
    assertThat(違反した項目(正常なリクエスト())).isEmpty();
  }

  // ここが今回の変更の核心。分割した目的そのものなので、単独でテストを置く。
  // これが無いと @NotBlank を消しても何も落ちず、ID省略時の409が静かに復活する。
  @Test
  void 受講生IDが未設定の場合は違反になること() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.getStudent().setId(null);

    assertThat(違反した項目(request)).contains("student.id");
  }

  @Test
  void 受講生IDが空文字の場合は違反になること() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.getStudent().setId("");

    assertThat(違反した項目(request)).contains("student.id");
  }

  @Test
  void 受講生IDがUUID形式でない場合は違反になること() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.getStudent().setId("not-a-uuid");

    assertThat(違反した項目(request)).contains("student.id");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("必須項目を崩す手順")
  void 必須項目が空の場合は違反になること(String 期待するパス,
      Consumer<StudentDetailUpdateRequest> 崩す) {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    崩す.accept(request);

    assertThat(違反した項目(request)).contains(期待するパス);
  }

  // 入れ子の要素まで @Valid が伝播していることの確認も兼ねる。
  // @Valid が無いと、ここに挙げたパスは1つも報告されない。
  static Stream<Arguments> 必須項目を崩す手順() {
    return Stream.of(
        Arguments.of("student.name",
            (Consumer<StudentDetailUpdateRequest>) r -> r.getStudent().setName("")),
        Arguments.of("student.kanaName",
            (Consumer<StudentDetailUpdateRequest>) r -> r.getStudent().setKanaName("")),
        Arguments.of("student.email",
            (Consumer<StudentDetailUpdateRequest>) r -> r.getStudent().setEmail("")),
        Arguments.of("studentCourses[0].id",
            (Consumer<StudentDetailUpdateRequest>) r ->
                r.getStudentCourses().get(0).setId(null)),
        Arguments.of("studentCourses[0].courseName",
            (Consumer<StudentDetailUpdateRequest>) r ->
                r.getStudentCourses().get(0).setCourseName("")));
  }

  @Test
  void メールアドレスの形式が不正な場合は違反になること() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.getStudent().setEmail("メールアドレスではない");

    assertThat(違反した項目(request)).contains("student.email");
  }

  @Test
  void 受講生が未設定の場合は違反になること() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.setStudent(null);

    assertThat(違反した項目(request)).contains("student");
  }

  @Test
  void コース情報が空配列の場合は違反になること() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.setStudentCourses(new ArrayList<>());

    assertThat(違反した項目(request)).contains("studentCourses");
  }

  @Test
  void コース情報が未設定の場合は違反になること() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.setStudentCourses(null);

    assertThat(違反した項目(request)).contains("studentCourses");
  }

  // 詰め替え漏れを止めるためのテスト。判断はゼロだが、1行抜けると
  // その項目だけが静かに更新されなくなる。型では防げないのでここで固定する。
  @Test
  void toStudentDetailが全項目を移すこと() {
    StudentDetail actual = 正常なリクエスト().toStudentDetail();

    assertThat(actual.getStudent().getId()).isEqualTo("3f2504e0-4f89-41d3-9a0c-0305e82c3301");
    assertThat(actual.getStudent().getName()).isEqualTo("山田太郎");
    assertThat(actual.getStudent().getKanaName()).isEqualTo("ヤマダタロウ");
    assertThat(actual.getStudent().getEmail()).isEqualTo("yamada@example.com");
    assertThat(actual.getStudent().getNickname()).isEqualTo("たろう");
    assertThat(actual.getStudent().getArea()).isEqualTo("東京都");
    assertThat(actual.getStudent().getAge()).isEqualTo(25);
    assertThat(actual.getStudent().getGender()).isEqualTo("男性");
    assertThat(actual.getStudent().getRemark()).isEqualTo("特になし");
    assertThat(actual.getStudent().getIsDeleted()).isFalse();

    assertThat(actual.getStudentCourses()).hasSize(1);
    StudentCourse course = actual.getStudentCourses().get(0);
    assertThat(course.getId()).isEqualTo("7f8a9b0c-1d2e-4f30-8a1b-000000000001");
    assertThat(course.getCourseName()).isEqualTo("Javaコース");
  }

  // サーバーが決める項目を、クライアントが送る余地なく null のまま渡すこと。
  // サービスが親の受講生IDで埋める（SQLの AND student_id がこの値を使う）。
  @Test
  void toStudentDetailはコース側の受講生IDと日付を設定しないこと() {
    StudentDetail actual = 正常なリクエスト().toStudentDetail();
    StudentCourse course = actual.getStudentCourses().get(0);

    assertThat(course.getStudentId()).isNull();
    assertThat(course.getStartDate()).isNull();
    assertThat(course.getEndDate()).isNull();
  }

  // @NotEmpty があるためAPI経由では到達しないが、サービス層が null を許容する
  // 作りなので、ここでも潰さないことを固定しておく。
  @Test
  void toStudentDetailはコース情報がnullならnullのまま渡すこと() {
    StudentDetailUpdateRequest request = 正常なリクエスト();
    request.setStudentCourses(null);

    assertThat(request.toStudentDetail().getStudentCourses()).isNull();
  }
}
