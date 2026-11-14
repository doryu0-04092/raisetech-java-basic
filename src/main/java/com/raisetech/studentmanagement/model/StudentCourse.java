package com.raisetech.studentmanagement.model;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生コース情報。students_courses テーブルの1行に対応する。
 * 1人の受講生に対して複数件存在しうる（1:N の N 側）。
 */
@Getter
@Setter
public class StudentCourse {

  private String id;                // ID（UUID）
  private String studentId;         // 受講生情報のID  ← DBの student_id
  private String courseName;        // コース名         ← DBの course_name
  private LocalDateTime startDate;  // 受講開始日       ← DBの start_date
  private LocalDateTime endDate;    // 受講修了予定日   ← DBの end_date
}
