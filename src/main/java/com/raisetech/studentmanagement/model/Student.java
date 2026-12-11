package com.raisetech.studentmanagement.model;

import lombok.Getter;
import lombok.Setter;

/**
 * 受講生情報です。
 * studentsテーブルの1行に対応します。
 *
 * <p><b>入力検証の制約は持ちません（ADR-0021 段階3）。</b>
 * このクラスの役目は2つに絞られました。
 *
 * <ol>
 *   <li>MyBatis がDBの1行を受け取る器</li>
 *   <li>Jackson がレスポンスに書き出す器</li>
 * </ol>
 *
 * <p>どちらの経路も検証を通りません。レスポンスに出す値はDBから読んだ値か、
 * 入り口で検証済みの値だけです。
 *
 * <p><b>検証の責任はリクエスト用のクラスにあります。</b>
 *
 * <table border="1">
 *   <caption>検証の置き場所</caption>
 *   <tr><th>経路</th><th>検証するクラス</th></tr>
 *   <tr><td>{@code POST /registerStudent}</td>
 *       <td>{@code StudentCreateRequest}</td></tr>
 *   <tr><td>{@code POST /updateStudent}</td>
 *       <td>{@code StudentUpdateRequest}</td></tr>
 * </table>
 *
 * <p><b>以前はこのクラスに約15個の制約が付いていました。</b>
 * 1クラスが「DBの1行」「レスポンス」「登録の入力」「更新の入力」を兼任していたためです。
 * 同じ項目に正反対の制約が必要になり（{@code id} は登録時に無いこと・更新時にあること）、
 * どちらも書けない状態でした。制約を外した時点で、兼任は解消されています。
 *
 * <p><b>更新時に省略された項目は、SQLの {@code COALESCE} が現在値を維持します</b>
 * （ADR-0009 案C）。対象は {@code nickname} / {@code area} / {@code age} /
 * {@code gender} / {@code remark} / {@code isDeleted} の6つです。
 * この動きは制約ではなくSQL側にあるため、段階3の変更では影響を受けません。
 */
// @NoArgsConstructor ← 他にコンストラクタが無い間は自動生成されるので省略可
@Getter
@Setter
public class Student {

  // 登録時はサービス層がUUIDを採番する。更新時は StudentUpdateRequest が必須にしている。
  private String id;         // ID（UUID）

  private String name;       // 名前（フルネーム）
  private String kanaName;   // フリガナ
  private String nickname;   // ニックネーム

  // 生きている行だけ一意（V3 の email_key。ADR-0020 Q13・Q18）。
  // 一意性はDBの制約が保証する。アプリ側の事前チェックは文言のためだけにある（ADR-0026）。
  private String email;      // メールアドレス

  private String area;       // 住んでる地域（市区町村）
  private Integer age;       // 年齢
  private String gender;     // 性別
  private String remark;     // 備考

  // 登録時はサービス層が false を入れる。更新時に省略されると
  // SQLの COALESCE が現在のキャンセル状態を維持する（ADR-0009 案C）。
  // boolean にするとゲッターが isDeleted() になり、JacksonのJSONキーが deleted に変わる。
  // Boolean なら getIsDeleted() になり、MyBatisともJacksonとも名前が一致する。
  private Boolean isDeleted; // キャンセルフラグ（論理削除）
}
