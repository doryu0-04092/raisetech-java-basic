package com.raisetech.studentmanagement.controller.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.raisetech.studentmanagement.model.Student;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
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
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link StudentUpdateRequest} のテストです。
 *
 * <p>Springを起動しません。Validator と {@link JsonMapper} を直接作ります。
 *
 * <p>検証しているのは3種類です。
 * <ol>
 *   <li>制約が発火すること</li>
 *   <li>{@code toStudent(String)} に詰め替え漏れが無いこと</li>
 *   <li>JSON文字列がこのクラスに束縛されること</li>
 * </ol>
 *
 * <p><b>3番目を消さないでください。</b> オブジェクトを直接組むテストは Jackson を
 * 通らないため、クラスの階層とJSONの階層のずれが見えません。平坦な構造で実装した際、
 * 1番と2番は通る一方で実際のリクエストは400になりました（ADR-0021）。
 *
 * <p><b>ADR-0022 でボディの形が変わりました。</b> 受講生IDはURLのパスに移り、
 * コース情報は別のエンドポイントに分かれたため、このクラスのJSONは
 * {@code student} という箱を持たない平坦な形になっています。
 * 旧形式が通らないことを {@code 入れ子のJSONでは束縛されないこと} で固定しています。
 *
 * <p><b>{@code application.properties} に {@code spring.jackson.*} を追加する場合は、
 * 素の {@link JsonMapper} を使う判断を見直してください。</b>
 * 追従しないため本番とテストが静かにずれます。
 *
 * <p>URLのパス、{@code @Valid} の付け忘れ、応答の形は {@code StudentControllerTest} の担当です。
 */
class StudentUpdateRequestTest {

  /** URLのパスで受け取る想定の受講生ID。 */
  private static final String PATH_ID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";

  private static ValidatorFactory factory;
  private static Validator validator;

  private final JsonMapper mapper = JsonMapper.builder().build();

  @BeforeAll
  static void setUpValidator() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void closeValidator() {
    factory.close();
  }

  /** 全項目を正しく埋めたリクエストを返します。各テストはここから1項目だけ崩します。 */
  private StudentUpdateRequest validRequest() {
    StudentUpdateRequest request = new StudentUpdateRequest();
    request.setName("山田太郎");
    request.setKanaName("ヤマダタロウ");
    request.setEmail("yamada@example.com");
    request.setNickname("たろう");
    request.setArea("東京都");
    request.setAge(25);
    request.setGender("男性");
    request.setRemark("特になし");
    request.setIsDeleted(false);

    return request;
  }

  /** 違反したプロパティのパスを集めます。 */
  private List<String> violatedPaths(StudentUpdateRequest request) {
    Set<ConstraintViolation<StudentUpdateRequest>> violations = validator.validate(request);

    return violations.stream()
        .map(v -> v.getPropertyPath().toString())
        .toList();
  }

  // ===== 制約 =====

