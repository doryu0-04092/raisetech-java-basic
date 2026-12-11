package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.validation.ValidationPattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生詳細の更新リクエストです。
 * {@code POST /updateStudent} のボディに対応します。
 *
 * <p><b>更新専用のクラスです（ADR-0021）。</b>
 * 以前は {@link StudentDetail} が登録・更新・レスポンスの3役を兼任していました。
 * 同じ項目に正反対の制約が要求されるため、1クラスでは両方書けませんでした。
 *
 * <table border="1">
 *   <caption>兼任していたときに書けなかった制約</caption>
 *   <tr><th>項目</th><th>登録時に正しい状態</th><th>更新時に正しい状態</th></tr>
 *   <tr><td>{@code id}</td><td>無いこと</td><td><b>あること</b></td></tr>
 *   <tr><td>{@code studentCourses[].id}</td><td>無いこと</td><td>あること</td></tr>
 * </table>
 *
 * <p><b>{@code id} の必須化が、このクラスを作った直接の目的です。</b>
 * 必須でなかった間、IDを省略した更新リクエストは以下の経路をたどっていました。
 *
 * <pre>
 * id 省略 → 所有者チェックをスキップ
 *        → メール重複チェックに excludeId=null が渡る
 *        → 自分自身の行がカウントされる
 *        → 409「そのメールアドレスは既に使われています」
 * </pre>
 *
 * <b>IDを書き忘れただけで、メールアドレスを疑わせる文言が返っていました。</b>
 * ADR-0029 の基準（リクエスト単体で判断できる検証を先に行う）では、ID欠落は
 * リクエストだけで分かるため400が正しい応答です。
 *
 * <p><b>検証はこのクラスで完結します。</b>
 * {@link #toStudentDetail()} が作る {@link Student} には {@code @Valid} が
 * 当たらないため、そちらの制約は評価されません。入力検証の責任はここにあります。
 */
@Getter
@Setter
public class StudentUpdateRequest {

  // 更新ではIDが「どの行を更新するか」の指定になるため必須。
  // 登録用のクラスでは逆に持たない（サーバーが採番する）。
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

  // @NotEmpty は null と空配列の両方を弾く（ADR-0020 Q9・Q11）。
  // @Valid が無いと要素の制約が一切実行されない。
  @NotEmpty(message = "コース情報は1件以上必要です")
  @Valid
  private List<StudentCourseUpdateRequest> studentCourses;

  /**
   * 自分の値から {@link StudentDetail} を組み立てて返します。
   *
   * <p><b>変換をこちら側に置いています。</b>
   * {@code StudentDetail} 側に {@code from(StudentUpdateRequest)} を作ると、
   * {@code domain} が {@code controller.request} を参照することになり、
   * ADR-0011 で解消した依存の逆流が復活します。
   *
   * <p><b>項目を足したときはここにも代入を足す必要があります。</b>
   * 書き忘れてもコンパイルエラーにならず、その項目だけが静かに更新されなく
   * なります。型では止められないため、テストで固定しています
   * （{@code StudentUpdateRequestTest}）。
   *
   * @return 受講生詳細
   */
  public StudentDetail toStudentDetail() {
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

    // @NotEmpty があるためAPI経由では null が来ない。
    // サービス層が null を許容する作りになっているので、ここでも潰さない。
    List<StudentCourse> studentCourseList = studentCourses == null ? null
        : studentCourses.stream()
            .map(StudentCourseUpdateRequest::toStudentCourse)
            .toList();

    StudentDetail studentDetail = new StudentDetail();
    studentDetail.setStudent(student);
    studentDetail.setStudentCourses(studentCourseList);

    return studentDetail;
  }
}
