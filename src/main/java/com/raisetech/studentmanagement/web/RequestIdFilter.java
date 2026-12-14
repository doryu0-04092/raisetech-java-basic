package com.raisetech.studentmanagement.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * リクエストごとに識別子を採番し、MDC・レスポンスヘッダー・アクセスログに載せます（ADR-0030）。
 *
 * <p>採番した値は {@code logging.pattern.correlation} により、このリクエストの処理中に
 * 出力されるすべてのログ行の先頭に入ります。{@code GlobalExceptionHandler} は
 * MDC から読み出してレスポンスの本体にも入れます。
 *
 * <p><b>クライアントが送った {@value #HEADER_NAME} は読みません。</b>
 * 前段のプロキシが付けた値か攻撃者が付けた値かをサーバー側で区別できず、
 * 改行を混ぜた値を受け入れると偽のログ行を作られるためです（ADR-0030）。
 *
 * <p><b>{@link MDC} はスレッドローカルで、Tomcat はスレッドを使い回します。</b>
 * {@code finally} での削除を外すと、次のリクエストに前の識別子が付いたまま
 * ログが出ます。例外は出ません。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

  /** MDC に入れるキー。{@code logging.pattern.correlation} の {@code %X{requestId}} と対応する。 */
  public static final String MDC_KEY = "requestId";

  /** 採番した識別子を返すレスポンスヘッダー。 */
  public static final String HEADER_NAME = "X-Request-Id";

  private static final Logger LOG = LoggerFactory.getLogger(RequestIdFilter.class);

  private static final int NANOS_PER_MILLI = 1_000_000;

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain chain) throws ServletException, IOException {

    long startedAt = System.nanoTime();
    try {
      String requestId = newRequestId();
      MDC.put(MDC_KEY, requestId);
      // ヘッダーはレスポンスが確定する前に入れる。後から足しても送信済みなら反映されない。
      response.setHeader(HEADER_NAME, requestId);

      // ログに入れるのは getRequestURI()。パーセントエンコードされたままの生のパスのため、
      // %0A は4文字のまま残り、改行としては出力されない。
      // getServletPath() / getPathInfo() / getParameter() はデコード済みであり、
      // ここで使うとログ偽造の入口になる。差し替えてはいけない。
      LOG.info("受付 {} {}", request.getMethod(), request.getRequestURI());

      chain.doFilter(request, response);

      LOG.info("完了 {} {} -> {} ({}ms)", request.getMethod(), request.getRequestURI(),
          response.getStatus(), elapsedMillis(startedAt));
    } catch (Throwable e) {
      // 例外が外に出た時点では、まだステータスが決まっていない。
      // Tomcat はフィルターチェーンを抜けたあとに 500 を設定するため、
      // ここで response.getStatus() を読むと 200 が返る（実測）。
      // Tomcat 自身もスタックトレースを出すが、そちらは MDC の外で出るため
      // リクエストIDが付かない。ここで出し直してIDと結びつける。
      LOG.error("中断 {} {} ({}ms)", request.getMethod(), request.getRequestURI(),
          elapsedMillis(startedAt), e);
      throw e;
    } finally {
      MDC.remove(MDC_KEY);
    }
  }

  /**
   * 開始からの経過ミリ秒を返します。
   *
   * @param startedAt {@code System.nanoTime()} で取った開始時刻
   * @return 経過ミリ秒
   */
  private long elapsedMillis(long startedAt) {
    return (System.nanoTime() - startedAt) / NANOS_PER_MILLI;
  }

  /**
   * 識別子を発行します。
   *
   * <p>口頭やチャットで伝えられる長さにするため、UUIDの先頭8文字のみを使います。
   * 16進8文字は約43億通りで、約77,000件で衝突が50%の確率で1組発生します。
   * 調査は時刻とセットで行うため許容します（ADR-0030）。
   *
   * @return 8文字の識別子
   */
  private String newRequestId() {
    return UUID.randomUUID().toString().substring(0, 8);
  }
}
