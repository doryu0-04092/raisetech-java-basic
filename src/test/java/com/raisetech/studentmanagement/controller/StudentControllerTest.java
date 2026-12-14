package com.raisetech.studentmanagement.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import ch.qos.logback.classic.spi.ILoggingEvent;
import com.jayway.jsonpath.JsonPath;
import ch.qos.logback.core.read.ListAppender;
import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.domain.StudentSearchCriteria;
import com.raisetech.studentmanagement.exception.DuplicateEmailException;
import com.raisetech.studentmanagement.exception.StudentCourseNotFoundException;
import com.raisetech.studentmanagement.exception.StudentNotFoundException;
import com.raisetech.studentmanagement.model.CourseStatus;
import com.raisetech.studentmanagement.model.CourseStatusValue;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.service.StudentService;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * {@link StudentController} のテストです。
 *
 * <p><b>ここで検証するのは「配線」と「変換」だけです。</b>
 * 文言・制約の内容・サービスの中身は検証しません。それらは別のテストの担当で、
 * ここで再検証すると重複します。
 *
 * <pre>
 * 制約が正しく定義されているか   → StudentDetailCreateRequest/UpdateRequestTest
 * 正規表現が正しいか             → ValidationPatternTest
 * サービスが例外を投げるか       → StudentServiceTest
 * ここ                           → その制約が HTTP 経由で実行されるか
 *                                  投げられた例外が何番になるか
 *                                  レスポンスに出してはいけない値が出ていないか
 * </pre>
 *
 * <p><b>検証は「400が返ること」までにしてください。</b>
 * どのメッセージが返るかまで書くと、リクエストクラスのテストと二重になります。
 *
 * <p>{@code @WebMvcTest} はWeb層だけを起動します。{@code DataSource} のBeanは0個で、
 * MySQLを起動していなくても動きます。{@link StudentService} はコンテキストに存在しないため
 * {@code @MockitoBean} が必須です。
 */
@WebMvcTest(StudentController.class)
class StudentControllerTest {

  private static final String VALID_ID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
  private static final String COURSE_ID = "7f8a9b0c-1d2e-4f30-8a1b-000000000001";

  private static final String CREATE_JSON = """
      {
        "student": {
          "name": "山田太郎",
          "kanaName": "ヤマダタロウ",
          "email": "yamada@example.com",
          "nickname": "タロウ",
          "area": "東京",
          "age": 25,
          "gender": "男性",
          "remark": ""
        },
        "studentCourses": [
          { "courseName": "Javaコース" }
        ]
      }
      """;

  // ADR-0022 でボディが平坦になった。受講生IDはURLのパスで渡す。
  private static final String UPDATE_JSON = """
      {
        "name": "山田太郎",
        "kanaName": "ヤマダタロウ",
        "email": "yamada@example.com",
        "nickname": "タロウ",
        "area": "東京",
        "age": 25,
        "gender": "男性",
        "remark": ""
      }
      """;

  private static final String COURSE_CREATE_JSON = """
      { "courseName": "AWSコース" }
      """;

  private static final String STATUS_UPDATE_JSON = """
      { "status": "受講中" }
      """;

  private static final String COURSE_UPDATE_JSON = """
      { "courseName": "Javaコース" }
      """;

  @Autowired
  private MockMvc mockMvc;

  /** GlobalExceptionHandler が出したログを捕まえる。F群のテストで使う。 */
  private ListAppender<ILoggingEvent> logs;

  @BeforeEach
  void captureLogs() {
    logs = new ListAppender<>();
    logs.start();
    ((ch.qos.logback.classic.Logger) LoggerFactory
        .getLogger("com.raisetech.studentmanagement.exception.GlobalExceptionHandler"))
        .addAppender(logs);
  }

  @AfterEach
  void releaseLogs() {
    ((ch.qos.logback.classic.Logger) LoggerFactory
        .getLogger("com.raisetech.studentmanagement.exception.GlobalExceptionHandler"))
        .detachAppender(logs);
  }

  // @Captor は MockitoExtension が要る。@WebMvcTest には入っていないため手で作る。
  private final ArgumentCaptor<StudentSearchCriteria> criteriaCaptor =
      ArgumentCaptor.forClass(StudentSearchCriteria.class);

  @MockitoBean
  private StudentService service;

  private MockHttpServletResponse performUpdate() throws Exception {
    return mockMvc.perform(patch("/students/" + VALID_ID)
            .contentType(MediaType.APPLICATION_JSON).content(UPDATE_JSON))
        .andReturn().getResponse();
  }

  private MockHttpServletResponse performCourseUpdate() throws Exception {
    return mockMvc.perform(patch("/students/" + VALID_ID + "/courses/" + COURSE_ID)
            .contentType(MediaType.APPLICATION_JSON).content(COURSE_UPDATE_JSON))
        .andReturn().getResponse();
  }

