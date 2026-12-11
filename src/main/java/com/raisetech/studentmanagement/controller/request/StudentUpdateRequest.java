package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.validation.ValidationPattern;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生の更新リクエストです。
 * {@code POST /updateStudent} のボディの {@code student} に対応します。
 *
 * <p><b>入力検証はこのクラスで完結します。</b>
 * {@link #toStudent()} が作る {@link Student} には {@code @Valid} が当たらないため、
 * そちらに制約を書いても評価されません（ADR-0021 段階3 で削除済み）。
 *
 * <p>登録用（{@link StudentCreateRequest}）との違いは {@code id} と
 * {@code isDeleted} の2項目です。1クラスでは {@code id} に「無いこと」と
 * 「あること」を同時に要求できませんでした。
 */
@Getter
@Setter
public class StudentUpdateRequest {

  // 更新ではIDが「どの行を更新するか」の指定になるため必須。
  // 必須でなかった間、ID省略はメール重複チェックで自分の行が数えられ、
  // 409「そのメールアドレスは既に使われています」が返っていた（ADR-0021）。
  @NotBlank(message = "IDは必須です")
  @Pattern(regexp = ValidationPattern.UUID, message = "IDはUUID形式で指定してください")
  private String id;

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

  // 制約なし。省略時はSQLの COALESCE が現在のキャンセル状態を維持する（ADR-0009 案C）。
  private Boolean isDeleted;

  /**
   * 自分の値から {@link Student} を組み立てて返します。
   *
   * <p><b>項目を足したらここにも代入を足してください。</b>
   * 書き忘れてもコンパイルエラーにならず、その項目だけが静かに更新されなく
   * なります。{@code StudentDetailUpdateRequestTest} で固定しています。
   *
   * @return 受講生
   */
  Student toStudent() {
    Student student = new Student();
    student.setId(id);
    student.setName(name);
    student.setKanaName(kanaName);
    student.setEmail(email);
    student.setNickname(nickname);
    student.setArea(area);
    student.setAge(age);
    student.setGender(gender);
    student.setRemark(remark);
    student.setIsDeleted(isDeleted);

    return student;
  }
}