  @Test
  void 全項目を正しく埋めた場合は違反がないこと() {
    assertThat(violatedPaths(validRequest())).isEmpty();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("requiredFieldBreakers")
  void 必須項目が空の場合は違反になること(String expectedPath,
      Consumer<StudentUpdateRequest> breaker) {
    StudentUpdateRequest request = validRequest();
    breaker.accept(request);

    assertThat(violatedPaths(request)).contains(expectedPath);
  }

  static Stream<Arguments> requiredFieldBreakers() {
    return Stream.of(
        Arguments.of("name", (Consumer<StudentUpdateRequest>) r -> r.setName("")),
        Arguments.of("kanaName", (Consumer<StudentUpdateRequest>) r -> r.setKanaName("")),
        Arguments.of("email", (Consumer<StudentUpdateRequest>) r -> r.setEmail("")));
  }

  @Test
  void メールアドレスの形式が不正な場合は違反になること() {
    StudentUpdateRequest request = validRequest();
    request.setEmail("yamada-at-example.com");

    assertThat(violatedPaths(request)).contains("email");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("rangeBreakers")
  void 範囲を外れた値は違反になること(String expectedPath,
      Consumer<StudentUpdateRequest> breaker) {
    StudentUpdateRequest request = validRequest();
    breaker.accept(request);

    assertThat(violatedPaths(request)).contains(expectedPath);
  }

  static Stream<Arguments> rangeBreakers() {
    return Stream.of(
        Arguments.of("name",
            (Consumer<StudentUpdateRequest>) r -> r.setName("あ".repeat(101))),
        Arguments.of("age", (Consumer<StudentUpdateRequest>) r -> r.setAge(-1)),
        Arguments.of("age", (Consumer<StudentUpdateRequest>) r -> r.setAge(151)),
        Arguments.of("gender",
            (Consumer<StudentUpdateRequest>) r -> r.setGender("あ".repeat(11))));
  }

  // 受講生IDはURLのパスで受け取るため、このクラスには制約が無い。
  // 形式の検証はコントローラーの @PathVariable @Pattern が担う（ADR-0022）。
  @Test
  void 受講生IDのフィールドを持たないこと() {
    assertThat(StudentUpdateRequest.class.getDeclaredFields())
        .noneMatch(field -> "id".equals(field.getName()));
  }

  // ===== 詰め替え =====

  @Test
  void toStudentが全項目を移すこと() {
    Student actual = validRequest().toStudent(PATH_ID);

    assertAll(
        // id はボディではなくURLのパスから入る
        () -> assertThat(actual.getId()).isEqualTo(PATH_ID),
        () -> assertThat(actual.getName()).isEqualTo("山田太郎"),
        () -> assertThat(actual.getKanaName()).isEqualTo("ヤマダタロウ"),
        () -> assertThat(actual.getEmail()).isEqualTo("yamada@example.com"),
        () -> assertThat(actual.getNickname()).isEqualTo("たろう"),
        () -> assertThat(actual.getArea()).isEqualTo("東京都"),
        () -> assertThat(actual.getAge()).isEqualTo(25),
        () -> assertThat(actual.getGender()).isEqualTo("男性"),
        () -> assertThat(actual.getRemark()).isEqualTo("特になし"),
        () -> assertThat(actual.getIsDeleted()).isFalse());
  }

  // ===== JSONの束縛 =====

  private static final String VALID_JSON = """
      {
        "name": "山田太郎",
        "kanaName": "ヤマダタロウ",
        "email": "yamada@example.com",
        "nickname": "たろう",
        "area": "東京都",
        "age": 25,
        "gender": "男性",
        "remark": "特になし",
        "isDeleted": false
      }
      """;

  // これが落ちたら、クラスの階層とJSONの階層がずれたということ。
  @Test
  void 平坦なJSONが全項目束縛されること() {
    StudentUpdateRequest actual = mapper.readValue(VALID_JSON, StudentUpdateRequest.class);

    assertAll(
        () -> assertThat(actual.getName()).isEqualTo("山田太郎"),
        () -> assertThat(actual.getKanaName()).isEqualTo("ヤマダタロウ"),
        () -> assertThat(actual.getEmail()).isEqualTo("yamada@example.com"),
        () -> assertThat(actual.getNickname()).isEqualTo("たろう"),
        () -> assertThat(actual.getArea()).isEqualTo("東京都"),
        () -> assertThat(actual.getAge()).isEqualTo(25),
        () -> assertThat(actual.getGender()).isEqualTo("男性"),
        () -> assertThat(actual.getRemark()).isEqualTo("特になし"),
        () -> assertThat(actual.getIsDeleted()).isFalse());
  }

  // ADR-0022 より前の形式。student という箱に対応するフィールドが無いため、
  // Jackson は中身を読まずに黙って捨てる。エラーにはならない。
  // 旧形式のまま送ると全項目が null になり、@NotBlank が400で弾くことになる。
  @Test
  void 入れ子のJSONでは束縛されないこと() {
    String nestedJson = """
        {
          "student": {
            "id": "3f2504e0-4f89-41d3-9a0c-0305e82c3301",
            "name": "山田太郎",
            "kanaName": "ヤマダタロウ",
            "email": "yamada@example.com"
          },
          "studentCourses": [
            { "id": "7f8a9b0c-1d2e-4f30-8a1b-000000000001", "courseName": "Javaコース" }
          ]
        }
        """;

    StudentUpdateRequest actual = mapper.readValue(nestedJson, StudentUpdateRequest.class);

    assertAll(
        () -> assertThat(actual.getName()).isNull(),
        () -> assertThat(actual.getKanaName()).isNull(),
        () -> assertThat(actual.getEmail()).isNull());
  }

  // Jackson は出現順ではなく名前で突き合わせることの確認。
  // 「届いた順に詰めている」という誤解を固定で否定しておく。
  @Test
  void キーの順番を変えても同じ結果になること() {
    String reversedKeyJson = """
        {
          "isDeleted": false,
          "remark": "特になし",
          "gender": "男性",
          "age": 25,
          "area": "東京都",
          "nickname": "たろう",
          "email": "yamada@example.com",
          "kanaName": "ヤマダタロウ",
          "name": "山田太郎"
        }
        """;

    Student fromOrdered = mapper.readValue(VALID_JSON, StudentUpdateRequest.class)
        .toStudent(PATH_ID);
    Student fromReversed = mapper.readValue(reversedKeyJson, StudentUpdateRequest.class)
        .toStudent(PATH_ID);

    assertAll(
        () -> assertThat(fromReversed.getName()).isEqualTo(fromOrdered.getName()),
        () -> assertThat(fromReversed.getEmail()).isEqualTo(fromOrdered.getEmail()),
        () -> assertThat(fromReversed.getAge()).isEqualTo(fromOrdered.getAge()));
  }

  // id をボディで送っても入る場所が無いこと。URLのパスの値が常に勝つ（ADR-0022）。
  // これが落ちたら、誰かが id フィールドを足したということ。
  @Test
  void ボディで送ったIDが無視されること() {
    String idInBodyJson = """
        {
          "id": "11111111-1111-1111-1111-111111111111",
          "name": "山田太郎",
          "kanaName": "ヤマダタロウ",
          "email": "yamada@example.com"
        }
        """;

    Student actual = mapper.readValue(idInBodyJson, StudentUpdateRequest.class)
        .toStudent(PATH_ID);

    // 未知の項目として捨てられる。例外にはならない（ADR-0020 Q22）
    assertThat(actual.getId()).isEqualTo(PATH_ID);
  }

  // 型が合わない場合は Jackson が例外を投げる。本番では
  // HttpMessageNotReadableException に包まれて400になる（検証より前の段階）。
  @Test
  void 年齢に数値でない値を送ると変換に失敗すること() {
    String ageAsStringJson = """
        {
          "name": "山田太郎",
          "kanaName": "ヤマダタロウ",
          "email": "yamada@example.com",
          "age": "二十五"
        }
        """;

    assertThatThrownBy(() -> mapper.readValue(ageAsStringJson, StudentUpdateRequest.class))
        .isInstanceOf(JacksonException.class);
  }
}
