package com.raisetech.studentmanagement.controller.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.raisetech.studentmanagement.model.StudentCourse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link StudentCourseUpdateRequest} のテストです。
 *
 * <p>{@code PATCH /students/{studentId}/courses/{courseId}} のボディに対応します。
 * IDは2つともURLのパスで受け取るため、このクラスには {@code courseName} しかありません
 * （ADR-0022）。
 *
 * <p><b>フィールドが無いことを固定しているテストを消さないでください。</b>
 * {@code studentId} を足すと、他人のコースIDを送って書き換える経路が開きます。
 * 受講期間を足すと、サーバーが決める値（ADR-0020 Q15）をクライアントが指定できます。
 */
class StudentCourseUpdateRequestTest {

  private static final String PATH_COURSE_ID = "7f8a9b0c-1d2e-4f30-8a1b-000000000001";
  private static final String PATH_STUDENT_ID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";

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

  private Set<ConstraintViolation<StudentCourseUpdateRequest>> validate(String courseName) {
    StudentCourseUpdateRequest request = new StudentCourseUpdateRequest();
    request.setCourseName(courseName);

    return validator.validate(request);
  }

  @Test
  void コース名が正しければ違反がないこと() {
    assertThat(validate("Javaコース")).isEmpty();
  }

  @ParameterizedTest(name = "[{0}]")
  @ValueSource(strings = {"", "   "})
  void コース名が空なら違反になること(String courseName) {
    assertThat(validate(courseName)).isNotEmpty();
  }

  @Test
  void コース名が未設定なら違反になること() {
    assertThat(validate(null)).isNotEmpty();
  }

  @Test
  void コース名が101文字なら違反になること() {
    assertThat(validate("あ".repeat(101))).isNotEmpty();
  }

  @Test
  void toStudentCourseがパスのIDとコース名を設定すること() {
    StudentCourseUpdateRequest request = new StudentCourseUpdateRequest();
    request.setCourseName("Javaコース");

    StudentCourse actual = request.toStudentCourse(PATH_COURSE_ID, PATH_STUDENT_ID);

    assertAll(
        () -> assertThat(actual.getId()).isEqualTo(PATH_COURSE_ID),
        () -> assertThat(actual.getStudentId()).isEqualTo(PATH_STUDENT_ID),
        () -> assertThat(actual.getCourseName()).isEqualTo("Javaコース"),
        // 受講期間は更新対象外。SQLも course_name しか書き換えない（ADR-0020 Q15）
        () -> assertThat(actual.getStartDate()).isNull(),
        () -> assertThat(actual.getEndDate()).isNull());
  }

  // ADR-0020 Q8・Q15 が構造として守られていることをJSON側から固定する。
  // これが落ちたら、誰かがこのクラスにフィールドを足したということ。
  @Test
  void ボディで送った余計な項目が無視されること() {
    String extraFieldsJson = """
        {
          "id": "99999999-9999-9999-9999-999999999999",
          "studentId": "11111111-1111-1111-1111-111111111111",
          "courseName": "Javaコース",
          "startDate": "2000-01-01",
          "endDate": "2000-12-31"
        }
        """;

    StudentCourse actual = mapper
        .readValue(extraFieldsJson, StudentCourseUpdateRequest.class)
        .toStudentCourse(PATH_COURSE_ID, PATH_STUDENT_ID);

    assertAll(
        // 未知の項目として捨てられる。例外にはならない（ADR-0020 Q22）
        () -> assertThat(actual.getId()).isEqualTo(PATH_COURSE_ID),
        () -> assertThat(actual.getStudentId()).isEqualTo(PATH_STUDENT_ID),
        () -> assertThat(actual.getStartDate()).isNull(),
        () -> assertThat(actual.getEndDate()).isNull(),
        // 名前が合う項目は入っていること
        () -> assertThat(actual.getCourseName()).isEqualTo("Javaコース"));
  }

  @Test
  void IDのフィールドを持たないこと() {
    assertThat(StudentCourseUpdateRequest.class.getDeclaredFields())
        .extracting("name")
        .containsExactly("courseName");
  }
}
