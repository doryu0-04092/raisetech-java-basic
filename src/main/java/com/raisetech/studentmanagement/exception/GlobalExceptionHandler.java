package com.raisetech.studentmanagement.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 全コントローラーの例外をここで受け取り、HTTPレスポンスに変換します。
 *
 * <p>現時点ではサーバー側の失敗（5xx）のみを扱います。業務ルール違反（4xx）は未実装です。
 *
 * <p><b>ResponseEntityExceptionHandler を継承している理由。</b>
 * Spring MVC が投げる例外（JSONの構文エラー、バリデーション違反、メソッド不一致など）は、
 * 親クラスが個別に受け持って正しい4xxに変換します。
 * 継承せずに {@code @ExceptionHandler(Exception.class)} だけを置くと、
 * それらも全部500に化けます。コントローラーのアドバイスは
 * {@code DefaultHandlerExceptionResolver} より先に動くためです。
 *
 * <p><b>レスポンス形式。</b>
 * RFC 9457 の {@code ProblemDetail} を使います。Content-Type は {@code application/problem+json}。
 * 親クラスが4xxに対して返す形式と同じになるよう、5xx側も揃えています。
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  // 親クラスが protected な logger（Commons Logging）を持っているため、名前を変えて宣言する
  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private static final String MESSAGE_SERVER_ERROR = "サーバー内部でエラーが発生しました。";
  private static final String MESSAGE_UNAVAILABLE = "一時的に処理できません。時間をおいて再度お試しください。";

  /**
   * DBアクセスの失敗の処理です。
   *
   * <p>接続不能とタイムアウトは時間をおけば回復しうるため、503を返して再試行の可能性を伝えます。
   * それ以外（SQLの誤りなど）は再送しても結果が変わらないため500を返します。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 503または500のレスポンス
   */
  // TODO 一意制約違反などクライアント起因のものが500に混ざっている。4xxへの振り分けは別途対応
  @ExceptionHandler(DataAccessException.class)
  public ProblemDetail handleDataAccess(DataAccessException e, HttpServletRequest request) {
    String errorId = newErrorId();

    if (isConnectionProblem(e)) {
      LOG.error("[{}] DBに接続できない、またはタイムアウト {} {}",
          errorId, request.getMethod(), request.getRequestURI(), e);
      return buildProblem(HttpStatus.SERVICE_UNAVAILABLE, MESSAGE_UNAVAILABLE, errorId, request);
    }

    LOG.error("[{}] DBアクセスに失敗 {} {}",
        errorId, request.getMethod(), request.getRequestURI(), e);
    return buildProblem(HttpStatus.INTERNAL_SERVER_ERROR, MESSAGE_SERVER_ERROR, errorId, request);
  }

  /**
   * 想定していない例外すべての処理です。最後の砦になります。
   * ここに到達するものは原則としてバグなので、ログを見て修正する対象になります。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 500のレスポンス
   */
  @ExceptionHandler(Exception.class)
  public ProblemDetail handleUnexpected(Exception e, HttpServletRequest request) {
    String errorId = newErrorId();
    LOG.error("[{}] 予期しないエラー {} {}",
        errorId, request.getMethod(), request.getRequestURI(), e);

    return buildProblem(HttpStatus.INTERNAL_SERVER_ERROR, MESSAGE_SERVER_ERROR, errorId, request);
  }

  /**
   * 接続不能・タイムアウトが原因かどうかを、原因チェーンを辿って判定します。
   *
   * <p>型での振り分けができません。MyBatisは例外を {@code MyBatisSystemException} で包むため、
   * {@code @ExceptionHandler(DataAccessResourceFailureException.class)} に一致しません。
   * Springは例外自身の型で一致するハンドラが見つかると原因チェーンを辿らないため、
   * 包まれた中身は自分で調べる必要があります。
   *
   * @param e 判定対象の例外
   * @return 接続不能またはタイムアウトが原因なら true
   */
  private boolean isConnectionProblem(Throwable e) {
    Throwable current = e;
    while (current != null) {
      if (current instanceof DataAccessResourceFailureException
          || current instanceof QueryTimeoutException) {
        return true;
      }
      // 自分自身を原因に持つ例外があるため、無限ループを避ける
      Throwable cause = current.getCause();
      current = (cause == current) ? null : cause;
    }
    return false;
  }

  /**
   * レスポンスの本体を組み立てます。
   *
   * <p>例外のメッセージ・クラス名・スタックトレース・SQLは<b>一切含めません。</b>
   * 内部構造が漏れると攻撃の下調べに使われるためです。
   * 詳細はログ側にのみ出力し、errorId で突き合わせます。
   *
   * @param status 返すHTTPステータス
   * @param detail クライアントに見せる文言
   * @param errorId ログと突き合わせるための識別子
   * @param request 受け取ったリクエスト
   * @return 組み立てたレスポンス本体
   */
  private ProblemDetail buildProblem(HttpStatus status, String detail, String errorId,
      HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(status.getReasonPhrase());
    problem.setInstance(URI.create(request.getRequestURI()));
    problem.setProperty("errorId", errorId);
    problem.setProperty("timestamp", Instant.now());
    return problem;
  }

  /**
   * ログとレスポンスを突き合わせるための識別子を発行します。
   *
   * <p>これが無いと「500が返った」という報告からログ中の該当箇所を特定できません。
   * 口頭やチャットで伝えられる長さにするため、UUIDの先頭8文字のみを使います。
   *
   * @return 8文字の識別子
   */
  private String newErrorId() {
    return UUID.randomUUID().toString().substring(0, 8);
  }
}
