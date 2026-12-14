package com.raisetech.studentmanagement.controller.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;

import com.raisetech.studentmanagement.domain.StudentSearchCriteria;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * {@link StudentSearchCondition} のテストです。
 *
 * <p>検証しているのは3種類です。
 * <ol>
 *   <li>制約が発火すること（文字数・年齢の範囲・年齢の上下関係）</li>
 *   <li>{@code toCriteria()} に詰め替え漏れが無いこと</li>
 *   <li>空文字が null に直ること</li>
 * </ol>
 *
 * <p>3番目が落ちると、SQLに {@code LIKE '%%'} が並びます。
 * 結果は全件のままなので画面では気づけません（ADR-0033）。
 */
class StudentSearchConditionTest {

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

  private List<String> violatedPaths(StudentSearchCondition condition) {
    Set<ConstraintViolation<StudentSearchCondition>> violations = validator.validate(condition);

    return violations.stream()
        .map(v -> v.getPropertyPath().toString())
        .toList();
  }

  // ===== 制約 =====

  @Test
  void 条件を一つも指定しなくても違反がないこと() {
    assertThat(violatedPaths(new StudentSearchCondition())).isEmpty();
  }

  @Test
  void 全項目を正しく埋めた場合は違反がないこと() {
    assertThat(violatedPaths(fullCondition())).isEmpty();
  }

  @ParameterizedTest(name = "{0}={1}")
  @CsvSource({
      "name, 101",
      "kanaName, 101",
      "nickname, 51",
      "email, 256",
      "area, 101",
      "gender, 11",
      "remark, 256",
      "courseName, 101"
  })
  void 文字数の上限を超えると違反になること(String field, int length) {
    StudentSearchCondition condition = new StudentSearchCondition();
    String tooLong = "あ".repeat(length);
    switch (field) {
      case "name" -> condition.setName(tooLong);
      case "kanaName" -> condition.setKanaName(tooLong);
      case "nickname" -> condition.setNickname(tooLong);
      case "email" -> condition.setEmail(tooLong);
      case "area" -> condition.setArea(tooLong);
      case "gender" -> condition.setGender(tooLong);
      case "remark" -> condition.setRemark(tooLong);
      default -> condition.setCourseName(tooLong);
    }

    assertThat(violatedPaths(condition)).contains(field);
  }

  @ParameterizedTest(name = "ageFrom={0} ageTo={1}")
  @CsvSource({"-1, ", "151, ", ", -1", ", 151"})
  void 年齢が範囲外なら違反になること(Integer ageFrom, Integer ageTo) {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setAgeFrom(ageFrom);
    condition.setAgeTo(ageTo);

    assertThat(violatedPaths(condition)).isNotEmpty();
  }

  // 0件を返すと「該当者がいない」のか「条件が逆」なのか区別がつかない（ADR-0033）。
  @Test
  void 年齢の下限が上限を超えていると違反になること() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setAgeFrom(30);
    condition.setAgeTo(20);

