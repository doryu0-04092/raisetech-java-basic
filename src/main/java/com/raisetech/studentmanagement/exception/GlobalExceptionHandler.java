package com.raisetech.studentmanagement.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Instant;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 全コントローラーの例外をここで受け取り、HTTPレスポンスに変換します。
 *
 * <p>扱うのは次の8つです。
 * <ul>
 *   <li><b>DBアクセスの失敗</b>（500 / 503）</li>
 *   <li><b>リクエストボディの検証違反</b>（400）</li>
 *   <li><b>パス変数・クエリパラメータの検証違反</b>（400）</li>
 *   <li><b>対象の受講生が存在しない</b>（404）</li>
 *   <li><b>対象のコース情報がその受講生のものとして存在しない</b>（404）</li>
 *   <li><b>リクエスト内で受講生IDが食い違っている</b>（400）</li>
 *   <li><b>メールアドレスが既に使われている</b>（409）</li>
 *   <li><b>一意制約違反（競合時の最後の砦）</b>（409）</li>
 * </ul>
 *
 * <p><b>想定外の例外（NPEなど）は意図的に受けていません。</b>
 * 書き忘れではなく、実測して不要と判断した結果です（ADR-0018）。
 * ハンドラを置かなくてもSpring Bootの既定の経路が500を返し、内部情報も漏れず、
 * Tomcatがスタックトレース全体を ERROR で出力します。
 *
 * <p><b>ResponseEntityExceptionHandler を継承している理由。</b>
 * {@code handleMethodArgumentNotValid} を上書きするためです。
 * 親クラスは Spring MVC が投げる例外（JSONの構文エラー、メソッド不一致など）を
 * 個別に受け持って正しい4xxに変換します。
 * 将来 {@code @ExceptionHandler(Exception.class)} を置く場合、この継承が無いと
 * それらも全部500に化けます。コントローラーのアドバイスは
 * {@code DefaultHandlerExceptionResolver} より先に動くためです。
 *
 * <p><b>レスポンス形式。</b>
 * RFC 9457 の {@code ProblemDetail} を使います。Content-Type は {@code application/problem+json}。
 * ただし想定外の500だけは既定の経路に任せているため {@code application/json} の別形式になります。
 * 形式の混在はADR-0018で許容した代償です。
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  // 親クラスが protected な logger（Commons Logging）を持っているため、名前を変えて宣言する
  private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private static final String MESSAGE_SERVER_ERROR = "サーバー内部でエラーが発生しました。";
  private static final String MESSAGE_UNAVAILABLE = "一時的に処理できません。時間をおいて再度お試しください。";
  private static final String MESSAGE_BAD_REQUEST = "リクエストの内容が正しくありません。";
  private static final String MESSAGE_STUDENT_NOT_FOUND = "指定されたIDの受講生が見つかりません。";
  private static final String MESSAGE_STUDENT_NOT_FOUND_WITH_ID =
      "指定されたIDの受講生が見つかりません: %s";
  private static final String MESSAGE_COURSE_NOT_FOUND =
      "指定されたコース情報が、その受講生のものとして見つかりません。";
  private static final String MESSAGE_DUPLICATE_EMAIL =
      "そのメールアドレスは既に登録されています。";
  private static final String MESSAGE_ID_MISMATCH =
      "リクエスト内の受講生IDが一致していません。";

  /**
   * リクエストボディの検証違反の処理です。
   *
   * <p>クライアントには<b>違反1件分のメッセージだけ</b>を返します。
   * 項目名・拒否された値・違反コードは返しません。
   * 項目名は内部のプロパティパスであり、クラス構造が外部に漏れるためです。
   *
   * <p>複数違反があっても1件に絞るため、<b>残りはログにのみ残します。</b>
   * このクラスが例外を受け持つようになった結果、
   * {@code DefaultHandlerExceptionResolver} が出していたWARNが届かなくなったため、
   * ここで出し直しています。
   *
   * <p><b>親クラスの {@code handleExceptionInternal} を通す必要があります。</b>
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
    String errorId = newErrorId();
    LOG.warn("[{}] リクエストの検証に失敗（{}件） {}: {}", errorId, bindingResult.getErrorCount(),
        describeRequest(request), allViolationsForLog(bindingResult));

    ProblemDetail problem = buildProblem(status, firstMessage(bindingResult), errorId,
        requestPath(request));
    return handleExceptionInternal(ex, problem, headers, status, request);
  }


  /**
   * パス変数・クエリパラメータの検証違反の処理です。
   *
   * <p><b>親クラスも同名のメソッドを持っています。</b> 上書きの目的は3つで、
   * 上書きしない場合に何が足りないかを実測しました（段階6）。
   *
   * <pre>
   * 上書き前  {"detail":"Validation failure","status":400,...}
   *            文言が英語の既定値。errorId が無い。ログに1件も出ない
   * </pre>
   *
   * <p>検証違反はクライアント起因なので、レスポンスに errorId を載せ（ADR-0020 Q21）、
   * ログに WARN で残します。
   *
   * <p><b>違反した値はレスポンスに含めません。</b>
   * 未検証の文字列をそのまま返さないという原則のためです（ADR-0020 Q1）。
   * 値はログにだけ出します。
   *
   * <p><b>親クラスの {@code handleExceptionInternal} を通します。</b>
   * {@code handleMethodArgumentNotValid} と同じ理由で、自分で
   * {@code ResponseEntity} を組むと例外が持っているヘッダーが落ちます。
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

    String errorId = newErrorId();
    LOG.warn("[{}] パス変数・クエリパラメータの検証に失敗 {}: {}",
        errorId, describeRequest(request), allViolationsForLog(ex));

    ProblemDetail problem = buildProblem(status, firstMessage(ex), errorId,
        requestPath(request));
    return handleExceptionInternal(ex, problem, headers, status, request);
  }

  /**
   * 対象の受講生が存在しない場合の処理です。
   *
   * <p>ログレベルは<b>INFO</b>です。404はサーバーの異常ではなく、
   * 消された受講生の古いリンクを開いただけでも発生する正常な応答のため、
   * 「見た人が対応すべきもの」を表すWARNには当てません。
   * ただしレスポンスに errorId を載せる以上、既定で出力されない DEBUG にはできません。
   *
   * <p><b>IDの値はレスポンスに含めていません。</b>
   * パス変数の検証が未実装で、任意の文字列が入りえるためです（ADR-0020 Q1）。
   * 検証を入れた後に含めます。ログには内部向けなので出しています。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 404のレスポンス
   */
  @ExceptionHandler(StudentNotFoundException.class)
  public ProblemDetail handleStudentNotFound(StudentNotFoundException e,
      HttpServletRequest request) {
    String errorId = newErrorId();
    LOG.info("[{}] 該当する受講生なし {} {} id={}",
        errorId, request.getMethod(), request.getRequestURI(), e.getStudentId());

    return buildProblem(HttpStatus.NOT_FOUND, studentNotFoundMessage(e.getStudentId()),
        errorId, request.getRequestURI());
  }

  /**
   * 指定されたコース情報が、その受講生のものとして存在しない場合の処理です。
   *
   * <p>ログレベルは<b>INFO</b>です。{@code handleStudentNotFound} と同じ理由で、
   * サーバーの異常ではないためWARNには当てません。
   *
   * <p><b>コースIDも受講生IDもレスポンスに含めていません。</b>
   * 含めると、存在しないIDと他人のIDをクライアント側で見分けられてしまいます。
   * 404に統一する意味が失われるため、ログだけに出します（ADR-0020 Q8）。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 404のレスポンス
   */
  @ExceptionHandler(StudentCourseNotFoundException.class)
  public ProblemDetail handleStudentCourseNotFound(StudentCourseNotFoundException e,
      HttpServletRequest request) {
    String errorId = newErrorId();
    LOG.info("[{}] 該当するコース情報なし {} {} courseId={} studentId={}",
        errorId, request.getMethod(), request.getRequestURI(), e.getCourseId(),
        e.getStudentId());

    return buildProblem(HttpStatus.NOT_FOUND, MESSAGE_COURSE_NOT_FOUND, errorId,
        request.getRequestURI());
  }

  /**
   * リクエスト内で受講生IDが食い違っている場合の処理です。
   *
   * <p>ログレベルは<b>WARN</b>です。400は「リクエストを作った側に直すべきものがある」
   * ことを意味し、見た人が対応すべきものに当たるためです。
   * 検証違反（{@code handleMethodArgumentNotValid}）と同じ基準です。
   *
   * <p><b>IDの値はレスポンスに含めていません。</b>
   * 検証を通っていないクライアント入力のためです（ADR-0020 Q1と同じ理由）。
   * どの項目が食い違っていたかは文言で伝わるため、値は不要です。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 400のレスポンス
   */
  @ExceptionHandler(StudentIdMismatchException.class)
  public ProblemDetail handleStudentIdMismatch(StudentIdMismatchException e,
      HttpServletRequest request) {
    String errorId = newErrorId();
    LOG.warn("[{}] リクエスト内で受講生IDが食い違っている {} {} courseId={} expected={} actual={}",
        errorId, request.getMethod(), request.getRequestURI(), e.getCourseId(),
        e.getExpectedStudentId(), e.getActualStudentId());

    return buildProblem(HttpStatus.BAD_REQUEST, MESSAGE_ID_MISMATCH, errorId,
        request.getRequestURI());
  }


  /**
   * メールアドレスの重複の処理です。
   *
   * <p>ログレベルは<b>WARN</b>です。400と同じく「送った側に直すべきものがある」ため、
   * 見た人が対応すべきものに当たります。
   *
   * <p><b>メールアドレスの値はレスポンスに含めていません。</b>
   * クライアントは自分が送った値を知っているため、返しても情報が増えません。
   *
   * <p><b>404ではなく409です。</b> 409は「現在の状態と衝突している」を表し、
   * クライアントが値を変えれば成功しうる点が404と違います。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 409のレスポンス
   */
  @ExceptionHandler(DuplicateEmailException.class)
  public ProblemDetail handleDuplicateEmail(DuplicateEmailException e,
      HttpServletRequest request) {
    String errorId = newErrorId();
    LOG.warn("[{}] メールアドレスの重複 {} {} email={}",
        errorId, request.getMethod(), request.getRequestURI(), e.getEmail());

    return buildProblem(HttpStatus.CONFLICT, MESSAGE_DUPLICATE_EMAIL, errorId,
        request.getRequestURI());
  }

  /**
   * 一意制約違反の処理です。<b>競合時の最後の砦</b>にあたります。
   *
   * <p>サービス層のチェックは「数えてから書き込む」形なので、その隙間に別のリクエストが
   * 入ると両方が通ってしまいます。ここに到達するのはその競合が起きた場合で、
   * 通常の運用では滅多に通りません（ADR-0020 Q13・Q14）。
   *
   * <p><b>対象を {@code DuplicateKeyException} に限定しています。</b>
   * 親の {@code DataIntegrityViolationException} にすると、{@code NOT NULL} 違反や
   * 外部キー違反まで409になります。それらはクライアントが値を変えても成功しないため、
   * 409の意味（衝突。変えれば成功しうる）に合いません。
   *
   * <p><b>現状、一意制約は {@code uk_students_email_live} の1つだけ</b>なので、
   * メールアドレスの重複として扱えます。制約を増やす場合はここで
   * どの制約に違反したかを見分ける必要があります。
   *
   * <p>ログレベルは<b>WARN</b>です。競合は異常ではありませんが、頻発するなら
   * サービス層のチェックが機能していない可能性があるため、気付ける水準に置きます。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 409のレスポンス
   */
  @ExceptionHandler(DuplicateKeyException.class)
  public ProblemDetail handleDuplicateKey(DuplicateKeyException e,
      HttpServletRequest request) {
    String errorId = newErrorId();
    LOG.warn("[{}] 一意制約違反。サービス層のチェックをすり抜けた {} {}",
        errorId, request.getMethod(), request.getRequestURI(), e);

    return buildProblem(HttpStatus.CONFLICT, MESSAGE_DUPLICATE_EMAIL, errorId,
        request.getRequestURI());
  }

  /**
   * DBアクセスの失敗の処理です。
   *
   * <p>接続不能とタイムアウトは時間をおけば回復しうるため、503を返して再試行の可能性を伝えます。
   * 一意制約違反はクライアント起因なので409を返します。
   * それ以外（SQLの誤りなど）は再送しても結果が変わらないため500を返します。
   *
   * <h2>なぜ一意制約違反の判定がここにもあるのか</h2>
   *
   * <p>{@link #handleDuplicateKey} が同じ判定を持っています。二重に見えますが必要です。
   *
   * <pre>
   * Springの型一致は2段構え
   *   ① 例外自身の型で探す → 見つかったら確定。原因は見ない
   *   ② 見つからなければ原因を再帰的に探す
   * </pre>
   *
   * <p>このクラスは {@code DataAccessException}（広い型）のハンドラを持つため、
   * 包まれた例外は①段でこちらに一致し、<b>狭い型のハンドラは呼ばれません。</b>
   *
   * <pre>
   * 現在  DuplicateKeyException が最上位で飛ぶ → ①段で狭い型が勝つ   → 409
   * 包まれると
   *       MyBatisSystemException               → ①段でこちらが一致   → 500
   *         └ DuplicateKeyException               原因は見られない
   * </pre>
   *
   * <p>今うまく動いているのはMyBatisの例外変換の実装に依存した<b>暗黙の契約</b>です。
   * バッチ実行（{@code ExecutorType.BATCH}）への変更やライブラリ更新で包まれた瞬間、
   * <b>コンパイルも警告もログも出さずに500へ落ちます。</b>
   *
   * <p>ADR-0019 がこの失敗の形を実測して「自分で辿る形にしておけば、
   * ハンドラ構成の変化で壊れない」と決めていました。
   * その決定を503にだけ適用し、409に適用していなかったのを揃えたものです（ADR-0024）。
   *
   * @param e 発生した例外
   * @param request 受け取ったリクエスト
   * @return 503・409・500のいずれかのレスポンス
   */
  @ExceptionHandler(DataAccessException.class)
  public ProblemDetail handleDataAccess(DataAccessException e, HttpServletRequest request) {
    String errorId = newErrorId();

    if (isConnectionProblem(e)) {
      LOG.error("[{}] DBに接続できない、またはタイムアウト {} {}",
          errorId, request.getMethod(), request.getRequestURI(), e);
      return buildProblem(HttpStatus.SERVICE_UNAVAILABLE, MESSAGE_UNAVAILABLE, errorId,
          request.getRequestURI());
    }

    // 文言を handleDuplicateKey と分けている。どちらの経路を通ったかがログで分かる。
    if (hasCause(e, DuplicateKeyException.class)) {
      LOG.warn("[{}] 一意制約違反。包まれた状態で届いた {} {}",
          errorId, request.getMethod(), request.getRequestURI(), e);
      return buildProblem(HttpStatus.CONFLICT, MESSAGE_DUPLICATE_EMAIL, errorId,
          request.getRequestURI());
    }

    LOG.error("[{}] DBアクセスに失敗 {} {}",
        errorId, request.getMethod(), request.getRequestURI(), e);
    return buildProblem(HttpStatus.INTERNAL_SERVER_ERROR, MESSAGE_SERVER_ERROR, errorId,
        request.getRequestURI());
  }

  /**
   * 指定した型のいずれかが原因チェーンに含まれるかを判定します。
   *
   * <p><b>Spring自身も原因チェーンを辿ります。</b>
   * {@code @ExceptionHandler} の型一致は、まず例外自身の型で探し、見つからなければ
   * 原因（{@code getCause}）を再帰的に探す2段構えです。そのため
   * {@code @ExceptionHandler(DataAccessResourceFailureException.class)} を<b>単独で</b>置けば、
   * {@code MyBatisSystemException} に包まれていても一致します（実測済み。引数には原因側が渡る）。
   *
   * <p><b>それでも自分で辿っている理由。</b>
   * 原因経由の一致は「より広い型のハンドラが1つも無いこと」に依存します。
   * このクラスは {@code DataAccessException}（広い型）のハンドラを持つため、
   * 例外自身の型で先に一致してしまい、包まれた中身は見られません。
   * 狭い型のハンドラに頼る形にすると、広い型を足した時点で
   * <b>コンパイルも警告もログも出さずに効かなくなります。</b>
   * 自分で辿る形にしておけば、ハンドラ構成の変化で壊れません。詳細はADR-0019。
   *
   * <p>可変長引数にしているのは、チェーンを1周で済ませるためです。
   * 型ごとにこのメソッドを呼ぶと、同じチェーンを型の数だけ辿ることになります。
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
   * <p>判定そのものは {@link #hasCause} が行います。
   * このメソッドは「接続の問題とは何か」という定義だけを持ちます。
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
   * <p>例外のメッセージ・クラス名・スタックトレース・SQLは<b>一切含めません。</b>
   * 内部構造が漏れると攻撃の下調べに使われるためです。
   * 詳細はログ側にのみ出力し、errorId で突き合わせます。
   *
   * <p><b>4xxと5xxで共通です。</b> 以前は errorId の有無だけを理由に2つに分けていましたが、
   * 4xxにも errorId を付ける判断に変えたため（ADR-0020 Q21）差が無くなりました。
   *
   * <p>リクエストの型（{@code HttpServletRequest} / {@code WebRequest}）は呼び出し側で
   * 吸収し、ここはパスの文字列だけを受け取ります。親クラスが
   * {@code WebRequest} を渡してくる一方、自前のハンドラは
   * {@code HttpServletRequest} を受けられるため、型が揃わないためです。
   *
   * @param status 返すHTTPステータス
   * @param detail クライアントに見せる文言
   * @param errorId ログと突き合わせるための識別子
   * @param requestPath リクエストされたパス。取得できない場合は null
   * @return 組み立てたレスポンス本体
   */
  private ProblemDetail buildProblem(HttpStatusCode status, String detail, String errorId,
      String requestPath) {
    ProblemDetail problem = ProblemDetail.forStatus(status);
    problem.setTitle(HttpStatus.valueOf(status.value()).getReasonPhrase());
    problem.setDetail(detail);
    if (requestPath != null) {
      problem.setInstance(URI.create(requestPath));
    }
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

  /**
   * 受講生が見つからなかったときの文言を組み立てます。
   *
   * <p><b>IDの値を含めます</b>（ADR-0020 Q1）。含められるのは、その値が検証を
   * 通っているからです。
   *
   * <pre>
   * GET /student/{id}    パス変数に @Pattern がある（段階6で追加）
   * POST /updateStudent  ボディの {@code Student.id} に @Pattern がある
   * </pre>
   *
   * <p><b>IDが送られていない場合は含めません。</b> {@code null} という文字列を
   * 見せても情報にならず、IDを送っていないことはクライアント自身が知っています。
   *
   * <p>この分岐は暫定です。IDの省略は本来400が正しく（ADR-0020 Q6 に記録済み）、
   * ADR-0021 または ADR-0022 で400に変わった時点でこの経路は消えます。
   *
   * <p><b>GETではこの値は ProblemDetail.instance と重複しています。</b>
   * instance にはリクエストパスが入るため、{@code /student/{id}} では同じIDが2回出ます。
   * 情報が増えるのは {@code POST /updateStudent}（IDがボディ内にあり instance に出ない）
   * だけです。ADR-0022 で {@code id} をパス変数に移した時点でその経路も消えるため、
   * <b>そのときにこのメソッドと {@code MESSAGE_STUDENT_NOT_FOUND_WITH_ID} を削ります</b>
   * （ADR-0022 の変更対象に記載済み）。
   *
   * @param studentId 見つからなかった受講生ID。送られていない場合は null
   * @return クライアントに返す文言
   */
  private String studentNotFoundMessage(String studentId) {
    if (studentId == null) {
      return MESSAGE_STUDENT_NOT_FOUND;
    }
    return MESSAGE_STUDENT_NOT_FOUND_WITH_ID.formatted(studentId);
  }

  /**
   * クライアントに返す1件を選びます。
   *
   * <p>Bean Validation は違反の順序を保証しません。素のまま先頭を取ると、
   * 同じリクエストでも返るメッセージが変わりうるため、項目名で並べ替えて固定しています。
   * 業務上の優先順位（この項目を先に直してほしい）は表現できていません。
   *
   * @param bindingResult 検証結果
   * @return 返すメッセージ。メッセージが取れない場合は既定の文言
   */
  private String firstMessage(BindingResult bindingResult) {
    Optional<String> fromField = bindingResult.getFieldErrors().stream()
        .sorted(Comparator.comparing(FieldError::getField))
        .map(FieldError::getDefaultMessage)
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
   * <p>クライアントに返さない項目名と拒否された値も含めます。原因の特定に必要なためです。
   * 秘匿すべき値を扱う項目が増えた場合は、ここから除外する必要があります。
   *
   * @param bindingResult 検証結果
   * @return ログ用の文字列
   */
  private String allViolationsForLog(BindingResult bindingResult) {
    return bindingResult.getAllErrors().stream()
        .map(error -> error instanceof FieldError fieldError
            ? "%s=[%s] %s".formatted(fieldError.getField(), fieldError.getRejectedValue(),
            fieldError.getDefaultMessage())
            : "%s %s".formatted(error.getObjectName(), error.getDefaultMessage()))
        .collect(Collectors.joining(" / "));
  }

  /**
   * パス変数・クエリパラメータの違反から、クライアントに返すメッセージを1つ選びます。
   *
   * <p>ボディ用の {@link #firstMessage(BindingResult)} と同じ方針で、
   * <b>違反1件分だけ</b>返します（ADR-0017）。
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
   * <p>クライアントに返さない<b>パラメータ名と違反した値</b>も含めます。
   * 原因の特定に必要なためです。値をレスポンスに返さないのは
   * 未検証の文字列だからで、ログは内部向けなので出します（ADR-0020 Q1）。
   *
   * <p>秘匿すべき値を受けるパラメータが増えた場合は、ここから除外する必要があります。
   *
   * @param ex 発生した検証違反
   * @return 「パラメータ名=値: メッセージ」をカンマで連結した文字列
   */
  private String allViolationsForLog(HandlerMethodValidationException ex) {
    return ex.getParameterValidationResults().stream()
        .flatMap(result -> result.getResolvableErrors().stream()
            .map(error -> result.getMethodParameter().getParameterName()
                + "=" + result.getArgument()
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
}
