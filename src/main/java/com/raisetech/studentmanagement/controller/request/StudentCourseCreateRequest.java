package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.model.StudentCourse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生コース情報の登録リクエストです。
 * {@code POST /registerStudent} のボディの {@code studentCourses} の1要素に対応します。
 *
 * <p><b>コース名だけを受け取ります（ADR-0021）。</b>
 * 他の4項目はすべてサーバーが決めるため、フィールドを持ちません。
 *
 * <table border="1">
 *   <caption>持たない項目とその理由</caption>
 *   <tr><th>項目</th><th>誰が決めるか</th><th>根拠</th></tr>
 *   <tr><td>{@code id}</td><td>サーバーがUUIDを採番</td><td>-</td></tr>
 *   <tr><td>{@code studentId}</td><td>サーバーが親のIDで埋める</td><td>-</td></tr>
 *   <tr><td>{@code startDate}</td><td>サーバーが当日</td><td>ADR-0020 Q15</td></tr>
 *   <tr><td>{@code endDate}</td><td>サーバーが開始日の1年後</td><td>ADR-0020 Q15</td></tr>
 * </table>
 *
 * <p><b>受講期間をクライアントから受けないという決定（ADR-0020 Q15）が、
 * ここで初めて構造になります。</b>
 * {@link StudentCourse} が入力を兼任していた間、{@code startDate} と
 * {@code endDate} はフィールドとして存在していました。値は入るので、
 * サービス層の上書きが打ち消していました。
 *
 * <pre>
 * studentCourse.setStartDate(startDate);          ← 上書きで打ち消す
 * studentCourse.setEndDate(startDate.plusYears(1));
 * </pre>
 *
 * <b>この上書きが消えれば、クライアントが受講期間を自由に決められました。</b>
 * フィールドを持たない作りでは、その状態を作れません。
 *
 * <p>更新用（{@link StudentCourseUpdateRequest}）との違いは {@code id} です。
 * 更新では「どの行を更新するか」の指定になるため必須ですが、
 * 登録では採番するため持ちません。
 */
@Getter
@Setter
public class StudentCourseCreateRequest {

  @NotBlank(message = "コース名は必須です")
  @Size(max = 100, message = "コース名は100文字以内で指定してください")
  private String courseName;

  /**
   * 自分の値から {@link StudentCourse} を組み立てて返します。
   *
   * <p><b>設定するのは {@code courseName} の1項目だけです。</b>
   * 残りの4項目はサービス層の {@code initStudentCourse} が設定します。
   *
   * @return 受講生コース情報（{@code courseName} 以外は null）
   */
  StudentCourse toStudentCourse() {
    StudentCourse studentCourse = new StudentCourse();
    studentCourse.setCourseName(courseName);

    return studentCourse;
  }
}
