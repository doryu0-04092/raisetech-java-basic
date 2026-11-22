package com.raisetech.studentmanagement.model;

import com.raisetech.studentmanagement.validation.ValidationPattern;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生情報です。
 * studentsテーブルの1行に対応します。
 *
 * <p>制約は値の「形」だけを見ています。省略されたかどうかは @NotBlank が付いた項目のみ検査します。
 * null を渡した場合、@Size や @Pattern は何も言わずに通すためです。
 */
// @NoArgsConstructor ← 他にコンストラクタが無い間は自動生成されるので省略可
@Getter
@Setter
public class Student {

  // 登録時はサーバーがUUIDを採番するため、@NotNull は付けられない。
  // 付けると登録リクエストが全部400になる。更新時のID必須化は別途対応（ADR-0009）。
  @Pattern(regexp = ValidationPattern.UUID, message = "IDはUUID形式で指定してください")
  private String id;         // ID（UUID）

  @NotBlank(message = "名前は必須です")
  @Size(max = 100, message = "名前は100文字以内で指定してください")
  private String name;       // 名前（フルネーム）

  // 形（カタカナのみ等）は検査しない。外国人の氏名や中黒を弾いてしまうため。
  @NotBlank(message = "フリガナは必須です")
  @Size(max = 100, message = "フリガナは100文字以内で指定してください")
  private String kanaName;   // フリガナ

  @Size(max = 50, message = "ニックネームは50文字以内で指定してください")
  private String nickname;   // ニックネーム

  // @NotBlank が必要な理由が2つある（ADR-0020 Q13）。
  //   1. @Email は空文字を正常と判定する（仕様。null と空文字は検証対象外）
  //   2. DBが NOT NULL なので、省略すると500になっていた。これが400に変わる
  //
  // 他の項目と違い、省略を許さない。ADR-0009 の案C（COALESCE）の対象外になる。
  @NotBlank(message = "メールアドレスは必須です")
  @Email(message = "メールアドレスの形式が正しくありません")
  @Size(max = 255, message = "メールアドレスは255文字以内で指定してください")
  private String email;      // メールアドレス

  @Size(max = 100, message = "地域は100文字以内で指定してください")
  private String area;       // 住んでる地域（市区町村）

  // Integer なので @Size は使えない。数値の範囲は @Min / @Max で指定する。
  @Min(value = 0, message = "年齢は0以上で指定してください")
  @Max(value = 150, message = "年齢は150以下で指定してください")
  private Integer age;       // 年齢

  // 3択に絞る @Pattern は入れていない。既存データの値を確認してから決める。
  @Size(max = 10, message = "性別は10文字以内で指定してください")
  private String gender;     // 性別

  @Size(max = 255, message = "備考は255文字以内で指定してください")
  private String remark;     // 備考

  // 制約なし。省略時の扱いは ADR-0009 の案C（COALESCE）で決める。
  // boolean にするとゲッターが isDeleted() になり、JacksonのJSONキーが deleted に変わる。
  // Boolean なら getIsDeleted() になり、MyBatisともJacksonとも名前が一致する。
  private Boolean isDeleted; // キャンセルフラグ（論理削除）
}
