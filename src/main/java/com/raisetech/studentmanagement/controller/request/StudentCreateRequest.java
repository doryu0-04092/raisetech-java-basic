package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.model.Student;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生の登録リクエストです。
 * {@code POST /registerStudent} のボディの {@code student} に対応します。
 *
 * <p><b>{@code id} と {@code isDeleted} のフィールドを足してはいけません。</b>
 * どちらもサーバーが決めます。フィールドが無ければ、送られても値の入る場所が
 * ありません（ADR-0021。ADR-0020 Q7）。
 *
 * <p>以前は {@link Student} が入力も兼ねていたため両方のフィールドがあり、
 * サービス層の上書きが値を打ち消していました。<b>上書きを1行書き忘れると
 * クライアントの値が通る状態で、実際に {@code isDeleted} の上書きは
 * 漏れていました</b>（ADR-0023 で検出）。
 */
@Getter
@Setter
public class StudentCreateRequest {

  @NotBlank(message = "名前は必須です")
  @Size(max = 100, message = "名前は100文字以内で指定してください")
  private String name;

  // 形（カタカナのみ等）は検査しない。外国人の氏名や中黒を弾いてしまうため。
  @NotBlank(message = "フリガナは必須です")
  @Size(max = 100, message = "フリガナは100文字以内で指定してください")
  private String kanaName;

  // @NotBlank が必要な理由は ADR-0020 Q13。@Email は空文字を正常と判定する。
  @NotBlank(message = "メールアドレスは必須です")
  @Email(message = "メールアドレスの形式が正しくありません")
  @Size(max = 255, message = "メールアドレスは255文字以内で指定してください")
  private String email;

  @Size(max = 50, message = "ニックネームは50文字以内で指定してください")
  private String nickname;

  @Size(max = 100, message = "地域は100文字以内で指定してください")
  private String area;

  // Integer なので @Size は使えない。数値の範囲は @Min / @Max で指定する。
  @Min(value = 0, message = "年齢は0以上で指定してください")
  @Max(value = 150, message = "年齢は150以下で指定してください")
  private Integer age;

  @Size(max = 10, message = "性別は10文字以内で指定してください")
  private String gender;

  @Size(max = 255, message = "備考は255文字以内で指定してください")
  private String remark;

  /**
   * 自分の値から {@link Student} を組み立てて返します。
   *
   * <p>{@code id} と {@code isDeleted} は設定しません。サービス層が設定します。
   *
   * <p><b>項目を足したらここにも代入を足してください。</b>
   * 書き忘れてもコンパイルエラーにならず、その項目だけが静かに登録されなく
   * なります。{@code StudentDetailCreateRequestTest} で固定しています。
   *
   * @return 受講生（{@code id} と {@code isDeleted} は null）
   */
  Student toStudent() {
    Student student = new Student();
    student.setName(name);
    student.setKanaName(kanaName);
    student.setEmail(email);
    student.setNickname(nickname);
    student.setArea(area);
    student.setAge(age);
    student.setGender(gender);
    student.setRemark(remark);

    return student;
  }
}
