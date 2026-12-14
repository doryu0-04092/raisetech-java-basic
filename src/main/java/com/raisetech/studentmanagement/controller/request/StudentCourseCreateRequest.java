package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.model.StudentCourse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生コース情報の登録リクエストです。
 * {@code POST /students} のボディに含まれる配列の1要素に対応します。
 *
 * <p>単体のボディとしても使います。{@code POST /students/{id}/courses} は
 * このクラスをそのまま受け取ります（Issue #18）。送る項目が同じで、
 * サーバーが決める項目も同じためです。
 *
 * <p><b>{@code courseName} 以外のフィールドを足してはいけません。</b>
 * {@code id} と {@code studentId} はサーバーが採番・設定し、受講期間は
 * サーバーが当日と1年後を入れます（ADR-0020 Q15）。
 * フィールドが無ければ、送られても値の入る場所がありません。
 *
 * <p>以前は {@link StudentCourse} が入力も兼ねていたため、受講期間の
 * フィールドが存在し、サービス層の上書きが値を打ち消していました。
 * <b>その上書きが消えれば、クライアントが受講期間を自由に決められました。</b>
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
   * <p>設定するのは {@code courseName} だけです。残り4項目はサービス層の
   * {@code initStudentCourse} が設定します。
   *
   * <p>{@code POST /students} と {@code POST /students/{id}/courses} の
   * 両方から呼ぶため public です。
   *
   * @return 受講生コース情報（{@code courseName} 以外は null）
   */
  public StudentCourse toStudentCourse() {
    StudentCourse studentCourse = new StudentCourse();
    studentCourse.setCourseName(courseName);

    return studentCourse;
  }
}
