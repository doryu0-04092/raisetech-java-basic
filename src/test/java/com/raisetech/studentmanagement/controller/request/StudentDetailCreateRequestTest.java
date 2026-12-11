package com.raisetech.studentmanagement.controller.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
 * <p><b>Springを起動しません。</b> {@code Validation.buildDefaultValidatorFactory()} で
 * Validator を直接作り、JSONの変換は {@link JsonMapper} を直接組みます。
 * モックもDBも使わないため、ミリ秒で終わります。
 *
 * <p><b>更新用のテストとの違いは、「無いこと」の検証が主役である点です。</b>
 * 登録用のクラスは、サーバーが決める6項目のフィールドを持ちません。
 * これは ADR-0020 Q7・Q15 を「約束」から「構造」に変えた結果です。
 *
 * <table border="1">
 *   <caption>フィールドを持たない6項目</caption>
 *   <tr><th>項目</th><th>誰が決めるか</th></tr>
 *   <tr><td>{@code student.id}</td><td>サービス層が {@code UUID.randomUUID()}</td></tr>
 *   <tr><td>{@code student.isDeleted}</td><td>登録SQLが {@code false} を直書き</td></tr>
 *   <tr><td>{@code studentCourses[].id}</td><td>サービス層が {@code UUID.randomUUID()}</td></tr>
 *   <tr><td>{@code studentCourses[].studentId}</td><td>サービス層が親の {@code id}</td></tr>
 *   <tr><td>{@code studentCourses[].startDate}</td><td>サービス層が当日</td></tr>
 *   <tr><td>{@code studentCourses[].endDate}</td><td>サービス層が開始日の1年後</td></tr>
 * </table>
 *
 * <p><b>「無いこと」はコンパイルエラーでは守れません。</b>
 * 誰かが便利だと思ってフィールドを足しても、コンパイルは通り、他のテストも通ります。
 * 通らなくなるのはこのクラスの {@code サーバーが決める項目は...} のテストだけです。
 * 足した瞬間にマスアサインメントの穴が開くため、ここで固定しています。
 *
 * <p><b>ここで検証できないこと。</b>
 * URLのパス、{@code @Valid} の付け忘れ、400応答が ProblemDetail の形かどうかは
 * 見ていません。これらは {@code @WebMvcTest} の担当ですが、Spring Boot 4 では
 * 別の成果物（{@code spring-boot-starter-webmvc-test}）に分かれており、
 * <b>現在はクラスパスに存在しません</b>（ADR-0002）。
 *
 * <p>サーバーが実際に値を設定することは {@code StudentServiceTest} の担当です。
 * ここで見るのは「クライアントが値を送り込めないこと」だけです。
 */
