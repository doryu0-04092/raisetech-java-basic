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
 * {@code POST /registerStudent} のボディ全体に対応します。
 *
 * <p><b>JSONの形は従来と同じです。</b> 既存のクライアントとPostmanコレクションを
 * 壊さないため、{@code student} / {@code studentCourses} の入れ子を維持しています。
 *
 * <pre>
 * {
 *   "student":        { "name": "...", "kanaName": "...", "email": "...", ... },
 *   "studentCourses":[ { "courseName": "..." } ]
 * }
 * </pre>
 *
 * <p>既存の3クラスと1対1で対応します。
 *
 * <table border="1">
 *   <caption>対応関係</caption>
 *   <tr><th>リクエスト用</th><th>既存</th></tr>
 *   <tr><td>{@code StudentDetailCreateRequest}</td><td>{@link StudentDetail}</td></tr>
 *   <tr><td>{@link StudentCreateRequest}</td>
 *       <td>{@link com.raisetech.studentmanagement.model.Student}</td></tr>
 *   <tr><td>{@link StudentCourseCreateRequest}</td><td>{@link StudentCourse}</td></tr>
 * </table>
 *
 * <p><b>レスポンスは {@link StudentDetail} のままです。</b>
 * サービス層が採番したIDや受講期間を設定して同じインスタンスを返すため、
 * レスポンスの項目は従来と変わりません。分けたのは入力側だけです（ADR-0021）。
 */
@Getter
@Setter
public class StudentDetailCreateRequest {

  // @Valid を付けないと StudentCreateRequest 側の制約が一切実行されない。
  // コントローラーの @Valid はこのクラスの直下しか見ないため、入れ子は個別に指示する。
  @NotNull(message = "student は必須です")
  @Valid
  private StudentCreateRequest student;

  // リストの場合、@Valid は要素1つずつに適用される。
  // @NotEmpty は null と空配列の両方を弾く（ADR-0020 Q11）。
  @NotEmpty(message = "コース情報は1件以上必要です")
  @Valid
  private List<StudentCourseCreateRequest> studentCourses;

  /**
   * 自分の値から {@link StudentDetail} を組み立てて返します。
   *
   * <p><b>変換をこちら側に置いています。</b>
   * {@code StudentDetail} 側に {@code from(StudentDetailCreateRequest)} を作ると、
   * {@code domain} が {@code controller.request} を参照することになり、
   * ADR-0011 で解消した依存の逆流が復活します。
   *
   * @return 受講生詳細
   */
  public StudentDetail toStudentDetail() {
    // @NotEmpty があるためAPI経由では null が来ない。
    // サービス層が null を許容する作りになっているので、ここでも潰さない。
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
