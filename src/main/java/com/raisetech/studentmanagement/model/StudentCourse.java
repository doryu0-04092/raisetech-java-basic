package com.raisetech.studentmanagement.model;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生のコース情報です。
 * students_coursesテーブルの1行に対応し、受講生1人に対して複数存在します。
 */
// @NoArgsConstructor ← 他にコンストラクタが無い間は自動生成されるので省略可
@Getter
@Setter
public class StudentCourse {

  private String id;                // ID（UUID）
  private String studentId;         // 受講生ID
  private String courseName;        // コース名
  private LocalDateTime startDate;  // 受講開始日
  private LocalDateTime endDate;    // 受講修了予定日
}
