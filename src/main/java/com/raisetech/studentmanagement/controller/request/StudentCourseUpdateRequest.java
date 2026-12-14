package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.model.StudentCourse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * コース情報の更新リクエストです。
 * {@code PATCH /students/{studentId}/courses/{courseId}} のボディ全体に対応します。
 *
 * <p><b>{@code id} / {@code studentId} / {@code startDate} / {@code endDate} の
 * フィールドを足してはいけません。</b> IDは2つともURLのパスで受け取り
 * （ADR-0022）、日付は更新対象外です。フィールドが無いことが ADR-0020 Q8 の
 * Java 層（親子の受講生IDの食い違いを400にする処理）を不要にしています。
 *
 * <p>他人のコースを書き換えられない保証は、SQLの
 * {@code AND student_id = #{studentId}} が担っています。
 *
 * <p><b>登録用（{@link StudentCourseCreateRequest}）と中身が同一になりました。</b>
 * ADR-0021 で分割した理由だった {@code id} の有無が ADR-0022 で消えたためです。
 * 統合するかどうかは未決定で、現時点では分けたままにしています。
 */
@Getter
@Setter
public class StudentCourseUpdateRequest {

  @NotBlank(message = "コース名は必須です")
  @Size(max = 100, message = "コース名は100文字以内で指定してください")
  private String courseName;

  /**
   * 自分の値と、URLのパスで受け取ったIDから {@link StudentCourse} を組み立てて返します。
   *
   * @param id URLのパスで受け取ったコースID
   * @param studentId URLのパスで受け取った受講生ID
   * @return コース情報（受講期間は null）
   */
  public StudentCourse toStudentCourse(String id, String studentId) {
    StudentCourse studentCourse = new StudentCourse();
    studentCourse.setId(id);
    studentCourse.setStudentId(studentId);
    studentCourse.setCourseName(courseName);

    return studentCourse;
  }
}
