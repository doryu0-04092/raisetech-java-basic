package com.raisetech.studentmanagement.model;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * コースの受講状態です。
 * course_statusesテーブルの1行に対応し、コース1件につき必ず1行存在します。
 *
 * <p>1コース1行であることはDBの一意制約が保証します（ADR-0035）。
 * アプリ側で「現在の状態」を選ぶ処理は要りません。
 *
 * <p><b>入力検証の制約を付けてはいけません。</b> 役目はDBの1行を運ぶことと
 * レスポンスに書き出されることだけです。検証は
 * {@code CourseStatusUpdateRequest} が行います（ADR-0021 段階3）。
 */
@Getter
@Setter
public class CourseStatus {

  private String id;

  /** 対応する {@link StudentCourse} のID。 */
  private String courseId;

  private CourseStatusValue status;

  /** この状態になった日時。サーバーが設定します。 */
  private LocalDateTime updatedAt;
}
