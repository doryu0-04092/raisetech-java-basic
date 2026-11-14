package com.raisetech.studentmanagement.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 受講生情報です。
 * studentsテーブルの1行に対応します。
 */
// @NoArgsConstructor ← 他にコンストラクタが無い間は自動生成されるので省略可
@Getter
@Setter
public class Student {

  private String id;         // ID（UUID）
  private String name;       // 名前（フルネーム）
  private String kanaName;   // フリガナ
  private String nickname;   // ニックネーム
  private String email;      // メールアドレス
  private String area;       // 住んでる地域（市区町村）
  private Integer age;       // 年齢
  private String gender;     // 性別
  private String remark;     // 備考
  // boolean にするとゲッターが isDeleted() になり、JacksonのJSONキーが deleted に変わる。
  // Boolean なら getIsDeleted() になり、MyBatisともJacksonとも名前が一致する。
  private Boolean isDeleted; // キャンセルフラグ（論理削除）
}