  // ===== C. 情報漏れ（Issue #2 の主目的）=====
  // 漏れても例外は出ず、ログにも残らない。コメントの警告を置き換える。
  // ADR-0022 でIDがURLのパスに移ったため、instance にはIDがそのまま入る。
  // クライアント自身が送った値であり、レスポンスで新しい情報は増えない。
  // 守るべきなのは文言の方で、detail にIDを足すと「存在しないID」と
  // 「他人のID」を文言から見分けられるようになる（ADR-0015）。
  @Test
  void 存在しないコースの404の文言に受講生IDとコースIDを含めないこと() throws Exception {
    doThrow(new StudentCourseNotFoundException(COURSE_ID, VALID_ID))
        .when(service).updateStudentCourse(any());

    MockHttpServletResponse response = performCourseUpdate();
    String detail = JsonPath.read(response.getContentAsString(), "$.detail");

    assertThat(response.getStatus()).isEqualTo(404);
    // どちらが漏れているかを1回で知るため assertAll で束ねる。
    assertAll(
        () -> assertThat(detail).doesNotContain(COURSE_ID),
        () -> assertThat(detail).doesNotContain(VALID_ID));
  }

  @Test
  void メールアドレス重複の409にメールアドレスを含めないこと() throws Exception {
    doThrow(new DuplicateEmailException("yamada@example.com"))
        .when(service).updateStudent(any());

    MockHttpServletResponse response = performUpdate();

    assertThat(response.getStatus()).isEqualTo(409);
    // 送ってきた本人には自明だが、他人のアドレスの存在を問い合わせる手段になる。
    assertThat(response.getContentAsString()).doesNotContain("yamada@example.com");
  }

  @Test
  void サーバーエラーの500に内部情報を含めないこと() throws Exception {
    doThrow(new InvalidDataAccessResourceUsageException(
        "Table 'raisetech.students' doesn't exist; SQL: SELECT * FROM students"))
        .when(service).updateStudent(any());

    MockHttpServletResponse response = performUpdate();
    String body = response.getContentAsString();

    assertThat(response.getStatus()).isEqualTo(500);
    // 例外のメッセージ・クラス名・SQL・テーブル名のいずれも出してはいけない（ADR-0016）。
    // 何が漏れているかを全部知りたいので assertAll で束ねる。
    assertAll(
        () -> assertThat(body).doesNotContain("SELECT"),
        // テーブル名の漏れを見る。URLのパスに /students が入るため "students" 単体では見られない
        () -> assertThat(body).doesNotContain("FROM students"),
        () -> assertThat(body).doesNotContain("raisetech"),
        () -> assertThat(body).doesNotContain("InvalidDataAccessResourceUsageException"),
        () -> assertThat(body).doesNotContain("doesn't exist"));
  }

  @Test
  void 検証違反の400に違反した値を含めないこと() throws Exception {
    String invalidEmailJson = CREATE_JSON.replace(
        "\"yamada@example.com\"", "\"これはメールではないSECRET\"");

    MockHttpServletResponse response = mockMvc.perform(post("/students")
            .contentType(MediaType.APPLICATION_JSON).content(invalidEmailJson))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
    // 検証を通っていない値はレスポンスに入れない（ADR-0020 Q1）。値はログにだけ出す。
    assertThat(response.getContentAsString()).doesNotContain("SECRET");
  }

  // ===== B. 検証の配線 =====
  // @Valid / @Pattern を1文字消すと検証が全部死ぬが、他の79件は全部通る。
  // ここが落ちることだけがその唯一の検出手段。文言までは見ない。

