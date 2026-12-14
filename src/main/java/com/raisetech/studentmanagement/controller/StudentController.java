package com.raisetech.studentmanagement.controller;

import com.raisetech.studentmanagement.controller.request.CourseStatusUpdateRequest;
import com.raisetech.studentmanagement.controller.request.StudentCourseCreateRequest;
import com.raisetech.studentmanagement.controller.request.StudentCourseUpdateRequest;
import com.raisetech.studentmanagement.controller.request.StudentDetailCreateRequest;
import com.raisetech.studentmanagement.controller.request.StudentSearchCondition;
import com.raisetech.studentmanagement.controller.request.StudentUpdateRequest;
import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.service.StudentService;
import com.raisetech.studentmanagement.validation.ValidationPattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 受講生情報のREST APIを受け付けるコントローラーです。
 *
 * <p>URLはリソースを指し、操作はHTTPメソッドで表します（ADR-0022）。
 *
 * <pre>
 * GET    /students                                 検索（条件無しなら全件）
 * GET    /students/{id}                            1件取得
 * POST   /students                                 登録                            201
 * PATCH  /students/{id}                            受講生自身の項目を更新
 * POST   /students/{id}/courses                    コースを1件追加                 201
 * PATCH  /students/{id}/courses/{courseId}         コース1件を更新（コース名）
 * PATCH  /students/{id}/courses/{courseId}/status  コース1件の受講状態を更新
 * </pre>
 *
 * <p>POST は 201 を返し、{@code Location} に受講生詳細のURL
 * （{@code /students/{id}}）を入れます（ADR-0037）。それ以外は 200 です。
 *
 * <p>入力検証は {@code controller.request} 配下のリクエストクラスが行います。
 * ここは変換と委譲だけを行います（ADR-0021）。
 */
@RestController
@RequestMapping("/students")
public class StudentController {

  private final StudentService service;

  public StudentController(StudentService service) {
    this.service = service;
  }

  /**
   * 受講生詳細の検索です。条件を一つも指定しなければ、生きている受講生を全件返します。
   *
   * <p>条件はクエリパラメータで受け取ります（ADR-0033）。専用のパスを作らないのは、
   * 条件無しで全件を返すと決めた以上、一覧と検索が同じものになるためです。
   *
   * <p>空文字のパラメータは「指定無し」として無視します。画面の検索フォームは
   * 入力しなかった欄も空文字で送るため、{@code StudentSearchCondition#toCriteria} が
   * null に直します。
   *
   * <p>「削除済みを除く」の判定はSQL側にあります（ADR-0020 Q3）。
   *
   * @param condition 検索条件。全項目が任意
   * @return 条件に一致した受講生詳細
   */
  @GetMapping
  public List<StudentDetail> getStudentList(@Valid StudentSearchCondition condition) {
    return service.searchStudentList(condition.toCriteria());
  }

