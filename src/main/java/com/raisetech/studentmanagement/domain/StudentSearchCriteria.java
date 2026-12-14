package com.raisetech.studentmanagement.domain;

import com.raisetech.studentmanagement.model.CourseStatusValue;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生の検索条件です。SQLの {@code WHERE} 句を組み立てるために
 * リポジトリへ渡します（ADR-0033）。
 *
 * <p>HTTPの形（クエリパラメータ・検証・空文字の扱い）は
 * {@code controller.request.StudentSearchCondition} が持ちます。
 * こちらは層をまたぐための器で、検証は持ちません。
 * 分けているのは、リポジトリが {@code controller} を参照しないようにするためです
 * （ADR-0011 で解消した依存の逆流を復活させない）。
 *
 * <p><b>null は「その条件で絞らない」という意味です。</b>
 * 空文字は呼び出し側が null に直してから渡します。
 * 空文字のまま渡ると {@code LIKE '%%'} が条件に並びます。
 */
@Getter
@Setter
public class StudentSearchCriteria {

  /** 完全一致。 */
  private String id;

  /** 部分一致。 */
  private String name;

  /** 部分一致。 */
  private String kanaName;

  /** 部分一致。 */
  private String nickname;

  /** 部分一致。 */
  private String email;

  /** 部分一致。 */
  private String area;

  /** 下限。両端を含む。 */
  private Integer ageFrom;

  /** 上限。両端を含む。 */
  private Integer ageTo;

  /** 完全一致。 */
  private String gender;

  /** 部分一致。 */
  private String remark;

  /** 完全一致。null なら生きている受講生だけを返す。 */
  private Boolean isDeleted;

  /** 部分一致。{@code students_courses} 側の条件。 */
  private String courseName;

  /** 完全一致。{@code students_courses} 側の条件。 */
  private String studentId;

  /** 完全一致。{@code course_statuses} 側の条件（ADR-0033 の積み残し）。 */
  private CourseStatusValue status;

  /**
   * コース側の条件が指定されているかを返します。
   *
   * <p>SQLが {@code students_courses} と {@code JOIN} する必要があるかの判定に使います。
   * {@code status} もここに含めます。{@code course_statuses} は受講生IDを持たず、
   * {@code students_courses} を経由しないと受講生に辿り着けないためです。
   * 不要な {@code JOIN} を避けるためで、付けたままでも結果は同じです
   * （{@code DISTINCT} があるため）。
   *
   * <p><b>メソッド名の {@code is} を外してはいけません。</b> MyBatis の {@code <if test="...">} は
   * JavaBeans のプロパティとして参照するため、{@code hasCourseCondition()} では
   * 「getter が無い」という例外で落ちます（実測）。
   *
   * @return コース名・受講生ID・受講状態のいずれかが指定されていれば true
   */
  public boolean isCourseConditionPresent() {
    return courseName != null || studentId != null || status != null;
  }
}
