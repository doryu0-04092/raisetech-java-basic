package com.raisetech.studentmanagement.web;

import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * 無視した未知項目を、レスポンスヘッダーとログに出します（ADR-0020 Q22）。
 *
 * <pre>
 * HTTP/1.1 200 OK
 * X-Ignored-Fields: nickName
 * </pre>
 *
 * <h2>本文は一切変えない</h2>
 *
 * <p>{@code updateStudent} の戻り値が {@code ResponseEntity<String>} であり、
 * 本文が文字列なので警告を入れる場所がありません。
 * 本文に入れる案は戻り値の型変更を伴い、成功時のレスポンス形式が変わります（契約変更）。
 *
 * <h2>なぜ独自ヘッダーなのか</h2>
 *
 * <p>HTTPの {@code Warning} ヘッダーは RFC 9111 で廃止され、代わりの標準がありません。
 * そのため {@code X-} 接頭辞を付けた独自定義にしています。
 *
 * <h2>なぜ ResponseBodyAdvice なのか</h2>
 *
 * <p>ヘッダーは本文を書き出す前に設定しなければなりません。
 *
 * <pre>
 * HandlerInterceptor.postHandle   本文の書き出しより後に動く → 手遅れ
 * ResponseBodyAdvice              本文の書き出し直前に動く   → 間に合う
 * </pre>
 *
 * <p>{@code @RestController} は、コントローラーのメソッドが返った時点で
 * 本文を書き出します。{@code postHandle} はその後なので、
 * レスポンスが確定済みでヘッダーを追加できません。
 *
 * <h2>項目名は検査してから入れる</h2>
 *
 * <p>項目名はクライアントが送った文字列です。改行を含む名前をそのままヘッダーに入れると、
 * ヘッダーを偽造できます（HTTPレスポンス分割）。
 * {@link #SAFE_NAME} を通ったものだけをヘッダーに入れます。
 *
 * <p>段階6で決めた「検証を通った値だけをレスポンスに入れる」をヘッダーにも適用しています。
 */
@ControllerAdvice
public class IgnoredFieldsResponseAdvice implements ResponseBodyAdvice<Object> {

  private static final Logger LOG = LoggerFactory.getLogger(IgnoredFieldsResponseAdvice.class);

  static final String HEADER = "X-Ignored-Fields";

  /**
   * ヘッダーに入れてよい項目名の形です。
   *
   * <p>JSONのキーには任意の文字が使えますが、ここを通すのは英数字と下線だけにしています。
   * 実際のフィールド名はこの範囲に収まるため、通らない名前は
   * 「そもそもフィールド名のつもりで送っていない」と判断できます。
   *
   * <p>繰り返しが入れ子になっていないため、ReDoS にはなりません。
   */
  private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9_]{1,64}$");

  @Override
  public boolean supports(MethodParameter returnType,
      Class<? extends HttpMessageConverter<?>> converterType) {
    // すべてのレスポンスで判定する。未知項目があったリクエストは
    // 検証エラーで4xxになることもあり、その場合もヘッダーを付けたいため。
    return true;
  }

  @Override
  public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
      Class<? extends HttpMessageConverter<?>> converterType,
      ServerHttpRequest request, ServerHttpResponse response) {

    List<String> names = UnknownPropertyRecorder.drain();

    if (names.isEmpty()) {
      return body;
    }

    List<String> safeNames = names.stream().filter(name -> SAFE_NAME.matcher(name).matches())
        .toList();
    int rejectedCount = names.size() - safeNames.size();

    if (!safeNames.isEmpty()) {
      response.getHeaders().add(HEADER, String.join(", ", safeNames));
    }

    // WARN にしている理由は、送った側が直さないと何度送っても同じになるため（ADR-0020）。
    // 200を返していても、クライアントの意図は果たされていない。
    LOG.warn("未知の項目を無視しました {} {}: {}{}",
        request.getMethod(), request.getURI().getPath(), safeNames,
        rejectedCount > 0 ? "（項目名の形式が不正なもの " + rejectedCount + "件は除外）" : "");

    // 本文は変えずにそのまま返す。
    return body;
  }
}
