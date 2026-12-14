package com.raisetech.studentmanagement.controller.request;

import com.raisetech.studentmanagement.model.CourseStatusValue;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講状態の更新リクエストです。
 * {@code PATCH /students/{id}/courses/{courseId}/status} のボディ全体に対応します。
 *
 * <p><b>{@code status} 以外のフィールドを足してはいけません。</b>
 * 2つのIDはURLのパスで受け取り（ADR-0022）、{@code updated_at} はサーバーが
 * 現在時刻を入れます。フィールドが無ければ、送られても値の入る場所がありません。
 *
 * <p>どの状態からどの状態へも移れます。同じ状態への変更も通ります（ADR-0035）。
 *
 * <p>4つの状態以外の値は {@link CourseStatusValue#from} が弾き、400になります。
 * <b>文言に送られた値は入りません。</b> 例外のメッセージに値を含めていないためです
 * （ADR-0020 Q1・ADR-0033）。
 */
@Getter
@Setter
public class CourseStatusUpdateRequest {

  // 省略を許さない。COALESCE で現在値を維持する項目ではなく、
  // 「状態を変える」ことだけが目的のリクエストのため、省略に意味が無い。
  @NotNull(message = "受講状態は必須です")
  private CourseStatusValue status;
}
