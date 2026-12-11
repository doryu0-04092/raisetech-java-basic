package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.StudentCourse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生詳細の更新リクエストです。
 * {@code POST /updateStudent} のボディ全体に対応します。
 *
 * <p><b>JSONの入れ子に合わせた階層にしてください。</b>
 * {@code student} に対応するフィールドが無いと、Jackson は中身を読まずに
 * 黙って捨てます。平坦な構造で実装した際、単体テスト15件が通る一方で
 * 実際のリクエストは400になりました（ADR-0021）。
 *
 * <pre>
 * {
 *   "student":        { "id": "...", "name": "...", ... },
 *   "studentCourses":[ { "id": "...", "courseName": "..." } ]
 * }
 * </pre>
 */
@Getter
@Setter
public class StudentDetailUpdateRequest {

  // @Valid が無いと StudentUpdateRequest 側の制約が一切実行されない。
  // コントローラーの @Valid はこのクラスの直下しか見ない。
  @NotNull(message = "student は必須です")
  @Valid
  private StudentUpdateRequest student;

  // @NotEmpty は null と空配列の両方を弾く（ADR-0020 Q9・Q11）。
  @NotEmpty(message = "コース情報は1件以上必要です")
  @Valid
  private List<StudentCourseUpdateRequest> studentCourses;

  /**
   * 自分の値から {@link StudentDetail} を組み立てて返します。
   *
   * <p>変換をこちら側に置いています。{@code StudentDetail} 側に
   * {@code from(...)} を作ると、{@code domain} が {@code controller.request} を
   * 参照し、ADR-0011 で解消した依存の逆流が復活します。
   *
   * @return 受講生詳細
   */
  public StudentDetail toStudentDetail() {
    // サービス層が null を許容する作りなので、ここでも潰さない。
    List<StudentCourse> studentCourseList = studentCourses == null ? null
        : studentCourses.stream()
            .map(StudentCourseUpdateRequest::toStudentCourse)
            .toList();

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student == null ? null : student.toStudent());
    studentDetail.setStudentCourses(studentCourseList);

    return studentDetail;
  }
}