    assertThat(violatedPaths(condition)).contains("ageRangeValid");
  }

  @Test
  void 年齢の下限と上限が同じなら違反にならないこと() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setAgeFrom(25);
    condition.setAgeTo(25);

    assertThat(violatedPaths(condition)).isEmpty();
  }

  @Test
  void 年齢が片方だけなら上下関係を見ないこと() {
    StudentSearchCondition onlyFrom = new StudentSearchCondition();
    onlyFrom.setAgeFrom(30);

    StudentSearchCondition onlyTo = new StudentSearchCondition();
    onlyTo.setAgeTo(20);

    assertAll(
        () -> assertThat(violatedPaths(onlyFrom)).isEmpty(),
        () -> assertThat(violatedPaths(onlyTo)).isEmpty());
  }

  // ===== 詰め替え =====

  private StudentSearchCondition fullCondition() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setId("3f2504e0-4f89-41d3-9a0c-0305e82c3301");
    condition.setName("山田");
    condition.setKanaName("ヤマダ");
    condition.setNickname("タロウ");
    condition.setEmail("yamada@");
    condition.setArea("東京");
    condition.setAgeFrom(20);
    condition.setAgeTo(29);
    condition.setGender("男性");
    condition.setRemark("備考");
    condition.setIsDeleted(false);
    condition.setCourseName("Java");
    condition.setStudentId("3f2504e0-4f89-41d3-9a0c-0305e82c3302");

    return condition;
  }

  // 項目を足したら toCriteria にも代入を足すこと。
  // 書き忘れてもコンパイルは通り、その条件だけが静かに効かなくなる。
  @Test
  void toCriteriaが全項目を移すこと() {
    StudentSearchCriteria actual = fullCondition().toCriteria();

    assertAll(
        () -> assertThat(actual.getId()).isEqualTo("3f2504e0-4f89-41d3-9a0c-0305e82c3301"),
        () -> assertThat(actual.getName()).isEqualTo("山田"),
        () -> assertThat(actual.getKanaName()).isEqualTo("ヤマダ"),
        () -> assertThat(actual.getNickname()).isEqualTo("タロウ"),
        () -> assertThat(actual.getEmail()).isEqualTo("yamada@"),
        () -> assertThat(actual.getArea()).isEqualTo("東京"),
        () -> assertThat(actual.getAgeFrom()).isEqualTo(20),
        () -> assertThat(actual.getAgeTo()).isEqualTo(29),
        () -> assertThat(actual.getGender()).isEqualTo("男性"),
        () -> assertThat(actual.getRemark()).isEqualTo("備考"),
        () -> assertThat(actual.getIsDeleted()).isFalse(),
        () -> assertThat(actual.getCourseName()).isEqualTo("Java"),
        () -> assertThat(actual.getStudentId())
            .isEqualTo("3f2504e0-4f89-41d3-9a0c-0305e82c3302"));
  }

  // ===== 空文字の扱い =====

  // 画面の検索フォームは入力しなかった欄も空文字で送る。
  // 値として渡ると LIKE '%%' が条件に並ぶ（ADR-0033）。
  @Test
  void 空文字がnullに直ること() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setName("");
    condition.setKanaName("");
    condition.setNickname("");
    condition.setEmail("");
    condition.setArea("");
    condition.setGender("");
    condition.setRemark("");
    condition.setCourseName("");
    condition.setId("");
    condition.setStudentId("");

    StudentSearchCriteria actual = condition.toCriteria();

    assertAll(
        () -> assertThat(actual.getName()).isNull(),
        () -> assertThat(actual.getKanaName()).isNull(),
        () -> assertThat(actual.getNickname()).isNull(),
        () -> assertThat(actual.getEmail()).isNull(),
        () -> assertThat(actual.getArea()).isNull(),
        () -> assertThat(actual.getGender()).isNull(),
        () -> assertThat(actual.getRemark()).isNull(),
        () -> assertThat(actual.getCourseName()).isNull(),
        () -> assertThat(actual.getId()).isNull(),
        () -> assertThat(actual.getStudentId()).isNull());
  }

  @Test
  void 空白だけの値もnullに直ること() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setName("   ");

    assertThat(condition.toCriteria().getName()).isNull();
  }

  // 検証済みのオブジェクトを書き換えると、エラー応答に出る値が検証時と変わる。
  @Test
  void toCriteriaが自分自身を書き換えないこと() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setName("");

    condition.toCriteria();

    assertThat(condition.getName()).isEmpty();
  }

  // ===== JOIN の要否 =====

  @Test
  void コース側の条件がなければJOINが不要と判定されること() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setName("山田");

    assertThat(condition.toCriteria().isCourseConditionPresent()).isFalse();
  }

  @Test
  void コース名を指定するとJOINが必要と判定されること() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setCourseName("Java");

    assertThat(condition.toCriteria().isCourseConditionPresent()).isTrue();
  }

  // 空文字のまま JOIN が必要と判定されると、不要な JOIN が毎回走る。
  @Test
  void コース名が空文字ならJOINが不要と判定されること() {
    StudentSearchCondition condition = new StudentSearchCondition();
    condition.setCourseName("");

    assertThat(condition.toCriteria().isCourseConditionPresent()).isFalse();
  }
}
