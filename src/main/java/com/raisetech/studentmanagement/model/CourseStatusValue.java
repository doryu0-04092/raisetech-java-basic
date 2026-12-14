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
   * <p><b>これは二重の防御で、現時点では無くてもレスポンスに値は出ません。</b>
   * {@code handleHttpMessageNotReadable} が固定の文言を返すため、
   * この注釈を外してもテストは1件も落ちません（2026-12-15 実測）。
   *
   * <p>それでも置いているのは、生の値を例外そのものに入れないためです。
   * Jackson の既定の例外メッセージには、クライアントが送った値と
   * 取りうる値の一覧が入ります。ハンドラ側の文言を「原因を添える」形に
   * 変えた瞬間に、それがレスポンスへ出ます。
   * 値が例外に入らなければ、その変更をしても漏れません（ADR-0020 Q1）。
   *
   * <p>代償として、<b>ログからも拒否された値が消えます。</b>
   * 生の値は {@code forLog} を通せばログに出してよいため、調査のしやすさは
   * 一段落ちます。この取り引きは承知のうえで受け入れています。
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
    // メッセージに value を含めない。そのぶんログにも値は残らない（上の説明を参照）。
    throw new IllegalArgumentException("受講状態の値が正しくありません");
  }
}
