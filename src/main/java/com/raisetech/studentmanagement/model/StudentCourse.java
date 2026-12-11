package com.raisetech.studentmanagement.model;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生のコース情報です。
 * students_coursesテーブルの1行に対応し、受講生1人に対して複数存在します。
 *
 * <p><b>入力検証の制約を付けてはいけません。</b> 役目はDBの1行を運ぶことと
 * レスポンスに書き出されることだけです。検証は
 * {@code StudentCourseCreateRequest} と {@code StudentCourseUpdateRequest} が
 * 行います（ADR-0021 段階3）。
 *
 * <p>5項目のうち、クライアントが決めるのは {@code courseName} だけです。
 * 受講期間をクライアントから受けない決定は ADR-0020 Q15 です。
 */
@Getter
@Setter
public class StudentCourse {

  private String id;

  // 更新SQLの WHERE に入り、他人のコースを更新できないようにしている（ADR-0020 Q8）。
  // サービス層が常に親のIDで上書きするため、クライアントの値は使われない。
  private String studentId;

  private String courseName;

  private LocalDate startDate;      // 日付のみ。時刻は持たない
  private LocalDate endDate;        // 日付のみ。時刻は持たない
}
