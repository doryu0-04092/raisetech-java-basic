package com.raisetech.studentmanagement.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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

  // id・studentId・開始日・修了日は登録時にサーバーが設定するため必須にできない。
  @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
      message = "コースIDはUUID形式で指定してください")
  private String id;                // ID（UUID）

  @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
      message = "受講生IDはUUID形式で指定してください")
  private String studentId;         // 受講生ID

  @NotBlank(message = "コース名は必須です")
  @Size(max = 100, message = "コース名は100文字以内で指定してください")
  private String courseName;        // コース名

  private LocalDateTime startDate;  // 受講開始日
  private LocalDateTime endDate;    // 受講修了予定日
}
