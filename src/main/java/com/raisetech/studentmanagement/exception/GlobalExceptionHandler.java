package com.raisetech.studentmanagement.exception;

import com.raisetech.studentmanagement.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.beans.TypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全コントローラーの例外をHTTPレスポンスに変換します。
 *
 * <p>扱うのは9つです。対応表は {@code docs/exception-mapping.md} にあります。
 * <ul>
 *   <li>リクエストボディの検証違反（400）</li>
 *   <li>リクエストボディを読み取れない（400）</li>
 *   <li>ハンドラが見つからない（404）</li>
 *   <li>パス変数・クエリパラメータの検証違反（400）</li>
 *   <li>対象の受講生が存在しない（404）</li>
 *   <li>対象のコース情報がその受講生のものとして存在しない（404）</li>
 *   <li>メールアドレスが既に使われている（409）</li>
 *   <li>一意制約違反（409）</li>
 *   <li>DBアクセスの失敗（503 / 409 / 500）</li>
 * </ul>
 *
 * <p><b>想定外の例外（NPEなど）は意図的に受けていません。</b>
 * 書き忘れではありません。ハンドラを置かなくてもSpring Bootの既定の経路が
 * 500を返し、内部情報も漏れません（ADR-0018）。
 * ただしその経路だけ {@code application/json} の別形式になります。
 *
 * <p><b>{@code ResponseEntityExceptionHandler} の継承を外してはいけません。</b>
 * 親クラスが Spring MVC の例外（JSONの構文エラー、メソッド不一致など）を
 * 正しい4xxに変換しています。将来 {@code @ExceptionHandler(Exception.class)} を
 * 置く場合、継承が無いとそれらが全部500に化けます。
 *
 * <p>レスポンス形式は RFC 9457 の {@code ProblemDetail}
 * （{@code application/problem+json}）です。
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  // 親クラスが protected な logger（Commons Logging）を持っているため名前を変える
  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  /** ログに出す値から落とす文字。CR・LF・その他の制御文字。 */
  private static final Pattern LOG_UNSAFE =
      Pattern.compile("[\\u0000-\\u001f\\u007f]");

  /** ログに出す値の上限。超えた分は切る。 */
  private static final int LOG_VALUE_MAX = 200;

  private static final String MESSAGE_SERVER_ERROR = "サーバー内部でエラーが発生しました。";
  private static final String MESSAGE_UNAVAILABLE = "一時的に処理できません。時間をおいて再度お試しください。";
  private static final String MESSAGE_BAD_REQUEST = "リクエストの内容が正しくありません。";
  private static final String MESSAGE_MALFORMED_BODY =
      "リクエストの形式が正しくありません。JSONの構文を確認してください。";
  private static final String MESSAGE_STUDENT_NOT_FOUND = "指定されたIDの受講生が見つかりません。";
  private static final String MESSAGE_PATH_NOT_FOUND = "指定されたURLは存在しません。";
  private static final String MESSAGE_TYPE_MISMATCH = "検索条件の値の形式が正しくありません。";
  private static final String MESSAGE_COURSE_NOT_FOUND =
      "指定されたコース情報が、その受講生のものとして見つかりません。";
  private static final String MESSAGE_DUPLICATE_EMAIL =
      "そのメールアドレスは既に登録されています。";

  /**
   * リクエストボディの検証違反の処理です。
   *
   * <p>クライアントには違反1件分のメッセージだけを返します（ADR-0017）。
   * 項目名は内部のプロパティパスでクラス構造が漏れるため返しません。
   * 残りの違反はログにのみ残します。
   *
   * <p><b>親クラスの {@code handleExceptionInternal} を通してください。</b>
   * 自分で {@code ResponseEntity} を組むと、例外が持っているヘッダー
   * （405の {@code Allow}、415の {@code Accept} など）が落ちます。
   *
   * @param ex 発生した検証違反
   * @param headers レスポンスヘッダー
   * @param status 親クラスが決めたステータス（400）
   * @param request 受け取ったリクエスト
   * @return 400のレスポンス
   */
  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status,
      WebRequest request) {

    BindingResult bindingResult = ex.getBindingResult();
    String requestId = currentRequestId();
    LOG.warn("リクエストの検証に失敗（{}件） {}: {}", bindingResult.getErrorCount(),
        describeRequest(request), allViolationsForLog(bindingResult));

    ProblemDetail problem = buildProblem(status, firstMessage(bindingResult), requestId,
        requestPath(request));
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  /**
   * パス変数・クエリパラメータの検証違反の処理です。
   *
   * <p>上書きしないと、文言が英語の既定値（{@code "Validation failure"}）になり、
   * {@code requestId} も付かず、ログに1件も出ません。
   *
   * <p>違反した値はレスポンスに含めません。未検証の文字列を返さないためです
   * （ADR-0020 Q1）。値はログにだけ出します。
   *
   * <p><b>親クラスの {@code handleExceptionInternal} を通してください。</b>
   * {@code handleMethodArgumentNotValid} と同じ理由です。
   *
   * @param ex 発生した検証違反
   * @param headers レスポンスヘッダー
   * @param status 親クラスが決めたステータス（400）
   * @param request 受け取ったリクエスト
   * @return 400のレスポンス
   */
  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status,
      WebRequest request) {

    String requestId = currentRequestId();
    LOG.warn("パス変数・クエリパラメータの検証に失敗 {}: {}",
        describeRequest(request), allViolationsForLog(ex));

    ProblemDetail problem = buildProblem(status, firstMessage(ex), requestId,
        requestPath(request));
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  /**
   * リクエストボディを読めなかった場合の処理です。
   *
   * <p>上書きしないと、文言が英語の既定値（{@code "Failed to read request"}）になり、
   * {@code requestId} も付かず、ログに1件も出ません。突き合わせる相手が存在しないため、
   * 「400が返った」以上のことが調査できません（Issue #3）。
   *
   * <p><b>{@code ex.getMessage()} をレスポンスに入れてはいけません。</b>
   * Jacksonのメッセージには行番号・列番号に加えて、クライアントが送った本文の
   * 断片が含まれます。ログにだけ出します。
   *
   * <p><b>親クラスの {@code handleExceptionInternal} を通してください。</b>
   * {@code handleMethodArgumentNotValid} と同じ理由です。
   *
   * @param ex 発生した読み取り失敗
   * @param headers レスポンスヘッダー
   * @param status 親クラスが決めたステータス（400）
   * @param request 受け取ったリクエスト
   * @return 400のレスポンス
   */
  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status,
      WebRequest request) {

    String requestId = currentRequestId();
    LOG.warn("リクエストボディを読み取れない {}: {}",
        describeRequest(request), forLog(ex.getMostSpecificCause().getMessage()));

    ProblemDetail problem = buildProblem(status, MESSAGE_MALFORMED_BODY, requestId,
        requestPath(request));
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  /**
   * 単独のパラメータの型変換に失敗した場合の処理です。
   * 非Stringの {@code @RequestParam} や {@code @PathVariable} が該当します。
   *
   * <p><b>現時点ではこのメソッドに到達する経路がありません。</b>
   * 検索条件（{@code ?ageFrom=abc}）はオブジェクトに束縛するため、
   * 型変換の失敗が {@code MethodArgumentNotValidException} の項目エラーになり、
   * {@link #handleMethodArgumentNotValid} が受けます（実測）。
   * パス変数はすべて String なので変換が起きません。
   *
   * <pre>
   * ?ageFrom=abc       → MethodArgumentNotValidException（こちらには来ない）
   * @RequestParam int  → TypeMismatchException（こちらに来る。現在は未使用）
   * </pre>
   *
   * <p>到達しないと分かっていて残しているのは、親クラスの既定が
   * <b>クライアントが送った生の値をそのまま文言に埋め込む</b>ためです。
   *
   * <pre>
   * 既定   "Failed to convert 'ageFrom' with value: 'abc'"
   * 本実装 "検索条件の値の形式が正しくありません。"
   * </pre>
   *
   * 非Stringのパラメータを1つ足した時点で漏れるため、先に塞いでいます。
   * 項目名も返しません。{@code ex.getPropertyName()} はクライアントが
   * 送ったパラメータ名であり、未知の名前がそのまま返ります。
   *
   * <p>ログレベルはWARNです。クライアント側のバグですが、
   * 連続していればAPIの使い方が誤って伝わっている可能性があります（ADR-0027）。
   *
   * @param ex 発生した型変換エラー
   * @param headers レスポンスヘッダー
   * @param status 親クラスが決めたステータス（400）
   * @param request 受け取ったリクエスト
   * @return 400のレスポンス
   */
  // 親の実装を確実に止めるため @Override を付ける。署名がずれたらコンパイルで落ちる。
  @Override
  protected ResponseEntity<Object> handleTypeMismatch(
      TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status,
      WebRequest request) {

    LOG.warn("値の型が合わない {}: {}={}", describeRequest(request),
        forLog(ex.getPropertyName()), forLog(ex.getValue()));

    ProblemDetail problem = buildProblem(status, MESSAGE_TYPE_MISMATCH,
        currentRequestId(), requestPath(request));
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  /**
   * ハンドラが見つからなかった場合の処理です。存在しないURLが該当します。
   *
   * <p>上書きしないと、文言が英語の既定値（{@code "No static resource ..."}）になり、
   * {@code requestId} と {@code timestamp} が付きません。他の4xxと応答の形が揃わず、
   * ヘッダーには {@code X-Request-Id} があるのにボディには無い、という不一致が残ります
   * （Issue #5）。
   *
   * <p><b>パスを文言に含めません。</b>既定の文言は「静的リソースとして探した」ことを
   * 明かしており、内部構造の手掛かりになります。パスは検証を通っていないため、
   * ADR-0020 Q1（検証を通った値だけ文言に入れる）の対象外です。
   *
   * <p><b>ログは出しません。</b>メソッドとパスは {@code RequestIdFilter} の
   * アクセスログが既に記録しており（ADR-0030 決定2）、ここで重ねても
   * 運用者の行動は変わりません（ADR-0027）。
   *
   * @param ex 発生したハンドラ未検出
   * @param headers レスポンスヘッダー
   * @param status 親クラスが決めたステータス（404）
   * @param request 受け取ったリクエスト
   * @return 404のレスポンス
   */
  @Override
  protected ResponseEntity<Object> handleNoResourceFoundException(
      NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status,
      WebRequest request) {

    ProblemDetail problem = buildProblem(status, MESSAGE_PATH_NOT_FOUND,
        currentRequestId(), requestPath(request));
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  /**
   * 対象の受講生が存在しない場合の処理です。
   *
   * <p>ログレベルはINFOです。404はサーバーの異常ではありません（ADR-0027）。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 404のレスポンス
   */
  @ExceptionHandler(StudentNotFoundException.class)
  public ProblemDetail handleStudentNotFound(StudentNotFoundException e,
      HttpServletRequest request) {
    String requestId = currentRequestId();
    LOG.info("該当する受講生なし {} {} id={}",
        request.getMethod(), request.getRequestURI(), e.getStudentId());

    return buildProblem(HttpStatus.NOT_FOUND, MESSAGE_STUDENT_NOT_FOUND,
        requestId, request.getRequestURI());
  }

  /**
   * 指定されたコース情報が、その受講生のものとして存在しない場合の処理です。
   *
   * <p><b>コースIDも受講生IDもレスポンスに含めてはいけません。</b>
   * 含めると、存在しないIDと他人のIDをクライアント側で見分けられ、
   * 404に統一する意味が失われます（ADR-0020 Q8）。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 404のレスポンス
   */
  @ExceptionHandler(StudentCourseNotFoundException.class)
  public ProblemDetail handleStudentCourseNotFound(StudentCourseNotFoundException e,
      HttpServletRequest request) {
    String requestId = currentRequestId();
    LOG.info("該当するコース情報なし {} {} courseId={} studentId={}",
        request.getMethod(), request.getRequestURI(), e.getCourseId(),
        e.getStudentId());

    return buildProblem(HttpStatus.NOT_FOUND, MESSAGE_COURSE_NOT_FOUND, requestId,
        request.getRequestURI());
  }

  /**
   * メールアドレスの重複の処理です。
   *
   * <p>メールアドレスの値はレスポンスに含めません。クライアントは自分が送った値を
   * 知っているため、返しても情報が増えません。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 409のレスポンス
   */
  @ExceptionHandler(DuplicateEmailException.class)
  public ProblemDetail handleDuplicateEmail(DuplicateEmailException e,
      HttpServletRequest request) {
    String requestId = currentRequestId();
    LOG.warn("メールアドレスの重複 {} {} email={}",
        request.getMethod(), request.getRequestURI(), e.getEmail());

    return buildProblem(HttpStatus.CONFLICT, MESSAGE_DUPLICATE_EMAIL, requestId,
        request.getRequestURI());
  }

  /**
   * 一意制約違反の処理です。競合時の最後の砦にあたります（ADR-0020 Q13・Q14）。
   *
   * <p><b>対象を {@code DuplicateKeyException} に限定しています。</b>
   * 親の {@code DataIntegrityViolationException} にすると、{@code NOT NULL} 違反や
   * 外部キー違反まで409になります。それらは値を変えても成功しないため、
   * 409の意味（衝突。変えれば成功しうる）に合いません。
   *
   * <p><b>一意制約は {@code uk_students_email_live} の1つだけという前提です。</b>
   * 制約を増やす場合は、どの制約に違反したかをここで見分ける必要があります。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 409のレスポンス
   */
  @ExceptionHandler(DuplicateKeyException.class)
  public ProblemDetail handleDuplicateKey(DuplicateKeyException e,
      HttpServletRequest request) {
    String requestId = currentRequestId();
    LOG.warn("一意制約違反。サービス層のチェックをすり抜けた {} {}",
        request.getMethod(), request.getRequestURI(), e);

    return buildProblem(HttpStatus.CONFLICT, MESSAGE_DUPLICATE_EMAIL, requestId,
        request.getRequestURI());
  }

  /**
   * DBアクセスの失敗の処理です。
   *
   * <p>接続不能とタイムアウトは時間をおけば回復しうるため503、一意制約違反は
   * クライアント起因なので409、それ以外は500を返します。
   *
   * <p><b>一意制約違反の判定が {@link #handleDuplicateKey} と二重にあるのは意図的です。</b>
   * Springの型一致は、まず例外自身の型で探し、見つからなければ原因を辿る2段構えです。
   * このクラスは {@code DataAccessException}（広い型）のハンドラを持つため、
   * 包まれた例外は1段目でここに一致し、狭い型のハンドラは呼ばれません。
   *
   * <pre>
   * 現在  DuplicateKeyException が最上位    → 狭い型が勝つ → 409
   * 包まれると
   *       MyBatisSystemException            → ここが一致   → 500
   *         └ DuplicateKeyException            原因は見られない
   * </pre>
   *
   * <b>バッチ実行への変更やライブラリ更新で包まれた瞬間、コンパイルも警告も
   * ログも出さずに500へ落ちます。</b>自分で辿る形にして防いでいます
   * （ADR-0019・ADR-0024）。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 503・409・500のいずれかのレスポンス
   */
  @ExceptionHandler(DataAccessException.class)
  public ProblemDetail handleDataAccess(DataAccessException e, HttpServletRequest request) {
    String requestId = currentRequestId();

    if (isConnectionProblem(e)) {
      LOG.error("DBに接続できない、またはタイムアウト {} {}",
          request.getMethod(), request.getRequestURI(), e);
      return buildProblem(HttpStatus.SERVICE_UNAVAILABLE, MESSAGE_UNAVAILABLE, requestId,
          request.getRequestURI());
    }

    // 文言を handleDuplicateKey と分けている。どちらの経路を通ったかがログで分かる。
    if (hasCause(e, DuplicateKeyException.class)) {
      LOG.warn("一意制約違反。包まれた状態で届いた {} {}",
          request.getMethod(), request.getRequestURI(), e);
      return buildProblem(HttpStatus.CONFLICT, MESSAGE_DUPLICATE_EMAIL, requestId,
          request.getRequestURI());
    }

    LOG.error("DBアクセスに失敗 {} {}",
        request.getMethod(), request.getRequestURI(), e);
    return buildProblem(HttpStatus.INTERNAL_SERVER_ERROR, MESSAGE_SERVER_ERROR, requestId,
        request.getRequestURI());
  }

  /**
   * 指定した型のいずれかが原因チェーンに含まれるかを判定します。
   *
   * <p>狭い型のハンドラに任せる形にしないのは、広い型のハンドラを足した時点で
   * <b>コンパイルも警告もログも出さずに効かなくなる</b>ためです（ADR-0019）。
   *
   * <p>可変長引数にしているのは、チェーンを1周で済ませるためです。
   *
   * @param e 判定対象の例外
   * @param types 探す型。いずれか1つでも含まれれば true
   * @return 指定した型のいずれかが含まれるなら true
   */
  private boolean hasCause(Throwable e, Class<?>... types) {
    Throwable current = e;
    while (current != null) {
      for (Class<?> type : types) {
        if (type.isInstance(current)) {
          return true;
        }
      }
      // 自分自身を原因に持つ例外があるため、無限ループを避ける
      Throwable cause = current.getCause();
      current = (cause == current) ? null : cause;
    }
    return false;
  }

  /**
   * 接続不能・タイムアウトが原因かどうかを判定します。
   *
   * @param e 判定対象の例外
   * @return 接続不能またはタイムアウトが原因なら true
   */
  private boolean isConnectionProblem(Throwable e) {
    return hasCause(e, DataAccessResourceFailureException.class, QueryTimeoutException.class);
  }

  /**
   * レスポンスの本体を組み立てます。
   *
   * <p><b>例外のメッセージ・クラス名・スタックトレース・SQL・テーブル名・
   * ファイルパスは一切含めてはいけません。</b>内部構造が漏れると攻撃の
   * 下調べに使われます。詳細はログ側に出し、{@code requestId} で突き合わせます。
   * テストで固定する作業は Issue #2。
   *
   * @param status 返すHTTPステータス
   * @param detail クライアントに見せる文言
   * @param requestId ログと突き合わせるための識別子
   * @param requestPath リクエストされたパス。取得できない場合は null
   * @return 組み立てたレスポンス本体
   */
  private ProblemDetail buildProblem(HttpStatusCode status, String detail, String requestId,
      String requestPath) {
    ProblemDetail problem = ProblemDetail.forStatus(status);
    problem.setTitle(HttpStatus.valueOf(status.value()).getReasonPhrase());
    problem.setDetail(detail);
    if (requestPath != null) {
      problem.setInstance(URI.create(requestPath));
    }
    problem.setProperty("requestId", requestId);
    problem.setProperty("timestamp", Instant.now());
    return problem;
  }

  /**
   * このリクエストの識別子を MDC から取り出します。
   *
   * <p>採番は {@link RequestIdFilter} が入口で行います（ADR-0030）。ここでは発行しません。
   * Filter を通らない経路では null になり、レスポンスの {@code requestId} も null になります。
   *
   * @return 8文字の識別子。Filter を通っていない場合は null
   */
  private String currentRequestId() {
    return MDC.get(RequestIdFilter.MDC_KEY);
  }


  /**
   * 項目の違反から、レスポンスにもログにも出してよいメッセージを選びます。
   *
   * <p>型変換に失敗した違反（{@code isBindingFailure()} が true）では、
   * Spring が組み立てる既定のメッセージにクライアントが送った値がそのまま入ります。
   * そのまま出すと、レスポンスへの値の混入と、ログへの改行の混入の両方が起きます。
   * 値は {@code forLog} を通した形でのみログに出すため、ここでは固定の文言に差し替えます。
   *
   * <p>制約違反（{@code @Size} など）の既定メッセージはこちらで定義した固定文言のため、
   * そのまま使います。
   *
   * @param fieldError 項目に紐づく違反
   * @return 出してよいメッセージ
   */
  private String messageOf(FieldError fieldError) {
    return fieldError.isBindingFailure() ? MESSAGE_TYPE_MISMATCH : fieldError.getDefaultMessage();
  }

  /**
   * クライアントに返す1件を選びます。
   *
   * <p>Bean Validation は違反の順序を保証しません。素のまま先頭を取ると
   * 同じリクエストでも返る文言が変わるため、項目名で並べ替えて固定しています。
   *
   * <p><b>型変換の失敗は {@code getDefaultMessage()} を使いません。</b>
   * そこに入っているのは Spring が組み立てた英語の文言で、
   * <b>クライアントが送った生の値がそのまま埋まっています</b>（実測）。
   *
   * <pre>
   * "Failed to convert property value of type 'java.lang.String' to required
   *  type 'java.lang.Integer' for property 'ageFrom'; For input string: \"SECRET値\""
   * </pre>
   *
   * 検証を通った値だけをレスポンスに入れる方針（ADR-0020 Q1）に反するため、
   * 固定の文言に差し替えます。差し替えは {@link #messageOf(FieldError)} が行います（ADR-0033）。
   * 値は {@code forLog} を通した形でログに出します。
   *
   * <p>{@code isBindingFailure()} は「値を型に変換できなかった」違反で true になります。
   * 制約違反（{@code @Size} など）では false です。
   *
   * @param bindingResult 検証結果
   * @return 返すメッセージ。メッセージが取れない場合は既定の文言
   */
  private String firstMessage(BindingResult bindingResult) {
    Optional<String> fromField = bindingResult.getFieldErrors().stream()
        .sorted(Comparator.comparing(FieldError::getField))
        .map(this::messageOf)
        .filter(Objects::nonNull)
        .findFirst();

    if (fromField.isPresent()) {
      return fromField.get();
    }

    // 項目に紐づかない違反（クラス単位の制約など）
    return bindingResult.getGlobalErrors().stream()
        .map(ObjectError::getDefaultMessage)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(MESSAGE_BAD_REQUEST);
  }

  /**
   * ログに出す全違反の一覧を組み立てます。
   *
   * <p>クライアントに返さない項目名と拒否された値も含めます。
   * <b>秘匿すべき値を扱う項目が増えた場合は、ここから除外してください。</b>
   *
   * @param bindingResult 検証結果
   * @return ログ用の文字列
   */
  private String allViolationsForLog(BindingResult bindingResult) {
    return bindingResult.getAllErrors().stream()
        .map(error -> error instanceof FieldError fieldError
            ? "%s=[%s] %s".formatted(fieldError.getField(), forLog(fieldError.getRejectedValue()),
            messageOf(fieldError))
            : "%s %s".formatted(error.getObjectName(), error.getDefaultMessage()))
        .collect(Collectors.joining(" / "));
  }

  /**
   * パス変数・クエリパラメータの違反から、クライアントに返す1件を選びます。
   *
   * @param ex 発生した検証違反
   * @return 返すメッセージ。メッセージが取れない場合は既定の文言
   */
  private String firstMessage(HandlerMethodValidationException ex) {
    return ex.getParameterValidationResults().stream()
        .flatMap(result -> result.getResolvableErrors().stream())
        .map(MessageSourceResolvable::getDefaultMessage)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(MESSAGE_BAD_REQUEST);
  }

  /**
   * ログに出す全違反の一覧を組み立てます。パス変数・クエリパラメータ用です。
   *
   * <p>クライアントに返さないパラメータ名と違反した値も含めます。
   * <b>秘匿すべき値を受けるパラメータが増えた場合は、ここから除外してください。</b>
   *
   * @param ex 発生した検証違反
   * @return 「パラメータ名=値: メッセージ」をカンマで連結した文字列
   */
  private String allViolationsForLog(HandlerMethodValidationException ex) {
    return ex.getParameterValidationResults().stream()
        .flatMap(result -> result.getResolvableErrors().stream()
            .map(error -> result.getMethodParameter().getParameterName()
                + "=" + forLog(result.getArgument())
                + ": " + error.getDefaultMessage()))
        .collect(Collectors.joining(", "));
  }

  /**
   * リクエストされたパスを取り出します。
   *
   * <p>親クラスのメソッドは {@code WebRequest} を渡してくるため、
   * {@code HttpServletRequest} を受ける自前のハンドラと型を揃えるための橋渡しです。
   *
   * @param request 受け取ったリクエスト
   * @return パス。取得できない場合は null
   */
  private String requestPath(WebRequest request) {
    if (request instanceof ServletWebRequest servletWebRequest) {
      return servletWebRequest.getRequest().getRequestURI();
    }
    return null;
  }

  /**
   * ログ用にメソッドとパスを組み立てます。
   *
   * @param request 受け取ったリクエスト
   * @return 「POST /registerStudent」形式の文字列
   */
  private String describeRequest(WebRequest request) {
    if (request instanceof ServletWebRequest servletWebRequest) {
      HttpServletRequest raw = servletWebRequest.getRequest();
      return raw.getMethod() + " " + raw.getRequestURI();
    }
    return "(不明なリクエスト)";
  }

  /**
   * クライアント由来の値を、ログに出せる形にして返します。
   *
   * <p><b>制御文字を落とします。</b>ログは改行で1件を区切るため、値に改行が混ざると
   * 1件が2件に見えます。偽のタイムスタンプ・スレッド名・リクエストIDを並べた行を
   * 作られると、本物と区別できません（2026-12-14 に実測）。
   *
   * <p>長さも {@value #LOG_VALUE_MAX} 文字で切ります。検証違反の値は
   * 長さ制限を超えて届くため、そのまま出すと1リクエストでログを膨らませられます。
   *
   * <p><b>ログに出す値を増やすときは必ずここを通してください。</b>
   * 個別に対処すると、新しく足した1箇所だけが抜けます。
   *
   * @param value クライアント由来の値。null 可
   * @return ログに出せる形にした文字列
   */
  private String forLog(Object value) {
    if (value == null) {
      return "null";
    }
    String text = LOG_UNSAFE.matcher(value.toString()).replaceAll("_");
    return text.length() <= LOG_VALUE_MAX
        ? text
        : text.substring(0, LOG_VALUE_MAX) + "...(以下" + (text.length() - LOG_VALUE_MAX) + "文字)";
  }
}