  /**
   * 受講生詳細の1件取得です。
   *
   * <p>存在しないIDと削除済みのIDは、どちらも404になります（ADR-0020 Q2・Q4）。
   * UUIDの形式でないIDは400です。404と分けるのはクライアントのバグ検出のためで、
   * {@code undefined} を渡した場合に「データが無い」と誤解させません（ADR-0020 Q1）。
   *
   * @param id 受講生ID。UUID形式であることを検証します
   * @return 受講生詳細
   */
  @GetMapping("/{id}")
  // Spring Framework 6.1 以降は、パラメータに制約アノテーションを付けるだけで
  // 検証が効く（@Validated は不要）。違反時は HandlerMethodValidationException が飛ぶ。
  public StudentDetail getStudent(
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "IDの形式が正しくありません") String id) {
    return service.searchStudent(id);
  }

  /**
   * 受講生詳細の登録です。採番したIDを含む登録結果を返します。
   *
   * <p>受講生とコースを1回で作ります。コースを1件以上送ることは必須です
   * （ADR-0020 Q9・Q11。更新経路の必須は ADR-0022 で外れましたが、登録では維持します）。
   *
   * <p>サーバーが決める6項目は {@link StudentDetailCreateRequest} にフィールドが
   * 無いため、送られても値の入る場所がありません。400ではなく201で無視されます
   * （ADR-0021。ADR-0020 Q7・Q22）。
   *
   * <p>201 と {@code Location} を返します（ADR-0037）。
   *
   * @param request 受講生詳細の登録内容
   * @return 登録した受講生詳細（採番したIDを含む）
   */
  @PostMapping
  public ResponseEntity<StudentDetail> registerStudent(
      @Valid @RequestBody StudentDetailCreateRequest request) {
    StudentDetail responseStudentDetail = service.registerStudent(request.toStudentDetail());

    return ResponseEntity.created(studentLocation(responseStudentDetail.getStudent().getId()))
        .body(responseStudentDetail);
  }

  /**
   * 受講生自身の項目の更新です。現段階ではキャンセルフラグ（論理削除）の更新もここで行います。
   *
   * <p><b>コース情報はここでは変更できません。</b>
   * {@link #updateStudentCourse} が1件ずつ受け持ちます（ADR-0022 の案B改）。
   *
   * <p>送られなかった項目は現在値のまま残ります（ADR-0009 案C）。
   * 存在しないID・削除済みのIDは404で（ADR-0020 Q4・Q19）、
   * 削除済みを false に戻す復活はできません（Q18）。
   *
   * @param id 受講生ID。UUID形式であることを検証します
   * @param request 受講生の更新内容
   * @return 実行結果
   */
  @PatchMapping("/{id}")
  public ResponseEntity<String> updateStudent(
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "IDの形式が正しくありません") String id,
      @Valid @RequestBody StudentUpdateRequest request) {
    service.updateStudent(request.toStudent(id));

    return ResponseEntity.ok("更新処理が成功しました。");
  }

  /**
   * コース情報1件の更新です。
   *
   * <p>変更できるのはコース名だけです。受講期間はサーバーが登録時に決めるため
   * 更新対象外です（ADR-0020 Q15）。
   *
   * <p>受講生がいない場合と、そのコースがその受講生のものとして存在しない場合は
   * どちらも404です（ADR-0020 Q8・Q10・Q19）。
   *
   * @param id 受講生ID。UUID形式であることを検証します
   * @param courseId コースID。UUID形式であることを検証します
   * @param request コース情報の更新内容
   * @return 実行結果
   */
  @PatchMapping("/{id}/courses/{courseId}")
  public ResponseEntity<String> updateStudentCourse(
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "IDの形式が正しくありません") String id,
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "コースIDの形式が正しくありません") String courseId,
      @Valid @RequestBody StudentCourseUpdateRequest request) {
    service.updateStudentCourse(request.toStudentCourse(courseId, id));

    return ResponseEntity.ok("更新処理が成功しました。");
  }

  /**
   * コースの追加です。既にいる受講生に、あとからコースを1件足します。
   *
   * <p>受講期間はサーバーが当日と1年後を入れ、状態は「仮登録」で作ります
   * （ADR-0020 Q15・ADR-0035）。ボディで送れるのはコース名だけです。
   *
   * <p>受講生がいない場合と削除済みの場合は、どちらも404です（ADR-0020 Q2・Q19）。
   *
   * <p><b>返すのは作ったコースだけで、受講状態は含めません。</b>
   * 新しく作られたコースの状態は必ず「仮登録」と決まっているためです（ADR-0035）。
   *
   * <p>201 と {@code Location} を返します。{@code Location} が指すのは
   * 作ったコースではなく、持ち主の受講生詳細です。コース1件を単体で返すGETが
   * 無いためです（ADR-0037）。
   *
   * @param id 受講生ID。UUID形式であることを検証します
   * @param request コース情報の登録内容
   * @return 登録したコース情報（採番したIDと受講期間を含む）
   */
  @PostMapping("/{id}/courses")
  public ResponseEntity<StudentCourse> addStudentCourse(
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "IDの形式が正しくありません") String id,
      @Valid @RequestBody StudentCourseCreateRequest request) {
    StudentCourse registered = service.addStudentCourse(id, request.toStudentCourse());

    // DBから読んだ受講生のIDを使う。パス変数そのままではなく、
    // 実際に紐付いた値を返すため（StudentService#addStudentCourse が設定する）。
    return ResponseEntity.created(studentLocation(registered.getStudentId())).body(registered);
  }

  /**
   * 受講生詳細を取得するURLを組み立てます。
   *
   * <p>相対パスで固定しています。リクエストのURLから絶対URLを組み立てると、
   * リバースプロキシ配下で {@code Host} ヘッダーを信用することになるためです（ADR-0037）。
   *
   * @param studentId 受講生ID。サーバーが採番したか、DBから読んだ値であること
   * @return {@code /students/{studentId}}
   */
  private static URI studentLocation(String studentId) {
    return URI.create("/students/" + studentId);
  }

  /**
   * コースの受講状態の更新です。
   *
   * <p>どの状態からどの状態へも移れます。同じ状態への更新も通り、何度送っても
   * 同じ結果になります（ADR-0035）。4つの状態以外の値は400です。
   *
   * <p>コース名の更新と別のURLにしているのは、使う場面が違うためです。
   * コース名を直すのは入力の訂正で、状態を変えるのは業務上の進行です。
   * 同じ {@code PATCH} に混ぜると、どちらの意図で呼ばれたのかが分からなくなります
   * （ADR-0034）。
   *
   * <p>受講生がいない場合と、そのコースがその受講生のものとして存在しない場合は
   * どちらも404です（ADR-0020 Q8・Q10・Q19）。
   *
   * @param id 受講生ID。UUID形式であることを検証します
   * @param courseId コースID。UUID形式であることを検証します
   * @param request 受講状態の更新内容
   * @return 実行結果
   */
  @PatchMapping("/{id}/courses/{courseId}/status")
  public ResponseEntity<String> updateCourseStatus(
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "IDの形式が正しくありません") String id,
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "コースIDの形式が正しくありません") String courseId,
      @Valid @RequestBody CourseStatusUpdateRequest request) {
    service.updateCourseStatus(id, courseId, request.getStatus());

    return ResponseEntity.ok("更新処理が成功しました。");
  }
}
