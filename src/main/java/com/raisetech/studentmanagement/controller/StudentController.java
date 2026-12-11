package com.raisetech.studentmanagement.controller;

import com.raisetech.studentmanagement.controller.request.StudentDetailCreateRequest;
import com.raisetech.studentmanagement.controller.request.StudentDetailUpdateRequest;
import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.service.StudentService;
import com.raisetech.studentmanagement.validation.ValidationPattern;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 受講生情報のREST APIを受け付けるコントローラーです。
 */
// @Controller + @ResponseBody = @RestController
@RestController
public class StudentController {

  private final StudentService service;

  // @Autowired ← コンストラクタが1つなので省略可
  public StudentController(StudentService service) {
    this.service = service;
  }

  /**
   * 受講生詳細の一覧検索です。
   *
   * <p><b>検索条件は引数で受け取りません。</b>年齢や地域での絞り込みは未実装です。
   * ただしSQL側には「削除済みを除く」という固定の条件が入っています（ADR-0020 Q3）。
   *
   * @return 受講生詳細一覧（削除済みを除く）
   */
  // @RequestMapping(value = "/studentList", method = RequestMethod.GET) ← の短縮形
  @GetMapping("/studentList")
  public List<StudentDetail> getStudentList() {
    return service.searchStudentList();
  }

  /**
   * 受講生詳細の検索です。 IDに紐づく任意の受講生の情報を取得します。
   *
   * <p>存在しないIDと削除済みのIDは、どちらも404になります（ADR-0020 Q2・Q4）。
   *
   * <p><b>UUIDの形式でないIDは400になります。</b>404と分けるのはクライアントのバグ検出
   * のためです（ADR-0020 Q1）。{@code fetch(`/student/${student.id}`)} で
   * {@code student.id} が {@code undefined} だった場合、404だと「データが無い」と
   * 誤解しますが、400なら「IDを渡せていない」と分かります。
   *
   * <p><b>検証を通ることで、404の文言にIDの値を含められます。</b>
   * パス変数が未検証のままエコーすると、任意の文字列がレスポンスに返ります。
   *
   * @param id 受講生ID。UUID形式であることを検証します
   * @return 受講生詳細
   */
  @GetMapping("/student/{id}")
  // @PathVariable("id") ← 波かっこ内の名前と引数名が同じなので省略可
  //
  // Spring Framework 6.1 以降は、パラメータに制約アノテーションを付けるだけで
  // 検証が効く（@Validated は不要）。違反時は HandlerMethodValidationException が飛ぶ。
  public StudentDetail getStudent(
      @PathVariable @Pattern(regexp = ValidationPattern.UUID,
          message = "IDの形式が正しくありません") String id) {
    return service.searchStudent(id);
  }

  /**
   * 受講生詳細の登録です。 採番したIDを含む登録結果を返します。
   *
   * <p><b>サーバーが決める項目は受け取りません（ADR-0021。ADR-0020 Q7 を上書き）。</b>
   * {@code id} / {@code isDeleted} / コース側の {@code id} / {@code studentId} /
   * {@code startDate} / {@code endDate} はリクエストクラスにフィールドが無いため、
   * 送られても値の入る場所がありません。
   *
   * <p><b>送った場合は400ではなく200で無視されます。</b>
   * Jackson から見れば未知の項目で、ADR-0020 Q22 の扱いになります。
   * 400にするには未知項目を拒否する設定が別途必要です。
   *
   * <p>レスポンスは {@link StudentDetail} のままで、項目は従来と変わりません。
   *
   * @param request 受講生詳細の登録内容
   * @return 登録した受講生詳細（採番したIDを含む）
   */
  @PostMapping("/registerStudent")
  public ResponseEntity<StudentDetail> registerStudent(
      @Valid @RequestBody StudentDetailCreateRequest request) {
    StudentDetail responseStudentDetail = service.registerStudent(request.toStudentDetail());

    return ResponseEntity.ok(responseStudentDetail);
  }

  /**
   * 受講生詳細の更新です。 現段階ではキャンセルフラグ（論理削除）の更新もここで行います。
   *
   * <p><b>IDの省略は400になります。</b> 更新専用のリクエストクラスに分けたことで
   * {@code @NotBlank} を書けるようになりました（ADR-0021。ADR-0020 Q6 を上書き）。
   *
   * <p>以前の挙動は次の通りで、どちらも原因を示していませんでした。
   * <ul>
   *   <li>ADR-0026 より前: {@code WHERE id = NULL} が0件になり<b>404</b></li>
   *   <li>ADR-0026 以降: 重複チェックが先に走り、自分の行が数えられて<b>409</b></li>
   * </ul>
   *
   * <p>存在しないID・削除済みのIDは404です（ADR-0020 Q4・Q19）。
   * 削除済みを false に戻す復活はできません（Q18）。
   *
   * @param request 受講生詳細の更新内容
   * @return 実行結果
   */
  @PostMapping("/updateStudent")
  public ResponseEntity<String> updateStudent(
      @Valid @RequestBody StudentDetailUpdateRequest request) {
    service.updateStudent(request.toStudentDetail());

    return ResponseEntity.ok("更新処理が成功しました。");
  }
}
