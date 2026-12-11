package com.raisetech.studentmanagement.model;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生のコース情報です。
 * students_coursesテーブルの1行に対応し、受講生1人に対して複数存在します。
 *
 * <p><b>入力検証の制約は持ちません（ADR-0021 段階3）。</b>
 * 役目はDBの1行を運ぶことと、レスポンスに書き出されることだけです。
 * 検証は {@code StudentCourseCreateRequest} と
 * {@code StudentCourseUpdateRequest} が行います。
 *
 * <p><b>5項目のうち、クライアントが決めるのは {@code courseName} だけです。</b>
 *
 * <table border="1">
 *   <caption>誰が値を決めるか</caption>
 *   <tr><th>項目</th><th>登録時</th><th>更新時</th></tr>
 *   <tr><td>{@code id}</td><td>サーバーが採番</td><td>クライアント（必須）</td></tr>
 *   <tr><td>{@code studentId}</td><td>サーバーが親のID</td><td>サーバーが親のID</td></tr>
 *   <tr><td>{@code courseName}</td><td>クライアント</td><td>クライアント</td></tr>
 *   <tr><td>{@code startDate}</td><td>サーバーが当日</td><td>更新しない</td></tr>
 *   <tr><td>{@code endDate}</td><td>サーバーが+1年</td><td>更新しない</td></tr>
 * </table>
 *
 * <p>受講期間をクライアントから受けないという決定は ADR-0020 Q15 です。
 */
// @NoArgsConstructor ← 他にコンストラクタが無い間は自動生成されるので省略可
@Getter
@Setter
public class StudentCourse {

  private String id;                // ID（UUID）

  // 更新SQLの WHERE に入り、他人のコースを更新できないようにしている（ADR-0020 Q8）。
  // サービス層が常に親のIDで上書きするため、クライアントの値は使われない。
  private String studentId;         // 受講生ID

  private String courseName;        // コース名

  private LocalDate startDate;      // 受講開始日（日付のみ。時刻は持たない）
  private LocalDate endDate;        // 受講修了予定日（日付のみ。時刻は持たない）
}
