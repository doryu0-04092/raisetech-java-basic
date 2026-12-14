package com.raisetech.studentmanagement.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * {@link RequestIdFilter} のテストです。
 *
 * <p>Spring のコンテキストを起動しません。Filter を直接呼びます。
 *
 * <p><b>本命は「処理が終わると MDC から消える」2件です。</b>
 * Tomcat はスレッドを使い回すため、消し忘れると次のリクエストに前の識別子が付いたまま
 * ログが出ます。例外は出ず、ログだけが嘘をつきます（ADR-0030）。
 */
class RequestIdFilterTest {

  private final RequestIdFilter sut = new RequestIdFilter();

  private MockHttpServletRequest request;
  private MockHttpServletResponse response;
  private ListAppender<ILoggingEvent> logs;

  @BeforeEach
  void setUp() {
    request = new MockHttpServletRequest("GET", "/studentList");
    response = new MockHttpServletResponse();

    logs = new ListAppender<>();
    logs.start();
    ((ch.qos.logback.classic.Logger) LoggerFactory.getLogger(RequestIdFilter.class))
        .addAppender(logs);
  }

  @AfterEach
  void tearDown() {
    ((ch.qos.logback.classic.Logger) LoggerFactory.getLogger(RequestIdFilter.class))
        .detachAppender(logs);
    // テスト自身が MDC を汚さないようにする。本番の削除漏れを隠さないよう、検証の後で消す。
    MDC.clear();
  }

  /** 何もせず通すだけのチェーン。 */
  private static final FilterChain PASS_THROUGH = (req, res) -> {
  };

  // ===== 採番とヘッダー =====

  @Test
  void レスポンスヘッダーに8文字の識別子が付くこと() throws Exception {
    sut.doFilter(request, response, PASS_THROUGH);

    assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).matches("[0-9a-f]{8}");
  }

  @Test
  void リクエストごとに別の識別子が振られること() throws Exception {
    sut.doFilter(request, response, PASS_THROUGH);
    String first = response.getHeader(RequestIdFilter.HEADER_NAME);

    MockHttpServletResponse second = new MockHttpServletResponse();
    sut.doFilter(new MockHttpServletRequest("GET", "/studentList"), second, PASS_THROUGH);

    assertThat(second.getHeader(RequestIdFilter.HEADER_NAME)).isNotEqualTo(first);
  }

  @Test
  void ヘッダーとMDCが同じ値を指すこと() throws Exception {
    List<String> seenInChain = new ArrayList<>();
    sut.doFilter(request, response, (req, res) -> seenInChain.add(MDC.get(RequestIdFilter.MDC_KEY)));

    assertThat(seenInChain).containsExactly(response.getHeader(RequestIdFilter.HEADER_NAME));
  }

  @Test
  void クライアントが送った識別子を使わないこと() throws Exception {
    // 改行を混ぜた値を引き継ぐと偽のログ行を作れる（ログインジェクション。ADR-0030）。
    request.addHeader(RequestIdFilter.HEADER_NAME, "aaa\n偽のログ行");

    sut.doFilter(request, response, PASS_THROUGH);

    assertAll(
        () -> assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).matches("[0-9a-f]{8}"),
        () -> assertThat(response.getHeader(RequestIdFilter.HEADER_NAME)).doesNotContain("aaa"));
  }

  // ===== MDC の後始末（本命） =====

  @Test
  void 処理が終わるとMDCから識別子が消えること() throws Exception {
    sut.doFilter(request, response, PASS_THROUGH);

    assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
  }

  @Test
  void 例外が飛んでもMDCから識別子が消えること() {
    FilterChain throwing = (req, res) -> {
      throw new ServletException("処理中の例外");
    };

    assertThatThrownBy(() -> sut.doFilter(request, response, throwing))
        .isInstanceOf(ServletException.class);
    assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
  }

  // ===== アクセスログ（ADR-0030 決定2） =====

  @Test
  void 入口と出口でログが1行ずつ出ること() throws Exception {
    sut.doFilter(request, response, PASS_THROUGH);

    assertAll(
        () -> assertThat(logs.list).hasSize(2),
        () -> assertThat(logs.list).allMatch(e -> e.getLevel() == Level.INFO),
        () -> assertThat(logs.list.get(0).getFormattedMessage()).isEqualTo("受付 GET /studentList"),
        () -> assertThat(logs.list.get(1).getFormattedMessage())
            .startsWith("完了 GET /studentList -> 200 ("));
  }

  @Test
  void 例外が飛んだら中断としてERRORで記録されること() {
    FilterChain throwing = (req, res) -> {
      throw new IOException("処理中の例外");
    };

    assertThatThrownBy(() -> sut.doFilter(request, response, throwing))
        .isInstanceOf(IOException.class);
    assertAll(
        () -> assertThat(logs.list).hasSize(2),
        () -> assertThat(logs.list.get(1).getLevel()).isEqualTo(Level.ERROR),
        () -> assertThat(logs.list.get(1).getFormattedMessage())
            .startsWith("中断 GET /studentList ("),
        // 例外の情報はログにだけ出す。スタックトレースを添えないとIDと結びつかない。
        () -> assertThat(logs.list.get(1).getThrowableProxy()).isNotNull());
  }

  // 例外が外に出た時点ではステータスが未確定で、response.getStatus() は 200 を返す。
  // 完了行を出すと「落ちたリクエストが成功に見える」状態になる（実測で確認済み）。
  @Test
  void 例外が飛んだときに完了行を出さないこと() {
    FilterChain throwing = (req, res) -> {
      throw new IllegalStateException("想定外");
    };

    assertThatThrownBy(() -> sut.doFilter(request, response, throwing))
        .isInstanceOf(IllegalStateException.class);
    assertThat(logs.list).noneMatch(e -> e.getFormattedMessage().startsWith("完了"));
  }

  @Test
  void ログにリクエストIDが乗ること() throws Exception {
    sut.doFilter(request, response, PASS_THROUGH);

    // 書式に載せるのは logging.pattern.correlation の仕事。
    // ここで確認するのは、ログを出した時点で MDC に値が入っていたことだけ。
    assertThat(logs.list)
        .allMatch(e -> response.getHeader(RequestIdFilter.HEADER_NAME)
            .equals(e.getMDCPropertyMap().get(RequestIdFilter.MDC_KEY)));
  }
}
