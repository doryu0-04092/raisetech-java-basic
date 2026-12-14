package com.raisetech.studentmanagement.controller.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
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
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link StudentDetailCreateRequest} のテストです。
 *
 * <p>Springを起動しません。Validator と {@link JsonMapper} を直接作ります。
 *
 * <p><b>このクラスの主役は「無いこと」の検証です。</b>
 * 登録用のリクエストクラスは、サーバーが決める6項目のフィールドを持ちません。
 * これは ADR-0020 Q7・Q15 を約束から構造に変えた結果です。
 *
 * <pre>
 * student.id / student.isDeleted
 * studentCourses[].id / studentId / startDate / endDate
 * </pre>
 *
 * <p><b>「無いこと」はコンパイルエラーでは守れません。</b>
 * 誰かがフィールドを足してもコンパイルは通り、他のテストも通ります。
 * 落ちるのは {@code サーバーが決める6項目はJSONで送っても無視されること} だけです。
 * 足した瞬間にマスアサインメントの穴が開きます。
 *
 * <p><b>JSON を通すテストを消さないでください。</b> オブジェクトを直接組むテストは
 * Jackson を通らないため、クラスの階層とJSONの階層のずれが見えません（ADR-0021）。
 *
 * <p><b>{@code application.properties} に {@code spring.jackson.*} を追加する場合は、
 * 素の {@link JsonMapper} を使う判断を見直してください。</b>
 *
 * <p>サーバーが実際に値を設定することは {@code StudentServiceTest} の担当です。
 * ここで見るのは「クライアントが値を送り込めないこと」だけです。
 * URLのパスと応答の形は Issue #2 の担当です。
 */
class StudentDetailCreateRequestTest {

  private static ValidatorFactory factory;
  private static Validator validator;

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
  private StudentDetailCreateRequest validRequest() {
    StudentCreateRequest student = new StudentCreateRequest();
    student.setName("山田太郎");
    student.setKanaName("ヤマダタロウ");
    student.setEmail("yamada@example.com");
    student.setNickname("たろう");
    student.setArea("東京都");
    student.setAge(25);
    student.setGender("男性");
    student.setRemark("特になし");

    StudentCourseCreateRequest course = new StudentCourseCreateRequest();
    course.setCourseName("Javaコース");

    List<StudentCourseCreateRequest> courses = new ArrayList<>();
    courses.add(course);

    StudentDetailCreateRequest request = new StudentDetailCreateRequest();
    request.setStudent(student);
    request.setStudentCourses(courses);

    return request;
  }

  /** violatedPathsのパスを集めます。 */
  private List<String> violatedPaths(StudentDetailCreateRequest request) {
    Set<ConstraintViolation<StudentDetailCreateRequest>> violations = validator.validate(request);

    return violations.stream()
        .map(v -> v.getPropertyPath().toString())
        .toList();
  }

  // ------------------------------------------------------------------
  // 制約の発火
  // ------------------------------------------------------------------

  @Test
  void 全項目を正しく埋めた場合は違反がないこと() {
    assertThat(violatedPaths(validRequest())).isEmpty();
  }

