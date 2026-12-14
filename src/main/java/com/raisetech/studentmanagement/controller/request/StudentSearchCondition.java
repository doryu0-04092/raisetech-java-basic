package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.domain.StudentSearchCriteria;
import com.raisetech.studentmanagement.model.CourseStatusValue;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生の検索条件です。{@code GET /students} のクエリパラメータに対応します（ADR-0033）。
 *
 * <p>全項目が任意です。一つも指定しなければ、生きている受講生を全件返します。
 * 複数指定した場合は AND で結合します。
 *
 * <p><b>空文字は「指定無し」として扱います。</b>
 * 画面の検索フォームは入力しなかった欄も空文字で送るため、
 * 値として扱うと {@code LIKE '%%'} が条件に並びます。
 * 正規化は {@link #toCriteria()} が行い、SQLには null として渡ります。
 *
 * <p>一致方法は項目によって違います。
 * <ul>
 *   <li>部分一致 — {@code name} / {@code kanaName} / {@code nickname} /
 *       {@code email} / {@code area} / {@code remark} / {@code courseName}</li>
 *   <li>範囲（両端を含む） — {@code ageFrom} / {@code ageTo}</li>
 *   <li>完全一致 — {@code id} / {@code gender} / {@code isDeleted} /
 *       {@code studentId} / {@code status}</li>
 * </ul>
 *
 * <p>文字数の上限は登録・更新と揃えています。上限を超えた値はどの行にも一致しないため
 * 結果は変わりませんが、意図しない長さの値が送られたことを400で知らせます。
 *
 * <p><b>{@code id} と {@code studentId} に UUID形式の検証は付けていません。</b>
 * 1件取得（{@code GET /students/{id}}）と違い、形式が違っても0件になるだけで
 * 「データが無い」と誤解させる余地がないためです（ADR-0020 Q1 の理由が当たらない）。
 */
@Getter
@Setter
public class StudentSearchCondition {

  @Size(max = 36, message = "IDは36文字以内で指定してください")
  private String id;

  @Size(max = 100, message = "名前は100文字以内で指定してください")
  private String name;

  @Size(max = 100, message = "フリガナは100文字以内で指定してください")
  private String kanaName;

  @Size(max = 50, message = "ニックネームは50文字以内で指定してください")
  private String nickname;

  @Size(max = 255, message = "メールアドレスは255文字以内で指定してください")
  private String email;

  @Size(max = 100, message = "地域は100文字以内で指定してください")
  private String area;

  @Min(value = 0, message = "年齢の下限は0以上で指定してください")
  @Max(value = 150, message = "年齢の下限は150以下で指定してください")
  private Integer ageFrom;

  @Min(value = 0, message = "年齢の上限は0以上で指定してください")
  @Max(value = 150, message = "年齢の上限は150以下で指定してください")
  private Integer ageTo;

  @Size(max = 10, message = "性別は10文字以内で指定してください")
  private String gender;

  @Size(max = 255, message = "備考は255文字以内で指定してください")
  private String remark;

  /** 省略時は生きている受講生だけを返します。{@code true} を指定すると削除済みだけを返します。 */
  private Boolean isDeleted;

  @Size(max = 100, message = "コース名は100文字以内で指定してください")
  private String courseName;

  @Size(max = 36, message = "受講生IDは36文字以内で指定してください")
  private String studentId;

  /**
   * 受講状態。完全一致で絞ります（ADR-0033 の積み残し）。
   *
   * <p><b>4つの状態以外を送ると400になります。</b> 変換は Spring が行い、
   * 失敗は項目エラーとして {@code MethodArgumentNotValidException} に入ります。
   * 文言は固定で、送られた値は入りません（ADR-0033）。
   *
   * <p>空文字は Spring が null に直すため、{@code ?status=} は「指定無し」です。
   */
  private CourseStatusValue status;

  /**
   * 年齢の範囲が逆でないことを検査します。
   *
   * <p>0件を返すと「該当者がいない」のか「条件が逆」なのか区別がつかないため、
   * 400で返します（ADR-0033）。
   *
   * <p>Bean Validation のクラスレベル制約（{@code @AssertTrue}）として評価されます。
   * メソッド名の {@code is} を外すと検証が走りません。
   *
   * @return 範囲が正しければ true。どちらかが未指定の場合も true
   */
  @AssertTrue(message = "年齢の下限が上限を超えています")
  public boolean isAgeRangeValid() {
    if (ageFrom == null || ageTo == null) {
      return true;
    }
    return ageFrom <= ageTo;
  }

  /**
   * 自分の値から {@link StudentSearchCriteria} を組み立てて返します。
   *
   * <p>空文字は null に直します。画面の検索フォームは入力しなかった欄も
   * 空文字で送るため、値として扱うと {@code LIKE '%%'} が条件に並びます。
   *
   * <p>変換をこちら側に置いています。{@code StudentSearchCriteria} 側に
   * {@code from(...)} を作ると、{@code domain} が {@code controller.request} を
   * 参照し、ADR-0011 で解消した依存の逆流が復活します。
   *
   * @return 検索条件
   */
  public StudentSearchCriteria toCriteria() {
    StudentSearchCriteria normalized = new StudentSearchCriteria();
    normalized.setId(blankToNull(id));
    normalized.setName(blankToNull(name));
    normalized.setKanaName(blankToNull(kanaName));
    normalized.setNickname(blankToNull(nickname));
    normalized.setEmail(blankToNull(email));
    normalized.setArea(blankToNull(area));
    normalized.setAgeFrom(ageFrom);
    normalized.setAgeTo(ageTo);
    normalized.setGender(blankToNull(gender));
    normalized.setRemark(blankToNull(remark));
    normalized.setIsDeleted(isDeleted);
    normalized.setCourseName(blankToNull(courseName));
    normalized.setStudentId(blankToNull(studentId));
    // enum なので空文字は届かない。Spring が変換の時点で null にしている。
    normalized.setStatus(status);

    return normalized;
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }
}
