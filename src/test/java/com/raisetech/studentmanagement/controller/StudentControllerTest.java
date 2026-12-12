package com.raisetech.studentmanagement.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.exception.DuplicateEmailException;
import com.raisetech.studentmanagement.exception.StudentCourseNotFoundException;
import com.raisetech.studentmanagement.exception.StudentNotFoundException;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.service.StudentService;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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

  private static final String 正しいID = "3f2504e0-4f89-41d3-9a0c-0305e82c3301";
  private static final String コースID = "7f8a9b0c-1d2e-4f30-8a1b-000000000001";

  private static final String 登録用JSON = """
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

  private static final String 更新用JSON = """
      {
        "student": {
          "id": "3f2504e0-4f89-41d3-9a0c-0305e82c3301",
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
          { "id": "7f8a9b0c-1d2e-4f30-8a1b-000000000001", "courseName": "Javaコース" }
        ]
      }
      """;

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private StudentService service;

  private MockHttpServletResponse 更新を実行する() throws Exception {
    return mockMvc.perform(post("/updateStudent")
            .contentType(MediaType.APPLICATION_JSON).content(更新用JSON))
        .andReturn().getResponse();
  }

  // ===== C. 情報漏れ（Issue #2 の主目的）=====
  // 漏れても例外は出ず、ログにも残らない。コメントの警告を置き換える。

  @Test
  void 存在しないコースの404に受講生IDとコースIDを含めないこと() throws Exception {
    doThrow(new StudentCourseNotFoundException(コースID, 正しいID))
        .when(service).updateStudent(any());

    MockHttpServletResponse response = 更新を実行する();
    String body = response.getContentAsString();

    assertThat(response.getStatus()).isEqualTo(404);
    // 含めると「存在しないID」と「他人のID」をクライアント側で見分けられる。
    // 認証が無いため、UUIDの推測困難性が認可の代わりをしている（ADR-0015）。
    assertThat(body).doesNotContain(コースID);
    assertThat(body).doesNotContain(正しいID);
  }

  @Test
  void メールアドレス重複の409にメールアドレスを含めないこと() throws Exception {
    doThrow(new DuplicateEmailException("yamada@example.com"))
        .when(service).updateStudent(any());

    MockHttpServletResponse response = 更新を実行する();

    assertThat(response.getStatus()).isEqualTo(409);
    // 送ってきた本人には自明だが、他人のアドレスの存在を問い合わせる手段になる。
    assertThat(response.getContentAsString()).doesNotContain("yamada@example.com");
  }

  @Test
  void サーバーエラーの500に内部情報を含めないこと() throws Exception {
    doThrow(new InvalidDataAccessResourceUsageException(
        "Table 'raisetech.students' doesn't exist; SQL: SELECT * FROM students"))
        .when(service).updateStudent(any());

    MockHttpServletResponse response = 更新を実行する();
    String body = response.getContentAsString();

    assertThat(response.getStatus()).isEqualTo(500);
    // 例外のメッセージ・クラス名・SQL・テーブル名のいずれも出してはいけない（ADR-0016）。
    assertThat(body).doesNotContain("SELECT");
    assertThat(body).doesNotContain("students");
    assertThat(body).doesNotContain("raisetech");
    assertThat(body).doesNotContain("InvalidDataAccessResourceUsageException");
    assertThat(body).doesNotContain("doesn't exist");
  }

  @Test
  void 検証違反の400に違反した値を含めないこと() throws Exception {
    String 不正なメールのJSON = 登録用JSON.replace(
        "\"yamada@example.com\"", "\"これはメールではないSECRET\"");

    MockHttpServletResponse response = mockMvc.perform(post("/registerStudent")
            .contentType(MediaType.APPLICATION_JSON).content(不正なメールのJSON))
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
    String 名前が空のJSON = 登録用JSON.replace("\"山田太郎\"", "\"\"");

    MockHttpServletResponse response = mockMvc.perform(post("/registerStudent")
            .contentType(MediaType.APPLICATION_JSON).content(名前が空のJSON))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void 更新のリクエストボディに検証が効いていること() throws Exception {
    String IDが無いJSON = 更新用JSON.replace(
        "\"id\": \"3f2504e0-4f89-41d3-9a0c-0305e82c3301\",", "");

    MockHttpServletResponse response = mockMvc.perform(post("/updateStudent")
            .contentType(MediaType.APPLICATION_JSON).content(IDが無いJSON))
        .andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(400);
  }

  @Test
  void パス変数に検証が効いていること() throws Exception {
    MockHttpServletResponse response = mockMvc.perform(get("/student/これはUUIDではない"))
        .andReturn().getResponse();

    // @Pattern を外すと、未検証の文字列が404の文言に入る（StudentController の警告）。
    assertThat(response.getStatus()).isEqualTo(400);
  }

  // ===== D. 例外 → ステータスの変換 =====
  // 投げる側は StudentServiceTest が検証済み。ここは変換だけを見るため、
  // サービスは動かさずモックに投げさせる。

  static Stream<Arguments> 例外とステータスの対応() {
    return Stream.of(
        Arguments.of("受講生が見つからない", new StudentNotFoundException(正しいID), 404),
        Arguments.of("コースが見つからない",
            new StudentCourseNotFoundException(コースID, 正しいID), 404),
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
  @MethodSource("例外とステータスの対応")
  void 例外が決められたステータスに変換されること(String 説明, RuntimeException 例外, int 期待)
      throws Exception {
    doThrow(例外).when(service).updateStudent(any());

    assertThat(更新を実行する().getStatus()).isEqualTo(期待);
  }

  @Test
  void 想定外の例外はハンドラに捕まらず外に出ること() throws Exception {
    doThrow(new NullPointerException("秘密の内部メッセージ")).when(service).updateStudent(any());

    // ハンドラを置いていないため、MockMvc の外まで飛ぶ（ADR-0018）。
    // @ExceptionHandler(Exception.class) を足すと捕まるようになり、このテストが落ちる。
    // 実際の500応答はサーブレットのエラー転送が作るため、MockMvc では観測できない。
    assertThatThrownBy(this::更新を実行する)
        .hasRootCauseInstanceOf(NullPointerException.class);
  }

  // ===== E. レスポンスの形式 =====

  @Test
  void エラー応答がProblemDetailの形になっていること() throws Exception {
    doThrow(new StudentNotFoundException(正しいID)).when(service).updateStudent(any());

    MockHttpServletResponse response = 更新を実行する();
    String body = response.getContentAsString();

    assertThat(response.getContentType()).startsWith("application/problem+json");
    assertThat(body).contains("\"status\":404");
    assertThat(body).contains("\"title\":\"Not Found\"");
    assertThat(body).contains("\"instance\":\"/updateStudent\"");
    assertThat(body).containsPattern("\"errorId\":\"[0-9a-f]{8}\"");
    assertThat(body).contains("\"timestamp\"");
  }

  // ===== A. URL とHTTPメソッドの配線 =====
  // 壊れると起動すればすぐ分かるため優先度は低いが、1メソッドで足りる。

  static Stream<Arguments> エンドポイントの一覧() {
    return Stream.of(
        Arguments.of("GET /studentList", get("/studentList")),
        Arguments.of("GET /student/{id}", get("/student/" + 正しいID)),
        Arguments.of("POST /registerStudent", post("/registerStudent")
            .contentType(MediaType.APPLICATION_JSON).content(登録用JSON)),
        Arguments.of("POST /updateStudent", post("/updateStudent")
            .contentType(MediaType.APPLICATION_JSON).content(更新用JSON)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("エンドポイントの一覧")
  void エンドポイント4つが配線されていること(String 説明, MockHttpServletRequestBuilder 要求)
      throws Exception {
    StudentDetail 空の詳細 = new StudentDetail();
    空の詳細.setStudent(new Student());
    空の詳細.setStudentCourses(List.of());
    when(service.searchStudentList()).thenReturn(List.of());
    when(service.searchStudent(anyString())).thenReturn(空の詳細);
    when(service.registerStudent(any())).thenReturn(空の詳細);

    assertThat(mockMvc.perform(要求).andReturn().getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  void 一覧検索がJSONで返ること() throws Exception {
    when(service.searchStudentList()).thenReturn(List.of());

    MockHttpServletResponse response = mockMvc.perform(get("/studentList"))
        .andReturn().getResponse();

    assertThat(response.getContentType()).startsWith("application/json");
  }
}
