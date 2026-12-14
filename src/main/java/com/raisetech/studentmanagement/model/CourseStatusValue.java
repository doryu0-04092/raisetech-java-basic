package com.raisetech.studentmanagement.model;

// Jackson 3 でも注釈だけは com.fasterxml.jackson.annotation のまま（databind は tools.jackson）。
import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * 受講状態の取りうる値です。
 *
 * <p><b>状態の遷移は制限しません。</b> どの状態からどの状態へも移れます
 * （「仮登録」から「受講終了」への直行も許します）。
 * 現実の運用では飛び級も差し戻しも起きるため、順序を縛ると
 * 正しい操作が通らなくなります（ADR-0035）。
 *
 * <p>DBの列は {@code VARCHAR(20)} です。{@code ENUM} にすると値を足すたびに
 * {@code ALTER TABLE} が要り、この列挙との二重管理になります。
 * 値の正しさはこちらで担保します。
 */
public enum CourseStatusValue {

  /** 申し込みを受けた段階。コースを作ったときは必ずこれになります。 */
  仮登録,

  /** 受講が確定した段階。 */
  本登録,

  /** 実際に受講している段階。 */
  受講中,

  /** 受講を終えた段階。 */
  受講終了;

  /**
   * JSONの文字列から値を解決します。
   *
   * <p><b>Jackson の既定の変換に任せてはいけません。</b> 既定の例外メッセージには
   * クライアントが送った値と、取りうる値の一覧がそのまま入ります。
   * 検証を通った値だけをレスポンスに入れる方針（ADR-0020 Q1）に反するため、
   * 値を含まない例外に差し替えます。
   *
   * @param value JSONで送られた文字列
   * @return 対応する値
   * @throws IllegalArgumentException 4つのいずれでもない場合
   */
  @JsonCreator
  public static CourseStatusValue from(String value) {
    for (CourseStatusValue candidate : values()) {
      if (candidate.name().equals(value)) {
        return candidate;
      }
    }
    // メッセージに value を含めない。ログには呼び出し側が forLog を通して出す。
    throw new IllegalArgumentException("受講状態の値が正しくありません");
  }
}
