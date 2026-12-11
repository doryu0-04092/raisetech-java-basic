package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.validation.ValidationPattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * コース情報の更新リクエストです。
 * {@code POST /updateStudent} のボディに含まれる配列の1要素に対応します。
 *
 * <p><b>{@code studentId} / {@code startDate} / {@code endDate} のフィールドを
 * 足してはいけません。</b> {@code studentId} は親の {@code student.id} から埋め、
 * 日付は更新対象外です。フィールドが無いことが ADR-0020 Q8 の Java 層
 * （親子の受講生IDの食い違いを400にする処理）を不要にしています。
 *
 * <p>他人のコースを書き換えられない保証は、SQLの
 * {@code AND student_id = #{studentId}} が担っています。
 *
 * <p>{@code id} は必須です。登録用（{@link StudentCourseCreateRequest}）では
 * サーバーが採番するため逆に持ちません。
 */
@Getter
@Setter
public class StudentCourseUpdateRequest {

  @NotBlank(message = "コースIDは必須です")
  @Pattern(regexp = ValidationPattern.UUID, message = "コースIDはUUID形式で指定してください")
  private String id;

  @NotBlank(message = "コース名は必須です")
  @Size(max = 100, message = "コース名は100文字以内で指定してください")
  private String courseName;

  /**
   * 自分の値から {@link StudentCourse} を組み立てて返します。
   *
   * <p>{@code studentId} は設定しません。サービス層が親の受講生IDで埋めます。
   *
   * @return コース情報
   */
  StudentCourse toStudentCourse() {
    StudentCourse studentCourse = new StudentCourse();
    studentCourse.setId(id);
    studentCourse.setCourseName(courseName);

    return studentCourse;
  }
}