  @Test
  void 登録のリクエストボディに検証が効いていること() throws Exception {
    String blankNameJson = CREATE_JSON.replace("\"山田太郎\"", "\"\"");

    MockHttpServletResponse response = mockMvc.perform(post("/students")
            .contentType(MediaType.APPLICATION_JSON).content(blankNameJson))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void 更新のリクエストボディに検証が効いていること() throws Exception {
    // 名前は @NotBlank。受講生IDはボディに無くなったのでここでは崩せない（ADR-0022）。
    String blankNameJson = UPDATE_JSON.replace("\"山田太郎\"", "\"\"");

    MockHttpServletResponse response = mockMvc.perform(patch("/students/" + VALID_ID)
            .contentType(MediaType.APPLICATION_JSON).content(blankNameJson))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void パス変数に検証が効いていること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(get("/students/これはUUIDではない"))
        .andReturn().getResponse();

    // @Pattern を外すと、未検証の文字列が404の文言に入る（StudentController の警告）。
    assertThat(response.getStatus()).isEqualTo(400);
  }

  // ===== H. 検索条件のクエリパラメータ（ADR-0033）=====

  @Test
  void クエリパラメータが検索条件に束縛されること() throws Exception {
    when(service.searchStudentList(any())).thenReturn(List.of());

    mockMvc.perform(get("/students")
        .param("name", "山田")
        .param("kanaName", "ヤマダ")
        .param("nickname", "タロウ")
        .param("email", "yamada@")
        .param("area", "東京")
        .param("ageFrom", "20")
        .param("ageTo", "29")
        .param("gender", "男性")
        .param("remark", "備考")
        .param("isDeleted", "false")
        .param("courseName", "Java")
        .param("id", VALID_ID)
        .param("studentId", VALID_ID));

    verify(service).searchStudentList(criteriaCaptor.capture());
    StudentSearchCriteria captured = criteriaCaptor.getValue();

    // 名前が合わないパラメータは黙って捨てられる。ここが落ちたら束縛が切れている
    assertAll(
        () -> assertThat(captured.getName()).isEqualTo("山田"),
        () -> assertThat(captured.getKanaName()).isEqualTo("ヤマダ"),
        () -> assertThat(captured.getNickname()).isEqualTo("タロウ"),
        () -> assertThat(captured.getEmail()).isEqualTo("yamada@"),
        () -> assertThat(captured.getArea()).isEqualTo("東京"),
        () -> assertThat(captured.getAgeFrom()).isEqualTo(20),
        () -> assertThat(captured.getAgeTo()).isEqualTo(29),
        () -> assertThat(captured.getGender()).isEqualTo("男性"),
        () -> assertThat(captured.getRemark()).isEqualTo("備考"),
        () -> assertThat(captured.getIsDeleted()).isFalse(),
        () -> assertThat(captured.getCourseName()).isEqualTo("Java"),
        () -> assertThat(captured.getId()).isEqualTo(VALID_ID),
        () -> assertThat(captured.getStudentId()).isEqualTo(VALID_ID));
  }

  // 画面の検索フォームは入力しなかった欄も空文字で送る。
  // null で渡らないと LIKE '%%' が条件に並ぶ（ADR-0033）。
  @Test
  void 空文字のパラメータがnullとして渡ること() throws Exception {
    when(service.searchStudentList(any())).thenReturn(List.of());

    mockMvc.perform(get("/students").param("name", "").param("area", "東京"));

    verify(service).searchStudentList(criteriaCaptor.capture());

    assertAll(
        () -> assertThat(criteriaCaptor.getValue().getName()).isNull(),
        () -> assertThat(criteriaCaptor.getValue().getArea()).isEqualTo("東京"));
  }

  @Test
  void 条件を指定しなくても200になること() throws Exception {
    when(service.searchStudentList(any())).thenReturn(List.of());

    MockHttpServletResponse response = mockMvc.perform(get("/students"))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(200);
  }

  @Test
  void 検索条件に検証が効いていること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(
            get("/students").param("name", "あ".repeat(101)))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void 年齢の範囲が逆なら400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(
            get("/students").param("ageFrom", "30").param("ageTo", "20"))
        .andReturn().getResponse();

    // 0件を返すと「該当者がいない」のか「条件が逆」なのか区別がつかない（ADR-0033）
    assertThat(response.getStatus()).isEqualTo(400);
  }