class StudentDetailCreateRequestTest {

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
  private StudentDetailCreateRequest 正常なリクエスト() {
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

  /** 違反した項目のパスを集めます。 */
  private List<String> 違反した項目(StudentDetailCreateRequest request) {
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
    assertThat(違反した項目(正常なリクエスト())).isEmpty();
  }

  // 任意項目を省略しても通ること。更新用の @NotBlank 付き id と対になる確認で、
  // 「登録では id を送らないのが正常」という状態を固定する。
  @Test
  void 任意項目を省略しても違反がないこと() {
    StudentDetailCreateRequest request = 正常なリクエスト();
    request.getStudent().setNickname(null);
    request.getStudent().setArea(null);
    request.getStudent().setAge(null);
    request.getStudent().setGender(null);
    request.getStudent().setRemark(null);

    assertThat(違反した項目(request)).isEmpty();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("必須項目を崩す手順")
  void 必須項目が空の場合は違反になること(String 期待するパス,
      Consumer<StudentDetailCreateRequest> 崩す) {
    StudentDetailCreateRequest request = 正常なリクエスト();
    崩す.accept(request);

    assertThat(違反した項目(request)).contains(期待するパス);
  }

  // 入れ子の要素まで @Valid が伝播していることの確認も兼ねる。
  // @Valid が無いと、ここに挙げたパスは1つも報告されない。
  static Stream<Arguments> 必須項目を崩す手順() {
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
    StudentDetailCreateRequest request = 正常なリクエスト();
    request.getStudent().setEmail("メールアドレスではない");

    assertThat(違反した項目(request)).contains("student.email");
  }

  @Test
  void 年齢が範囲外の場合は違反になること() {
    StudentDetailCreateRequest request = 正常なリクエスト();
    request.getStudent().setAge(151);

    assertThat(違反した項目(request)).contains("student.age");
  }

  @Test
  void 受講生が未設定の場合は違反になること() {
    StudentDetailCreateRequest request = 正常なリクエスト();
    request.setStudent(null);

    assertThat(違反した項目(request)).contains("student");
  }

  // ADR-0020 Q11。コース0件の受講生を作れないようにする。
  // DBでは強制できない（MySQLに「子が1件以上」の手段が無い）ためアプリ層のみの保証。
  @Test
  void コース情報が空配列の場合は違反になること() {
    StudentDetailCreateRequest request = 正常なリクエスト();
    request.setStudentCourses(new ArrayList<>());

    assertThat(違反した項目(request)).contains("studentCourses");
  }

  @Test
  void コース情報が未設定の場合は違反になること() {
    StudentDetailCreateRequest request = 正常なリクエスト();
    request.setStudentCourses(null);

    assertThat(違反した項目(request)).contains("studentCourses");
  }

  // ------------------------------------------------------------------
  // toStudentDetail（詰め替え）
  // ------------------------------------------------------------------

  // 詰め替え漏れを止めるためのテスト。判断はゼロだが、1行抜けると
  // その項目だけが静かに登録されなくなる。型では防げないのでここで固定する。
  @Test
  void toStudentDetailが全項目を移すこと() {
    StudentDetail actual = 正常なリクエスト().toStudentDetail();

    Student student = actual.getStudent();
    assertThat(student.getName()).isEqualTo("山田太郎");
    assertThat(student.getKanaName()).isEqualTo("ヤマダタロウ");
    assertThat(student.getEmail()).isEqualTo("yamada@example.com");
    assertThat(student.getNickname()).isEqualTo("たろう");
    assertThat(student.getArea()).isEqualTo("東京都");
    assertThat(student.getAge()).isEqualTo(25);
    assertThat(student.getGender()).isEqualTo("男性");
    assertThat(student.getRemark()).isEqualTo("特になし");

    assertThat(actual.getStudentCourses()).hasSize(1);
    assertThat(actual.getStudentCourses().get(0).getCourseName()).isEqualTo("Javaコース");
  }

  // サーバーが決める6項目を null のまま渡すこと。サービス層が設定する。
  @Test
  void toStudentDetailはサーバーが決める6項目を設定しないこと() {
    StudentDetail actual = 正常なリクエスト().toStudentDetail();

    assertThat(actual.getStudent().getId()).isNull();
    assertThat(actual.getStudent().getIsDeleted()).isNull();

    StudentCourse course = actual.getStudentCourses().get(0);
    assertThat(course.getId()).isNull();
    assertThat(course.getStudentId()).isNull();
    assertThat(course.getStartDate()).isNull();
    assertThat(course.getEndDate()).isNull();
  }

  // @NotEmpty があるためAPI経由では到達しないが、サービス層が null を許容する
  // 作りなので、ここでも潰さないことを固定しておく。
  @Test
  void toStudentDetailはコース情報がnullならnullのまま渡すこと() {
    StudentDetailCreateRequest request = 正常なリクエスト();
    request.setStudentCourses(null);

    assertThat(request.toStudentDetail().getStudentCourses()).isNull();
  }

  // ------------------------------------------------------------------
  // JSONの束縛（Jackson を通る唯一のテスト群）
  // ------------------------------------------------------------------

  private static final String 正常なJSON = """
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
        mapper.readValue(正常なJSON, StudentDetailCreateRequest.class);

    // まず箱があること。ここが null なら階層がずれている
    assertThat(actual.getStudent()).isNotNull();

    assertThat(actual.getStudent().getName()).isEqualTo("山田太郎");
    assertThat(actual.getStudent().getKanaName()).isEqualTo("ヤマダタロウ");
    assertThat(actual.getStudent().getEmail()).isEqualTo("yamada@example.com");
    assertThat(actual.getStudent().getNickname()).isEqualTo("たろう");
    assertThat(actual.getStudent().getArea()).isEqualTo("東京都");
    assertThat(actual.getStudent().getAge()).isEqualTo(25);
    assertThat(actual.getStudent().getGender()).isEqualTo("男性");
    assertThat(actual.getStudent().getRemark()).isEqualTo("特になし");

    assertThat(actual.getStudentCourses()).hasSize(1);
    assertThat(actual.getStudentCourses().get(0).getCourseName()).isEqualTo("Javaコース");
  }

  // 平坦な構造で実装した状態の再現。Jackson は名前で突き合わせるため、
  // student という箱に対応するフィールドが無ければ中身は読まれない。
  @Test
  void 平坦なJSONでは受講生が束縛されないこと() {
    String 平坦なJSON = """
        {
          "name": "山田太郎",
          "kanaName": "ヤマダタロウ",
          "email": "yamada@example.com",
          "studentCourses": [ { "courseName": "Javaコース" } ]
        }
        """;

    StudentDetailCreateRequest actual =
        mapper.readValue(平坦なJSON, StudentDetailCreateRequest.class);

    assertThat(actual.getStudent()).isNull();
    assertThat(actual.getStudentCourses()).hasSize(1);
  }

  // Jackson は出現順ではなく名前で突き合わせることの確認。
  @Test
  void キーの順番を変えても同じ結果になること() {
    String 逆順のJSON = """
        {
          "studentCourses": [ { "courseName": "Javaコース" } ],
          "student": {
            "remark": "特になし", "gender": "男性", "age": 25, "area": "東京都",
            "nickname": "たろう", "email": "yamada@example.com",
            "kanaName": "ヤマダタロウ", "name": "山田太郎"
          }
        }
        """;

    StudentDetailCreateRequest 正順 =
        mapper.readValue(正常なJSON, StudentDetailCreateRequest.class);
    StudentDetailCreateRequest 逆順 =
        mapper.readValue(逆順のJSON, StudentDetailCreateRequest.class);

    assertThat(逆順).usingRecursiveComparison().isEqualTo(正順);
  }

  // このクラスの主役。ADR-0020 Q7・Q15 が構造として守られていることを固定する。
  // 誰かが6項目のどれかをフィールドとして足したら、ここだけが落ちる。
  @Test
  void サーバーが決める6項目はJSONで送っても無視されること() {
    String 余計な項目を含むJSON = """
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
        .readValue(余計な項目を含むJSON, StudentDetailCreateRequest.class)
        .toStudentDetail();

    // 未知の項目として捨てられる。例外にはならない（ADR-0020 Q22）
    assertThat(actual.getStudent().getId()).isNull();
    assertThat(actual.getStudent().getIsDeleted()).isNull();

    StudentCourse course = actual.getStudentCourses().get(0);
    assertThat(course.getId()).isNull();
    assertThat(course.getStudentId()).isNull();
    assertThat(course.getStartDate()).isNull();
    assertThat(course.getEndDate()).isNull();

    // 名前が合う項目は入っていること（捨てられたのは余計な6つだけ）
    assertThat(actual.getStudent().getName()).isEqualTo("山田太郎");
    assertThat(course.getCourseName()).isEqualTo("Javaコース");
  }

  // 型が合わない場合は Jackson が例外を投げる。本番では
  // HttpMessageNotReadableException に包まれて400になる（検証より前の段階）。
  @Test
  void 年齢に数値でない値を送ると変換に失敗すること() {
    String 年齢が文字列のJSON = """
        {
          "student": {
            "name": "山田太郎", "kanaName": "ヤマダタロウ",
            "email": "yamada@example.com", "age": "二十五"
          },
          "studentCourses": [ { "courseName": "Javaコース" } ]
        }
        """;

    assertThatThrownBy(
        () -> mapper.readValue(年齢が文字列のJSON, StudentDetailCreateRequest.class))
        .isInstanceOf(JacksonException.class);
  }
}
