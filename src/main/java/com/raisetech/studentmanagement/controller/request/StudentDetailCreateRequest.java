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
 * 受講生詳細の登録リクエストです。
 * {@code POST /students} のボディ全体に対応します。
 *
 * <p><b>JSONの入れ子に合わせた階層にしてください。</b>
 * {@code student} に対応するフィールドが無いと、Jackson は中身を読まずに
 * 黙って捨てます（ADR-0021）。
 *
 * <pre>
 * {
 *   "student":        { "name": "...", "kanaName": "...", "email": "...", ... },
 *   "studentCourses":[ { "courseName": "..." } ]
 * }
 * </pre>
 *
 * <p>レスポンスは {@link StudentDetail} です。サービス層が採番したIDや
 * 受講期間を設定して同じインスタンスを返します。
 */
@Getter
@Setter
public class StudentDetailCreateRequest {

  // @Valid が無いと StudentCreateRequest 側の制約が一切実行されない。
  // コントローラーの @Valid はこのクラスの直下しか見ない。
  @NotNull(message = "student は必須です")
  @Valid
  private StudentCreateRequest student;

  // @NotEmpty は null と空配列の両方を弾く（ADR-0020 Q11）。
  //
  // 【要素側の @NotNull が要る理由】
  //   studentCourses: [null] は「要素が1つある」ため @NotEmpty を通る。
  //   @Valid は要素へ降りるが、null の要素には検査する制約が無いので素通りする。
  //   結果、違反0件のまま toStudentDetail に届き、
  //   StudentCourseCreateRequest::toStudentCourse が NullPointerException で落ちて500になる。
  //   型引数に付ける @NotNull（コンテナ要素制約）が、これを400に変える。
  @NotEmpty(message = "コース情報は1件以上必要です")
  @Valid
  private List<@NotNull(message = "コース情報に空の要素は指定できません")
      StudentCourseCreateRequest> studentCourses;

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
            .map(StudentCourseCreateRequest::toStudentCourse)
            .toList();

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student == null ? null : student.toStudent());
    studentDetail.setStudentCourses(studentCourseList);

    return studentDetail;
  }
}
