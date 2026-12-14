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

    MDC.put(MDC_KEY, newRequestId());
    // ヘッダーはレスポンスが確定する前に入れる。後から足しても送信済みなら反映されない。
    response.setHeader(HEADER_NAME, MDC.get(MDC_KEY));

    long startedAt = System.nanoTime();
    LOG.info("受付 {} {}", request.getMethod(), request.getRequestURI());
    try {
      chain.doFilter(request, response);
    } finally {
      LOG.info("完了 {} {} -> {} ({}ms)", request.getMethod(), request.getRequestURI(),
          response.getStatus(), (System.nanoTime() - startedAt) / NANOS_PER_MILLI);
      MDC.remove(MDC_KEY);
    }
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
