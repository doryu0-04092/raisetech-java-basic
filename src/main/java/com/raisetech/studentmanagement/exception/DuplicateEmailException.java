package com.raisetech.studentmanagement.exception;

/**
 * そのメールアドレスが既に使われていることを表します。
 *
 * <p>2つの経路から投げられます。<b>どちらも同じ409になります。</b>
 * <ul>
 *   <li>サービス層が登録・更新の前に数えて見つけた場合（通常はこちら）</li>
 *   <li>DBの一意制約が弾いた場合。{@code DuplicateKeyException} をハンドラが
 *       この例外に相当する409へ変換します</li>
 * </ul>
 *
 * <p><b>サービス層のチェックは安全装置ではありません。</b>
 * 数えてから書き込むまでの間に別のリクエストが入ると、両方が「0件」を見て
 * 両方とも書き込みに進みます（check-then-act）。この隙間はアプリ側のコードでは
 * 原理的に塞げません。最後の砦はDBの一意制約で、サービス層のチェックは
 * 通常のケースで分かりやすい応答を返すためのものです（ADR-0020 Q13）。
 *
 * <p><b>削除済みの受講生のメールアドレスは重複になりません。</b>
 * 論理削除は行を消さないため、素朴に一意制約を張ると削除済みの行が枠を占有し、
 * 再登録が永久にできなくなります。生成列 {@code email_key} に
 * 「削除済みならIDを混ぜる」という計算を入れて回避しています（ADR-0020 Q18）。
 *
 * <p><b>404ではなく409を返す理由。</b>
 * 404は「対象が無い」、409は「現在の状態と衝突している」を表します。
 * メールアドレスの重複は後者で、<b>クライアントが値を変えれば成功しうる</b>点が
 * 404と違います。再試行の余地があることをステータスコードで伝えます。
 *
 * <p>HTTPのステータスコードはこのクラスが知りません。409への変換は
 * {@link GlobalExceptionHandler} が行います（ADR-0020 Q20）。
 * {@link StudentNotFoundException} と同じ理由で非検査例外にしています（ADR-0028）。
 */
public class DuplicateEmailException extends RuntimeException {

  private final String email;

  /**
   * 例外を生成します。
   *
   * <p>{@code super} に渡すメッセージは<b>ログ用</b>です。
   * クライアントに返す文言はハンドラ側が持ちます。
   *
   * @param email 既に使われていたメールアドレス
   */
  public DuplicateEmailException(String email) {
    super("メールアドレスが既に使われています: email=" + email);
    this.email = email;
  }

  /**
   * 既に使われていたメールアドレスを返します。
   *
   * <p>ログに出すための値です。レスポンスには含めていません。
   * {@code @Email} と {@code @NotBlank} を通った値なので形式は保証されますが、
   * クライアントは自分が送った値を知っているため、返しても情報が増えません。
   *
   * @return メールアドレス
   */
  public String getEmail() {
    return email;
  }
}