  // 任意項目を省略しても通ること。更新用の @NotBlank 付き id と対になる確認で、
  // 「登録では id を送らないのが正常」という状態を固定する。
  @Test
  void 任意項目を省略しても違反がないこと() {
    StudentDetailCreateRequest request = validRequest();
    request.getStudent().setNickname(null);
    request.getStudent().setArea(null);
    request.getStudent().setAge(null);
    request.getStudent().setGender(null);
    request.getStudent().setRemark(null);

    assertThat(violatedPaths(request)).isEmpty();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("requiredFieldBreakers")
  void 必須項目が空の場合は違反になること(String expectedPath,
      Consumer<StudentDetailCreateRequest> breaker) {
    StudentDetailCreateRequest request = validRequest();
    breaker.accept(request);

    assertThat(violatedPaths(request)).contains(expectedPath);
  }

  // 入れ子の要素まで @Valid が伝播していることの確認も兼ねる。
  // @Valid が無いと、ここに挙げたパスは1つも報告されない。
  static Stream<Arguments> requiredFieldBreakers() {
    return Stream.of(
        Arguments.of("student.name",
            (Consumer<StudentDetailCreateRequest>) r -> r.getStudent().setName("")),
        Arguments.of("student.kanaName",
            (Consumer<StudentDetailCreateRequest>) r -> r.getStudent().setKanaName("")),
        Arguments.of("student.email",
            (Consumer<StudentDetailCreateRequest>) r -> r.getStudent().setEmail("")),
        Arguments.of("studentCourses[0].courseName",
            (Consumer<StudentDetailCreateRequest>) r ->
                r.getStudentCourses().get(0).setCourseName("")));
  }

  @Test
  void メールアドレスの形式が不正な場合は違反になること() {
    StudentDetailCreateRequest request = validRequest();
    request.getStudent().setEmail("メールアドレスではない");

    assertThat(violatedPaths(request)).contains("student.email");
  }

  @Test
  void 年齢が範囲外の場合は違反になること() {
    StudentDetailCreateRequest request = validRequest();
    request.getStudent().setAge(151);

    assertThat(violatedPaths(request)).contains("student.age");
  }

  @Test
  void 受講生が未設定の場合は違反になること() {
    StudentDetailCreateRequest request = validRequest();
    request.setStudent(null);

    assertThat(violatedPaths(request)).contains("student");
  }

  // ADR-0020 Q11。コース0件の受講生を作れないようにする。
  // DBでは強制できない（MySQLに「子が1件以上」の手段が無い）ためアプリ層のみの保証。
  @Test
  void コース情報が空配列の場合は違反になること() {
    StudentDetailCreateRequest request = validRequest();
    request.setStudentCourses(new ArrayList<>());

    assertThat(violatedPaths(request)).contains("studentCourses");
  }

  @Test
  void コース情報が未設定の場合は違反になること() {
    StudentDetailCreateRequest request = validRequest();
    request.setStudentCourses(null);

    assertThat(violatedPaths(request)).contains("studentCourses");
  }

  // [null] は要素が1つあるため @NotEmpty を通ってしまう。
  // 要素側の @NotNull が無いと、違反0件のまま toStudentDetail に届き、
  // StudentCourseCreateRequest::toStudentCourse が NullPointerException で落ちる（500）。
  @Test
  void コース情報の要素がnullの場合は違反になること() {
    StudentDetailCreateRequest request = validRequest();
    List<StudentCourseCreateRequest> courses = new ArrayList<>();
    courses.add(null);
    request.setStudentCourses(courses);

    assertThat(violatedPaths(request)).contains("studentCourses[0].<list element>");
  }

  // 正しい要素と null が混ざった場合も弾くこと。
  // 先頭だけを見る実装になっていないかの確認。
  @Test
  void コース情報に正しい要素とnullが混ざる場合も違反になること() {
    StudentDetailCreateRequest request = validRequest();
    request.getStudentCourses().add(null);

    assertThat(violatedPaths(request)).contains("studentCourses[1].<list element>");
  }

  // ------------------------------------------------------------------
  // toStudentDetail（詰め替え）
  // ------------------------------------------------------------------

  // 詰め替え漏れを止めるためのテスト。判断はゼロだが、1行抜けると
  // その項目だけが静かに登録されなくなる。型では防げないのでここで固定する。
  @Test
  void toStudentDetailが全項目を移すこと() {
    StudentDetail actual = validRequest().toStudentDetail();

    Student student = actual.getStudent();
    assertThat(actual.getStudentCourses()).hasSize(1);

    // 移し漏れが複数あっても1回で全件分かるように束ねる。
    assertAll(
        () -> assertThat(student.getName()).isEqualTo("山田太郎"),
        () -> assertThat(student.getKanaName()).isEqualTo("ヤマダタロウ"),
        () -> assertThat(student.getEmail()).isEqualTo("yamada@example.com"),
        () -> assertThat(student.getNickname()).isEqualTo("たろう"),
        () -> assertThat(student.getArea()).isEqualTo("東京都"),
        () -> assertThat(student.getAge()).isEqualTo(25),
        () -> assertThat(student.getGender()).isEqualTo("男性"),
        () -> assertThat(student.getRemark()).isEqualTo("特になし"),
        () -> assertThat(actual.getStudentCourses().get(0).getCourseName())
            .isEqualTo("Javaコース"));
  }

  // サーバーが決める6項目を null のまま渡すこと。サービス層が設定する。
  @Test
  void toStudentDetailはサーバーが決める6項目を設定しないこと() {
    StudentDetail actual = validRequest().toStudentDetail();

    StudentCourse course = actual.getStudentCourses().get(0);

    assertAll(
        () -> assertThat(actual.getStudent().getId()).isNull(),
        () -> assertThat(actual.getStudent().getIsDeleted()).isNull(),
        () -> assertThat(course.getId()).isNull(),
        () -> assertThat(course.getStudentId()).isNull(),
        () -> assertThat(course.getStartDate()).isNull(),
        () -> assertThat(course.getEndDate()).isNull());
  }

  // @NotEmpty があるためAPI経由では到達しないが、サービス層が null を許容する
  // 作りなので、ここでも潰さないことを固定しておく。
  @Test
  void toStudentDetailはコース情報がnullならnullのまま渡すこと() {
    StudentDetailCreateRequest request = validRequest();
    request.setStudentCourses(null);

    assertThat(request.toStudentDetail().getStudentCourses()).isNull();
  }

  // ------------------------------------------------------------------
  // JSONの束縛（Jackson を通る唯一のテスト群）
  // ------------------------------------------------------------------

  private static final String VALID_JSON = """
      {
        "student": {
          "name": "山田太郎",
          "kanaName": "ヤマダタロウ",
          "email": "yamada@example.com",
          "nickname": "たろう",
          "area": "東京都",
          "age": 25,
          "gender": "男性",
          "remark": "特になし"
        },
        "studentCourses": [
          { "courseName": "Javaコース" }
        ]
      }
      """;

  // Spring Boot が @RequestBody で使うのと同じ既定設定。
  // 未知の項目で落とさない設定（ADR-0020 Q22）も既定のままで一致している。
  private final JsonMapper mapper = JsonMapper.builder().build();

  // これが落ちたら、クラスの階層とJSONの階層がずれたということ。
  // 更新側では平坦な構造で実装して400を出した（2026-12-12）。同じ事故を登録側で防ぐ。
  @Test
  void JSONの入れ子が全項目束縛されること() {
    StudentDetailCreateRequest actual =
        mapper.readValue(VALID_JSON, StudentDetailCreateRequest.class);

    // まず箱があること。ここが null なら階層がずれている。
    // assertAll の外に置く。null のまま中に入れると NPE が全件に並び、原因が見えなくなる。
    assertThat(actual.getStudent()).isNotNull();
    assertThat(actual.getStudentCourses()).hasSize(1);

    assertAll(
        () -> assertThat(actual.getStudent().getName()).isEqualTo("山田太郎"),
        () -> assertThat(actual.getStudent().getKanaName()).isEqualTo("ヤマダタロウ"),
        () -> assertThat(actual.getStudent().getEmail()).isEqualTo("yamada@example.com"),
        () -> assertThat(actual.getStudent().getNickname()).isEqualTo("たろう"),
        () -> assertThat(actual.getStudent().getArea()).isEqualTo("東京都"),
        () -> assertThat(actual.getStudent().getAge()).isEqualTo(25),
        () -> assertThat(actual.getStudent().getGender()).isEqualTo("男性"),
        () -> assertThat(actual.getStudent().getRemark()).isEqualTo("特になし"),
        () -> assertThat(actual.getStudentCourses().get(0).getCourseName())
            .isEqualTo("Javaコース"));
  }

  // 平坦な構造で実装した状態の再現。Jackson は名前で突き合わせるため、
  // student という箱に対応するフィールドが無ければ中身は読まれない。
  @Test
  void 平坦なJSONでは受講生が束縛されないこと() {
    String flatJson = """
        {
          "name": "山田太郎",
          "kanaName": "ヤマダタロウ",
          "email": "yamada@example.com",
          "studentCourses": [ { "courseName": "Javaコース" } ]
        }
        """;

    StudentDetailCreateRequest actual =
        mapper.readValue(flatJson, StudentDetailCreateRequest.class);

    assertThat(actual.getStudent()).isNull();
    assertThat(actual.getStudentCourses()).hasSize(1);
  }

  // Jackson は出現順ではなく名前で突き合わせることの確認。
  @Test
  void キーの順番を変えても同じ結果になること() {
    String reversedKeyJson = """
        {
          "studentCourses": [ { "courseName": "Javaコース" } ],
          "student": {
            "remark": "特になし", "gender": "男性", "age": 25, "area": "東京都",
            "nickname": "たろう", "email": "yamada@example.com",
            "kanaName": "ヤマダタロウ", "name": "山田太郎"
          }
        }
        """;

    StudentDetailCreateRequest inOrder =
        mapper.readValue(VALID_JSON, StudentDetailCreateRequest.class);
    StudentDetailCreateRequest reversed =
        mapper.readValue(reversedKeyJson, StudentDetailCreateRequest.class);

    assertThat(reversed).usingRecursiveComparison().isEqualTo(inOrder);
  }

  // このクラスの主役。ADR-0020 Q7・Q15 が構造として守られていることを固定する。
  // 誰かが6項目のどれかをフィールドとして足したら、ここだけが落ちる。
  @Test
  void サーバーが決める6項目はJSONで送っても無視されること() {
    String extraFieldsJson = """
        {
          "student": {
            "id": "11111111-1111-1111-1111-111111111111",
            "isDeleted": true,
            "name": "山田太郎",
            "kanaName": "ヤマダタロウ",
            "email": "yamada@example.com"
          },
          "studentCourses": [
            {
              "id": "22222222-2222-2222-2222-222222222222",
              "studentId": "33333333-3333-3333-3333-333333333333",
              "courseName": "Javaコース",
              "startDate": "2000-01-01",
              "endDate": "2000-12-31"
            }
          ]
        }
        """;

    StudentDetail actual = mapper
        .readValue(extraFieldsJson, StudentDetailCreateRequest.class)
        .toStudentDetail();

    StudentCourse course = actual.getStudentCourses().get(0);

    assertAll(
        // 未知の項目として捨てられる。例外にはならない（ADR-0020 Q22）
        () -> assertThat(actual.getStudent().getId()).isNull(),
        () -> assertThat(actual.getStudent().getIsDeleted()).isNull(),
        () -> assertThat(course.getId()).isNull(),
        () -> assertThat(course.getStudentId()).isNull(),
        () -> assertThat(course.getStartDate()).isNull(),
        () -> assertThat(course.getEndDate()).isNull(),
        // 名前が合う項目は入っていること（捨てられたのは余計な6つだけ）
        () -> assertThat(actual.getStudent().getName()).isEqualTo("山田太郎"),
        () -> assertThat(course.getCourseName()).isEqualTo("Javaコース"));
  }

  // 型が合わない場合は Jackson が例外を投げる。本番では
  // HttpMessageNotReadableException に包まれて400になる（検証より前の段階）。
  @Test
  void 年齢に数値でない値を送ると変換に失敗すること() {
    String ageAsStringJson = """
        {
          "student": {
            "name": "山田太郎", "kanaName": "ヤマダタロウ",
            "email": "yamada@example.com", "age": "二十五"
          },
          "studentCourses": [ { "courseName": "Javaコース" } ]
        }
        """;

    assertThatThrownBy(
        () -> mapper.readValue(ageAsStringJson, StudentDetailCreateRequest.class))
        .isInstanceOf(JacksonException.class);
  }
}
