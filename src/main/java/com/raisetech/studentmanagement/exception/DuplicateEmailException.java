package com.raisetech.studentmanagement.exception;

/**
 * そのメールアドレスが既に使われていることを表します。
 *
 * <p>2つの経路から投げられ、どちらも409になります。
 * <ul>
 *   <li>サービス層が書き込みの前に数えて見つけた場合（通常はこちら）</li>
 *   <li>DBの一意制約が弾き、ハンドラが {@code DuplicateKeyException} を変換した場合</li>
 * </ul>
 *
 * <p>一意性を保証するのはDBの制約です。サービス層のチェックは check-then-act の
 * 隙間を塞げないため、通常のケースで分かりやすい応答を返すためのものです
 * （ADR-0020 Q13）。削除済みの受講生のメールアドレスは重複になりません
 * （生成列 {@code email_key}。ADR-0020 Q18）。
 *
 * <p><b>404ではなく409です。</b> クライアントが値を変えれば成功しうるため、
 * 再試行の余地があることをステータスコードで伝えます。
 *
 * <p>409への変換は {@link GlobalExceptionHandler} が行います（ADR-0020 Q20）。
 */
public class DuplicateEmailException extends RuntimeException {

  private final String email;

  /**
   * 例外を生成します。{@code super} に渡すメッセージはログ用です。
   *
   * @param email 既に使われていたメールアドレス
   */
  public DuplicateEmailException(String email) {
    super("メールアドレスが既に使われています: email=" + email);
    this.email = email;
  }

  /**
   * 既に使われていたメールアドレスを返します。ログ用です。
   *
   * <p>レスポンスには含めていません。クライアントは自分が送った値を
   * 知っているため、返しても情報が増えません。
   *
   * @return メールアドレス
   */
  public String getEmail() {
    return email;
  }
}