  // 親クラスの既定は detail に ex.getValue() を埋め込み、
  // クライアントが送った生の値をそのまま返していた（ADR-0033）。
  @ParameterizedTest(name = "{0}={1}")
  @MethodSource("typeMismatchParams")
  void 型変換エラーの400が他の4xxと同じ形になること(String key, String value) throws Exception {
    MockHttpServletResponse response = mockMvc.perform(get("/students").param(key, value))
        .andReturn().getResponse();

    String body = response.getContentAsString();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(400),
        () -> assertThat(response.getContentType()).startsWith("application/problem+json"),
        () -> assertThat(body).containsPattern("\"requestId\":\"[0-9a-f]{8}\""),
        () -> assertThat(body).contains("\"timestamp\""),
        () -> assertThat(body).contains("検索条件の値の形式が正しくありません。"));
  }

  static Stream<Arguments> typeMismatchParams() {
    return Stream.of(
        Arguments.of("ageFrom", "abc"),
        Arguments.of("ageTo", "二十五"),
        Arguments.of("isDeleted", "maybe"));
  }

  // 送った値をそのまま返すと、検証を通っていない値がレスポンスに出る（ADR-0020 Q1）。
  @Test
  void 型変換エラーの400に送った値とパラメータ名を含めないこと() throws Exception {
    String body = mockMvc.perform(get("/students").param("ageFrom", "SECRET値"))
        .andReturn().getResponse().getContentAsString();

    assertAll(
        () -> assertThat(body).doesNotContain("SECRET値"),
        () -> assertThat(body).doesNotContain("ageFrom"),
        () -> assertThat(body).doesNotContain("Failed to convert"),
        () -> assertThat(body).doesNotContain("Integer"));
  }

  // ===== D. 例外 → ステータスの変換 =====
  // 投げる側は StudentServiceTest が検証済み。ここは変換だけを見るため、
  // サービスは動かさずモックに投げさせる。

  static Stream<Arguments> exceptionToStatus() {
    return Stream.of(
        Arguments.of("受講生が見つからない", new StudentNotFoundException(VALID_ID), 404),
        Arguments.of("コースが見つからない",
            new StudentCourseNotFoundException(COURSE_ID, VALID_ID), 404),
        Arguments.of("メールアドレスの重複",
            new DuplicateEmailException("yamada@example.com"), 409),
        Arguments.of("一意制約違反がそのまま届く", new DuplicateKeyException("duplicate"), 409),
        // ADR-0019・ADR-0024。原因チェーンを掘る hasCause が効いていないと500に化ける。
        Arguments.of("一意制約違反が包まれて届く",
            new DataIntegrityViolationException("wrapped", new DuplicateKeyException("dup")), 409),
        Arguments.of("DBに接続できない",
            new DataAccessResourceFailureException("connection refused"), 503),
        Arguments.of("クエリのタイムアウト", new QueryTimeoutException("timeout"), 503),
        Arguments.of("その他のDBアクセス失敗",
            new InvalidDataAccessResourceUsageException("bad sql"), 500));
  }

  @ParameterizedTest(name = "{0} → {2}")
  @MethodSource("exceptionToStatus")
  void 例外が決められたステータスに変換されること(String description, RuntimeException exception, int expected)
      throws Exception {
    doThrow(exception).when(service).updateStudent(any());

    assertThat(performUpdate().getStatus()).isEqualTo(expected);
  }

  @Test
  void 想定外の例外はハンドラに捕まらず外に出ること() throws Exception {
    doThrow(new NullPointerException("秘密の内部メッセージ")).when(service).updateStudent(any());

    // ハンドラを置いていないため、MockMvc の外まで飛ぶ（ADR-0018）。
    // @ExceptionHandler(Exception.class) を足すと捕まるようになり、このテストが落ちる。
    // 実際の500応答はサーブレットのエラー転送が作るため、MockMvc では観測できない。
    assertThatThrownBy(this::performUpdate)
        .hasRootCauseInstanceOf(NullPointerException.class);
  }

  // ===== G. 存在しないURLと壊れたJSON（Issue #5・#2） =====

  // 親クラスの既定実装のままだと requestId も timestamp も付かず、
  // detail が "No static resource ..." という英語の既定値になる。
  // handleNoResourceFoundException のオーバーライドを外すと、ここが落ちる。
  @Test
  void 存在しないURLの404が他の4xxと同じ形になること() throws Exception {
    MockHttpServletResponse response =
        mockMvc.perform(get("/students/a/b")).andReturn().getResponse();
    String body = response.getContentAsString();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(404),
        () -> assertThat(response.getContentType()).startsWith("application/problem+json"),
        () -> assertThat(body).containsPattern("\"requestId\":\"[0-9a-f]{8}\""),
        () -> assertThat(body).contains("\"timestamp\""),
        // 内部構造の手掛かりを渡さない。既定の文言は静的リソース処理の存在を明かす。
        () -> assertThat(body).doesNotContain("static resource"),
        () -> assertThat(body).doesNotContain("No static"));
  }

  // Issue #3 で handleHttpMessageNotReadable を上書きした。起動確認では測ったが
  // テストが無く、Issue #2 の完了条件2件が未達のままだった。
  @ParameterizedTest(name = "{0}")
  @MethodSource("malformedBodies")
  void 壊れたJSONの400が他の4xxと同じ形になること(String description, String json)
      throws Exception {
    MockHttpServletResponse response = mockMvc.perform(post("/students")
            .contentType(MediaType.APPLICATION_JSON).content(json))
        .andReturn().getResponse();
    String body = response.getContentAsString();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(400),
        () -> assertThat(response.getContentType()).startsWith("application/problem+json"),
        () -> assertThat(body).containsPattern("\"requestId\":\"[0-9a-f]{8}\""),
        () -> assertThat(body).contains("\"timestamp\""),
        () -> assertThat(body).contains("\"instance\":\"/students\""));
  }

  // Jackson のメッセージには行番号・列番号とクライアントが送った本文の断片が入る。
  // レスポンスに混ぜると内部構造が漏れる（Issue #3）。
  @ParameterizedTest(name = "{0}")
  @MethodSource("malformedBodies")
  void 壊れたJSONの400にJacksonの情報を含めないこと(String description, String json)
      throws Exception {
    String body = mockMvc.perform(post("/students")
            .contentType(MediaType.APPLICATION_JSON).content(json))
        .andReturn().getResponse().getContentAsString();

    assertAll(
        () -> assertThat(body).doesNotContain("Jackson"),
        () -> assertThat(body).doesNotContain("tools.jackson"),
        () -> assertThat(body).doesNotContain("line:"),
        () -> assertThat(body).doesNotContain("column:"),
        () -> assertThat(body).doesNotContain("Unrecognized token"),
        () -> assertThat(body).doesNotContain("これはJSONではない"),
        () -> assertThat(body).doesNotContain("Source:"));
  }

  static Stream<Arguments> malformedBodies() {
    return Stream.of(
        Arguments.of("配列の閉じ括弧が無い",
            "{\"student\":{\"name\":\"x\"},\"studentCourses\":[{\"courseName\":\"Java\"}"),
        Arguments.of("JSONですらない文字列", "これはJSONではない"));
  }

  // ===== F. ログ偽造の防止 =====

  // ログは改行で1件を区切るため、値に改行が混ざると1件が2件に見える。
  // 偽のタイムスタンプ・スレッド名・リクエストIDを並べた行を作られると本物と区別できない。
  // GlobalExceptionHandler#forLog を外すと、ここが落ちる。
  @ParameterizedTest(name = "{0}")
  @MethodSource("logForgeryAttempts")
  void ログに出す値から改行が落ちること(String description, String path) throws Exception {
    logs.list.clear();

    mockMvc.perform(get(path));

    assertThat(logs.list)
        .isNotEmpty()
        .allSatisfy(event -> assertThat(event.getFormattedMessage())
            .doesNotContain("\n")
            .doesNotContain("\r"));
  }

  static Stream<Arguments> logForgeryAttempts() {
    return Stream.of(
        Arguments.of("改行をパス変数に混ぜる", "/students/x\n偽造した行"),
        Arguments.of("復帰をパス変数に混ぜる", "/students/x\r偽造した行"));
  }

  // 改行はパス変数だけでなくリクエストボディからも届く。
  // ボディ側の forLog を外しても落ちるのは長さのテストだけで、改行は素通りしていた。
  // 検証を通らなかった値はログに出るため、@Size を超える長さと改行を同時に送る。
  @Test
  void ボディで送られた改行もログから落ちること() throws Exception {
    logs.list.clear();

    mockMvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON)
        .content("""
            {"student":{"name":"ナ マエ","kanaName":"カナ ナマエ",
             "email":"a@example.com","area":"東京","age":30,
             "gender":"男性\\n2026-12-14 WARN 99999 --- [deadbeef] 偽造した行"},
             "studentCourses":[{"courseName":"Javaコース",
             "startDate":"2026-01-01","endDate":"2026-06-30"}]}"""));

    assertThat(logs.list)
        .isNotEmpty()
        .allSatisfy(event -> assertThat(event.getFormattedMessage())
            .doesNotContain("\n")
            .doesNotContain("\r"));
  }

  @Test
  void 長すぎる値がログで切られること() throws Exception {
    logs.list.clear();
    String longName = "あ".repeat(5000);

    mockMvc.perform(post("/students").contentType(MediaType.APPLICATION_JSON)
        .content("""
            {"student":{"name":"%s","kanaName":"カナ ナマエ",
             "email":"a@example.com","area":"東京","age":30,"gender":"男性"},
             "studentCourses":[{"courseName":"Javaコース",
             "startDate":"2026-01-01","endDate":"2026-06-30"}]}"""
            .formatted(longName)));

    assertThat(logs.list)
        .isNotEmpty()
        .allSatisfy(event -> assertThat(event.getFormattedMessage()).hasSizeLessThan(1000));
  }

  // 型変換に失敗した値は、クエリパラメータからも改行付きで届く。
  // 拒否された値は forLog を通るが、Spring の既定メッセージには同じ値が生のまま入る。
  // 既定メッセージを messageOf に通さないと、同じ行の後半だけ改行が素通りする。
  @Test
  void クエリパラメータで送られた改行もログから落ちること() throws Exception {
    logs.list.clear();

    mockMvc.perform(get("/students")
        .param("isDeleted", "yes\n2026-12-14 WARN 99999 --- [deadbeef] 偽造した行\r\tX"));

    assertThat(logs.list)
        .isNotEmpty()
        .allSatisfy(event -> assertThat(event.getFormattedMessage())
            .doesNotContain("\n")
            .doesNotContain("\r"));
  }

  // ageFrom は数値のため @Size が効かず、長さを縛るのは forLog の200文字打ち切りだけ。
  // 既定メッセージには打ち切り前の値が丸ごと入るため、通さないと行長の上限が無くなる。
  @Test
  void クエリパラメータの長すぎる値がログで切られること() throws Exception {
    logs.list.clear();

    mockMvc.perform(get("/students").param("ageFrom", "9".repeat(3000)));

    assertThat(logs.list)
        .isNotEmpty()
        .allSatisfy(event -> assertThat(event.getFormattedMessage()).hasSizeLessThan(1000));
  }

  // ===== E. レスポンスの形式 =====

  @Test
  void エラー応答がProblemDetailの形になっていること() throws Exception {
    doThrow(new StudentNotFoundException(VALID_ID)).when(service).updateStudent(any());

    MockHttpServletResponse response = performUpdate();
    String body = response.getContentAsString();

    assertAll(
        () -> assertThat(response.getContentType()).startsWith("application/problem+json"),
        () -> assertThat(body).contains("\"status\":404"),
        () -> assertThat(body).contains("\"title\":\"Not Found\""),
        () -> assertThat(body).contains("\"instance\":\"/students/" + VALID_ID + "\""),
        () -> assertThat(body).containsPattern("\"requestId\":\"[0-9a-f]{8}\""),
        () -> assertThat(body).contains("\"timestamp\""),
        // ヘッダーとボディが同じ値を指すこと（ADR-0030）。ずれると調査でログに辿り着けない。
        () -> assertThat(body)
            .contains("\"requestId\":\"" + response.getHeader("X-Request-Id") + "\""));
  }

  // レスポンスに出す項目を増やしたら、ここで必ず止まる。
  // 項目が増えても画面は正常、97件のテストも通り、ログにも残らない。
  // 生のJSONを目で見る以外に検出手段が無いため、個数で縛る（ADR-0020 Q1 の機械化）。
  //
  // 改名は検出しない（個数が変わらない）。改名はクライアント側で画面が空になるので
  // そちらで見える。ここが守るのは「増減させるときに意図を確認する段階を挟むこと」。
  @Test
  void 応答のJSONに項目が増減していないこと() throws Exception {
    StudentDetail detail = new StudentDetail();
    detail.setStudent(new Student());
    detail.setStudentCourses(List.of(new StudentCourse()));
    detail.setCourseStatuses(List.of(new CourseStatus()));
    when(service.searchStudentList(any())).thenReturn(List.of(detail));

    // null の項目もキーとして出るため、空のオブジェクトで数えられる。
    mockMvc.perform(get("/students"))
        .andExpectAll(
            jsonPath("$[0].length()").value(3),
            jsonPath("$[0].student.length()").value(10),
            jsonPath("$[0].studentCourses[0].length()").value(5),
            jsonPath("$[0].courseStatuses[0].length()").value(4));
  }

  // ===== A. URL とHTTPメソッドの配線 =====
  // 壊れると起動すればすぐ分かるため優先度は低いが、1メソッドで足りる。

  // 期待するステータスも並べる。POST は201、それ以外は200（ADR-0037）。
  static Stream<Arguments> endpoints() {
    return Stream.of(
        Arguments.of("GET /students", get("/students"), 200),
        Arguments.of("GET /students/{id}", get("/students/" + VALID_ID), 200),
        Arguments.of("POST /students", post("/students")
            .contentType(MediaType.APPLICATION_JSON).content(CREATE_JSON), 201),
        Arguments.of("PATCH /students/{id}", patch("/students/" + VALID_ID)
            .contentType(MediaType.APPLICATION_JSON).content(UPDATE_JSON), 200),
        Arguments.of("POST /students/{id}/courses",
            post("/students/" + VALID_ID + "/courses")
                .contentType(MediaType.APPLICATION_JSON).content(COURSE_CREATE_JSON), 201),
        Arguments.of("PATCH /students/{id}/courses/{courseId}/status",
            patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
                .contentType(MediaType.APPLICATION_JSON).content(STATUS_UPDATE_JSON), 200),
        Arguments.of("PATCH /students/{id}/courses/{courseId}",
            patch("/students/" + VALID_ID + "/courses/" + COURSE_ID)
                .contentType(MediaType.APPLICATION_JSON).content(COURSE_UPDATE_JSON), 200));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("endpoints")
  void エンドポイント7つが配線されていること(String description,
      MockHttpServletRequestBuilder request, int expected)
      throws Exception {
    StudentDetail emptyDetail = new StudentDetail();
    emptyDetail.setStudent(new Student());
    emptyDetail.setStudentCourses(List.of());
    when(service.searchStudentList(any())).thenReturn(List.of());
    when(service.searchStudent(anyString())).thenReturn(emptyDetail);
    when(service.registerStudent(any())).thenReturn(emptyDetail);
    when(service.addStudentCourse(anyString(), any())).thenReturn(new StudentCourse());

    assertThat(mockMvc.perform(request).andReturn().getResponse().getStatus())
        .isEqualTo(expected);
  }

  @Test
  void 一覧検索がJSONで返ること() throws Exception {
    when(service.searchStudentList(any())).thenReturn(List.of());

    MockHttpServletResponse response = mockMvc.perform(get("/students"))
        .andReturn().getResponse();

    assertThat(response.getContentType()).startsWith("application/json");
  }

  // ===== G. コースの追加（Issue #18）=====

  @Test
  void コース追加でパスのIDとボディのコース名がサービスに渡ること() throws Exception {
    ArgumentCaptor<String> idCaptor = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<StudentCourse> courseCaptor = ArgumentCaptor.forClass(StudentCourse.class);
    when(service.addStudentCourse(anyString(), any())).thenReturn(new StudentCourse());

    mockMvc.perform(post("/students/" + VALID_ID + "/courses")
        .contentType(MediaType.APPLICATION_JSON).content(COURSE_CREATE_JSON));

    verify(service).addStudentCourse(idCaptor.capture(), courseCaptor.capture());
    assertAll(
        () -> assertThat(idCaptor.getValue()).isEqualTo(VALID_ID),
        () -> assertThat(courseCaptor.getValue().getCourseName()).isEqualTo("AWSコース"));
  }

  // サーバーが決める4項目はリクエストクラスにフィールドが無いため、
  // 送られても値の入る場所がない。400ではなく201で無視される（ADR-0021）。
  @Test
  void コース追加でサーバーが決める項目を送っても無視されること() throws Exception {
    ArgumentCaptor<StudentCourse> courseCaptor = ArgumentCaptor.forClass(StudentCourse.class);
    when(service.addStudentCourse(anyString(), any())).thenReturn(new StudentCourse());

    MockHttpServletResponse response = mockMvc.perform(post("/students/" + VALID_ID + "/courses")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {
                  "courseName": "AWSコース",
                  "id": "11111111-1111-1111-1111-111111111111",
                  "studentId": "22222222-2222-2222-2222-222222222222",
                  "startDate": "2000-01-01",
                  "endDate": "2099-12-31"
                }
                """))
        .andReturn().getResponse();

    verify(service).addStudentCourse(anyString(), courseCaptor.capture());
    StudentCourse passed = courseCaptor.getValue();
    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(201),
        () -> assertThat(passed.getId()).isNull(),
        () -> assertThat(passed.getStudentId()).isNull(),
        () -> assertThat(passed.getStartDate()).isNull(),
        () -> assertThat(passed.getEndDate()).isNull());
  }

  @Test
  void コース追加でコース名が空なら400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(post("/students/" + VALID_ID + "/courses")
            .contentType(MediaType.APPLICATION_JSON).content("""
                { "courseName": "" }
                """))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void コース追加でIDの形式が不正なら400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(post("/students/not-a-uuid/courses")
            .contentType(MediaType.APPLICATION_JSON).content(COURSE_CREATE_JSON))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void コース追加で受講生がいなければ404になること() throws Exception {
    when(service.addStudentCourse(anyString(), any()))
        .thenThrow(new StudentNotFoundException(VALID_ID));

    MockHttpServletResponse response = mockMvc.perform(post("/students/" + VALID_ID + "/courses")
            .contentType(MediaType.APPLICATION_JSON).content(COURSE_CREATE_JSON))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(404);
  }

  // ===== H. 受講状態の更新（Issue #19）=====

  @Test
  void 状態更新でパスの2つのIDと状態がサービスに渡ること() throws Exception {
    ArgumentCaptor<String> idCaptor = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<String> courseIdCaptor = ArgumentCaptor.forClass(String.class);
    ArgumentCaptor<CourseStatusValue> statusCaptor =
        ArgumentCaptor.forClass(CourseStatusValue.class);

    mockMvc.perform(patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
        .contentType(MediaType.APPLICATION_JSON).content(STATUS_UPDATE_JSON));

    verify(service).updateCourseStatus(idCaptor.capture(), courseIdCaptor.capture(),
        statusCaptor.capture());
    assertAll(
        () -> assertThat(idCaptor.getValue()).isEqualTo(VALID_ID),
        () -> assertThat(courseIdCaptor.getValue()).isEqualTo(COURSE_ID),
        () -> assertThat(statusCaptor.getValue()).isEqualTo(CourseStatusValue.受講中));
  }

  // 4つの状態すべてが届くこと。1つだけ試すと、列挙の値を増減させても気づけない。
  @ParameterizedTest
  @ValueSource(strings = {"仮登録", "本登録", "受講中", "受講終了"})
  void 状態更新で4つの状態すべてが通ること(String status) throws Exception {
    MockHttpServletResponse response = mockMvc.perform(
            patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"status\": \"" + status + "\" }"))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(200);
  }

  @Test
  void 状態更新で4つ以外の値なら400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(
            patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    { "status": "でたらめ" }
                    """))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  // 送られた値をそのまま返さないこと。Jackson の既定の変換に任せると、
  // 例外メッセージに受け取った値と取りうる値の一覧がそのまま入る（ADR-0020 Q1）。
  @Test
  void 状態更新の400の文言に送られた値を含めないこと() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(
            patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
                .contentType(MediaType.APPLICATION_JSON).content("""
                    { "status": "SECRET値" }
                    """))
        .andReturn().getResponse();
    String body = response.getContentAsString();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(400),
        () -> assertThat(body).doesNotContain("SECRET値"),
        // 取りうる値の一覧も出さない。列挙の中身を外に教えない。
        () -> assertThat(body).doesNotContain("仮登録"));
  }

  // 不正な状態値はログには出てよいが、forLog を通っていなければ改行で行を偽造できる。
  @Test
  void 状態更新で送られた改行がログから落ちること() throws Exception {
    logs.list.clear();

    mockMvc.perform(patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{ \"status\": \"X\\n2026-12-15 WARN 99999 --- [deadbeef] 偽造した行\\r\\tY\" }"));

    assertThat(logs.list).isNotEmpty()
        .allSatisfy(event -> assertThat(event.getFormattedMessage())
            .doesNotContain("\n").doesNotContain("\r"));
  }

  @Test
  void 状態更新で状態を省略したら400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(
            patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
                .contentType(MediaType.APPLICATION_JSON).content("{ }"))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void 状態更新でコースIDの形式が不正なら400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(
            patch("/students/" + VALID_ID + "/courses/not-a-uuid/status")
                .contentType(MediaType.APPLICATION_JSON).content(STATUS_UPDATE_JSON))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void 状態更新でコースが見つからなければ404になり文言にIDを含めないこと() throws Exception {
    doThrow(new StudentCourseNotFoundException(COURSE_ID, VALID_ID))
        .when(service).updateCourseStatus(anyString(), anyString(), any());

    MockHttpServletResponse response = mockMvc.perform(
            patch("/students/" + VALID_ID + "/courses/" + COURSE_ID + "/status")
                .contentType(MediaType.APPLICATION_JSON).content(STATUS_UPDATE_JSON))
        .andReturn().getResponse();
    String detail = JsonPath.read(response.getContentAsString(), "$.detail");

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(404),
        () -> assertThat(detail).doesNotContain(COURSE_ID),
        () -> assertThat(detail).doesNotContain(VALID_ID));
  }

  // ===== I. 受講状態での絞り込み（Issue #20）=====

  @Test
  void 検索条件の受講状態がサービスに渡ること() throws Exception {
    when(service.searchStudentList(any())).thenReturn(List.of());

    mockMvc.perform(get("/students").param("status", "受講中"));

    verify(service).searchStudentList(criteriaCaptor.capture());
    assertThat(criteriaCaptor.getValue().getStatus()).isEqualTo(CourseStatusValue.受講中);
  }

  // 空文字は「指定無し」。画面の検索フォームは入力しなかった欄も空文字で送る。
  // 文字列の項目は toCriteria が null に直すが、enum は Spring が変換の時点で null にする。
  @Test
  void 検索条件の受講状態が空文字なら指定無しになること() throws Exception {
    when(service.searchStudentList(any())).thenReturn(List.of());

    mockMvc.perform(get("/students").param("status", ""));

    verify(service).searchStudentList(criteriaCaptor.capture());
    assertThat(criteriaCaptor.getValue().getStatus()).isNull();
  }

  @Test
  void 検索条件の受講状態が4つ以外なら400になり値を返さないこと() throws Exception {
    MockHttpServletResponse response =
        mockMvc.perform(get("/students").param("status", "SECRET値"))
            .andReturn().getResponse();
    String body = response.getContentAsString();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(400),
        () -> assertThat(body).doesNotContain("SECRET値"),
        () -> assertThat(body).doesNotContain("仮登録"));
  }

  @Test
  void 検索条件の受講状態に送られた改行がログから落ちること() throws Exception {
    logs.list.clear();

    mockMvc.perform(get("/students")
        .param("status", "X\n2026-12-15 WARN 99999 --- [deadbeef] 偽造した行\r\tY"));

    assertThat(logs.list).isNotEmpty()
        .allSatisfy(event -> assertThat(event.getFormattedMessage())
            .doesNotContain("\n").doesNotContain("\r"));
  }

  // ===== J. コース配列の要素が null =====
  //
  // [null] は要素が1つあるため @NotEmpty を通る。@Valid も null の要素には
  // 検査する制約が無く素通りする。要素側の @NotNull が無いと、違反0件のまま
  // toStudentDetail に届き、NullPointerException で 500 になっていた。

  @Test
  void コース配列の要素がnullなら400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(post("/students")
            .contentType(MediaType.APPLICATION_JSON).content("""
                {
                  "student": {
                    "name": "山田太郎",
                    "kanaName": "ヤマダタロウ",
                    "email": "yamada@example.com"
                  },
                  "studentCourses": [null]
                }
                """))
        .andReturn().getResponse();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(400),
        // サービスまで到達していないこと。到達すれば500になる。
        () -> verify(service, never()).registerStudent(any()));
  }

  @Test
  void コース配列に正しい要素とnullが混ざる場合も400になること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(post("/students")
            .contentType(MediaType.APPLICATION_JSON).content("""
                {
                  "student": {
                    "name": "山田太郎",
                    "kanaName": "ヤマダタロウ",
                    "email": "yamada@example.com"
                  },
                  "studentCourses": [{ "courseName": "Javaコース" }, null]
                }
                """))
        .andReturn().getResponse();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(400),
        () -> verify(service, never()).registerStudent(any()));
  }

  // ===== K. 201 と Location（ADR-0037）=====
  //
  // Location が指すのは受講生詳細のURL。コース追加でも同じ場所を指す。
  // コース1件を単体で返すGETが無いため、作ったコース自身のURLは書けない。

  @Test
  void 登録が201を返しLocationに受講生詳細のURLが入ること() throws Exception {
    Student registered = new Student();
    registered.setId(VALID_ID);
    StudentDetail detail = new StudentDetail();
    detail.setStudent(registered);
    detail.setStudentCourses(List.of());
    when(service.registerStudent(any())).thenReturn(detail);

    MockHttpServletResponse response = mockMvc.perform(post("/students")
            .contentType(MediaType.APPLICATION_JSON).content(CREATE_JSON))
        .andReturn().getResponse();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(201),
        () -> assertThat(response.getHeader("Location")).isEqualTo("/students/" + VALID_ID));
  }

  @Test
  void コース追加が201を返しLocationに受講生詳細のURLが入ること() throws Exception {
    StudentCourse registered = new StudentCourse();
    registered.setStudentId(VALID_ID);
    when(service.addStudentCourse(anyString(), any())).thenReturn(registered);

    MockHttpServletResponse response = mockMvc.perform(
            post("/students/" + VALID_ID + "/courses")
                .contentType(MediaType.APPLICATION_JSON).content(COURSE_CREATE_JSON))
        .andReturn().getResponse();

    assertAll(
        () -> assertThat(response.getStatus()).isEqualTo(201),
        () -> assertThat(response.getHeader("Location")).isEqualTo("/students/" + VALID_ID));
  }

  // パス変数をそのまま使っていると、ここが通らない。
  // 実際に紐付いた受講生のIDを返すことを固定する。
  @Test
  void コース追加のLocationはサービスが返した受講生IDを使うこと() throws Exception {
    String linkedId = "99999999-9999-4999-8999-999999999999";
    StudentCourse registered = new StudentCourse();
    registered.setStudentId(linkedId);
    when(service.addStudentCourse(anyString(), any())).thenReturn(registered);

    MockHttpServletResponse response = mockMvc.perform(
            post("/students/" + VALID_ID + "/courses")
                .contentType(MediaType.APPLICATION_JSON).content(COURSE_CREATE_JSON))
        .andReturn().getResponse();

    assertThat(response.getHeader("Location")).isEqualTo("/students/" + linkedId);
  }
}
