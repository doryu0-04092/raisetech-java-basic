package com.raisetech.studentmanagement.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 受講生情報です。
 * studentsテーブルの1行に対応します。
 *
 * <p><b>入力検証の制約を付けてはいけません。</b> 役目は2つだけです
 * （ADR-0021 段階3）。
 *
 * <ol>
 *   <li>MyBatis がDBの1行を受け取る器</li>
 *   <li>Jackson がレスポンスに書き出す器</li>
 * </ol>
 *
 * <p>どちらの経路も検証を通りません。検証は {@code StudentCreateRequest} と
 * {@code StudentUpdateRequest} が行います。
 */
@Getter
@Setter
public class Student {

  // 登録時はサービス層がUUIDを採番する。更新時は StudentUpdateRequest が必須にしている。
  private String id;

  private String name;
  private String kanaName;
  private String nickname;

  // 生きている行だけ一意（生成列 email_key。ADR-0020 Q13・Q18）。
  // 一意性はDBの制約が保証する。アプリ側の事前チェックは文言のためだけにある（ADR-0026）。
  private String email;

  private String area;
  private Integer age;
  private String gender;
  private String remark;

  // 更新時に省略されるとSQLの COALESCE が現在値を維持する（ADR-0009 案C）。
  //
  // boolean にするとゲッターが isDeleted() になり、JacksonのJSONキーが deleted に変わる。
  // Boolean なら getIsDeleted() になり、MyBatisともJacksonとも名前が一致する。
  private Boolean isDeleted;
}
