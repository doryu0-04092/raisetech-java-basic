package com.raisetech.studentmanagement.model;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
// 下の「省略しているアノテーション」を有効にする場合は、対応する import も一緒に戻す。
// import lombok.Data;
// import lombok.NoArgsConstructor;

/**
 * 受講生コース情報。students_courses テーブルの1行に対応する。
 * 1人の受講生に対して複数件存在しうる（1:N の N 側）。
 */
// @Data
// ↑ @Getter + @Setter + @ToString + @EqualsAndHashCode + @RequiredArgsConstructor をまとめたもの。
//   理由は Student.java のコメントと同じで、必要な2つだけを個別に指定している。
//
// @NoArgsConstructor
// ↑ 他のコンストラクタを定義していない間はコンパイラが自動で作るため省略している。
//   MyBatis と Jackson がインスタンス生成に使う。
@Getter
@Setter
public class StudentCourse {

  private String id;                // ID（UUID）
  private String studentId;         // 受講生情報のID  ← DBの student_id
  private String courseName;        // コース名         ← DBの course_name

  // 受講開始日と修了予定日は、登録時に Service が自動で埋める（リクエストでは受け取らない）。
  // DBは DATETIME。文字列ではなく日付型で扱うため LocalDateTime にしている。
  private LocalDateTime startDate;  // 受講開始日       ← DBの start_date
  private LocalDateTime endDate;    // 受講修了予定日   ← DBの end_date
}
