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
 * <p><b>サーバーが決める項目はフィールドごと存在しません（ADR-0021）。</b>
 * {@link StudentUpdateRequest} との違いはそこだけです。
 *
 * <table border="1">
 *   <caption>更新用との差</caption>
 *   <tr><th>項目</th><th>更新用</th><th>登録用（このクラス）</th><th>理由</th></tr>
 *   <tr><td>{@code id}</td><td>必須</td><td><b>無い</b></td>
 *       <td>サーバーがUUIDを採番する</td></tr>
 *   <tr><td>{@code isDeleted}</td><td>任意</td><td><b>無い</b></td>
 *       <td>登録SQLが false を直書きしている</td></tr>
 * </table>
 *
 * <p><b>フィールドが無いので、送られても値の入る場所がありません。</b>
 * 以前は {@link Student} が登録の入力も兼ねていたため、両方のフィールドが
 * 存在しました。値が入ってしまうので、サービス層で上書きして打ち消していました。
 *
 * <pre>
 * student.setId(UUID.randomUUID().toString());
 * student.setIsDeleted(false);                  ← 上書きで打ち消す
 * </pre>
 *
 * <b>上書きを1行書き忘れると、クライアントの値がそのまま通る状態でした。</b>
 * 実際に {@code isDeleted} の上書きは漏れており、DBは false なのにレスポンスだけが
 * 送られた値を返していました（ADR-0020 Q7。ADR-0023 で検出）。
 * フィールドを持たない作りにすると、書き忘れが脆弱性になりません。
 *
 * <p><b>送られた場合は400ではなく200で無視されます。</b>
 * Jackson から見れば未知の項目で、ADR-0020 Q22 の「未知の項目は無視する」が
 * 適用されます。ADR-0021 の上書き表は Q7 を400と書いていますが、
 * 分割だけでは400になりません。マスアサインメントの防止は200のままでも
 * 達成されます（値の入る場所が無いため）。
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
   * <p><b>{@code id} と {@code isDeleted} は設定しません。</b>
   * どちらもサービス層が設定します。ここで触らないことがこのクラスの目的です。
   *
   * <p><b>項目を足したときはここにも代入を足す必要があります。</b>
   * 書き忘れてもコンパイルエラーにならず、その項目だけが静かに登録されなく
   * なります。型では止められないため、テストで固定しています
   * （{@code StudentDetailCreateRequestTest}）。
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
