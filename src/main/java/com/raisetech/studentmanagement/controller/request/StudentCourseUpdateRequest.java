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
 * <p><b>更新で受け付ける項目だけを持ちます（ADR-0021）。</b>
 * {@code StudentCourse} が持つ5項目のうち、ここにあるのは2項目だけです。
 *
 * <table border="1">
 *   <caption>除いた項目とその理由</caption>
 *   <tr><th>項目</th><th>理由</th></tr>
 *   <tr><td>{@code studentId}</td>
 *       <td>親の {@code student.id} から埋めるため、クライアントは送らない</td></tr>
 *   <tr><td>{@code startDate} / {@code endDate}</td>
 *       <td>更新対象外。SQLは {@code course_name} だけを更新する</td></tr>
 * </table>
 *
 * <p><b>{@code studentId} を持たないことが ADR-0020 Q8 の Java 層を不要にしています。</b>
 * 親子で別の受講生IDを送れてしまう状態が作れないため、食い違いの検査対象が消えました。
 * 他人のコースを書き換えられない保証は、SQLの {@code AND student_id = #{studentId}} が
 * 担っています（そちらは残っています）。
 *
 * <p><b>{@code id} は必須です。</b> どの行を更新するかの指定なので省略できません。
 * 登録時はサーバーが採番するため、登録用のクラス側では逆に持ちません。
 * 1クラスで兼任していたときは、この正反対の要求を両方書けませんでした。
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
   * <p><b>{@code studentId} は設定しません。</b> サービスが親の受講生IDで埋めます。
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
