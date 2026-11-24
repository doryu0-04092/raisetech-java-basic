package com.raisetech.studentmanagement.exception;

/**
 * 指定されたIDの受講生が存在しないことを表します。
 *
 * <p>3つの状況を兼ねます。どれも「対象が無い」ことに帰着するため同じ例外にしています。
 * <ul>
 *   <li>存在しないIDを送ってきた（ADR-0020 Q4）</li>
 *   <li>IDを送ってこなかった。{@code WHERE id = NULL} で0件になる（ADR-0020 Q6）</li>
 *   <li>削除済みの受講生を指定してきた。SQLが削除済みを除外する（ADR-0020 Q2・Q19）</li>
 * </ul>
 *
 * <p><b>HTTPのステータスコードはこのクラスが知りません。</b>
 * 404への変換は {@link GlobalExceptionHandler} が行います。
 * サービス層をHTTPから切り離し、クライアントに返す文言をハンドラ側に集約するためです
 * （ADR-0020 Q20）。
 *
 * <p><b>非検査例外（{@code RuntimeException} の子）にしています。</b>
 * 理由は<b>呼び出し元に回復の分岐が無いこと</b>です。この例外を受け取って
 * やることは「404を返す」だけで、他の正常な処理に進む道がありません。
 * 検査例外にして扱いを強制しても、通過するだけの {@code throws} が増えます（ADR-0028）。
 *
 * <p><b>ロールバックは理由になりません。</b>
 * {@code @Transactional} の既定のロールバック対象が {@code RuntimeException} と
 * {@code Error} のみであることは事実です（実測で確認）。しかし
 * {@code @Transactional(rollbackFor = Exception.class)} を付ければ検査例外でも
 * ロールバックされます（これも実測で確認）。<b>この制約は回避可能であり、
 * 非検査例外を選ぶ決定的な理由ではありません。</b>
 *
 * <p><b>代わりに失うもの。</b>
 * 検査例外ならシグネチャに {@code throws} が現れ、呼び出し元は別の経路の存在を
 * 忘れられません。非検査例外ではそれが型に現れず、{@code docs/exception-mapping.md}
 * を読まないと分かりません。ADR-0025 の順序で言えば「型」を捨てて
 * 「ドキュメント」に置いた形で、<b>その穴はテストが入るまで埋まっていません</b>（ADR-0028）。
 */
public class StudentNotFoundException extends RuntimeException {

  private final String studentId;

  /**
   * 例外を生成します。
   *
   * <p>{@code super} に渡すメッセージは<b>ログ用</b>です。
   * クライアントに返す文言はハンドラ側が持ちます。
   *
   * @param studentId 見つからなかった受講生ID。送られていない場合は null
   */
  public StudentNotFoundException(String studentId) {
    super("受講生が見つかりません: id=" + studentId);
    this.studentId = studentId;
  }

  /**
   * 見つからなかった受講生IDを返します。
   *
   * <p>ログに出すほか、<b>404の文言にも含めています</b>（ADR-0020 Q1）。
   * 含められるのは、この値が検証を通っているからです。
   * パス変数には {@code @Pattern}（段階6で追加）、ボディの {@code Student.id} にも
   * {@code @Pattern} があり、UUIDの形式でないものは400で弾かれます。
   *
   * <p>送られていない場合（null）は文言に含めません。
   *
   * @return 受講生ID。送られていない場合は null
   */
  public String getStudentId() {
    return studentId;
  }
}
