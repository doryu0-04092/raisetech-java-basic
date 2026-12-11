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
 *
 * <p>入力検証は {@code controller.request} 配下のリクエストクラスが行います。
 * ここは変換と委譲だけを行います（ADR-0021）。
 */
@RestController
public class StudentController {

  private final StudentService service;

  public StudentController(StudentService service) {
    this.service = service;
  }

  /**
   * 受講生詳細の一覧検索です。
   *
   * <p>検索条件は受け取りません。SQL側に「削除済みを除く」が入っています（ADR-0020 Q3）。
   *
   * @return 受講生詳細一覧（削除済みを除く）
   */
  @GetMapping("/studentList")
  public List<StudentDetail> getStudentList() {
    return service.searchStudentList();
  }

  /**
   * 受講生詳細の検索です。
   *
   * <p>存在しないIDと削除済みのIDは、どちらも404になります（ADR-0020 Q2・Q4）。
   * UUIDの形式でないIDは400です。404と分けるのはクライアントのバグ検出のためで、
   * {@code undefined} を渡した場合に「データが無い」と誤解させません（ADR-0020 Q1）。
   *
   * <p><b>{@code @Pattern} を外してはいけません。</b> 404の文言にIDの値を
   * 含めているため、未検証のまま任意の文字列がレスポンスに返ります。
   *
   * @param id 受講生ID。UUID形式であることを検証します
   * @return 受講生詳細
   */
  @GetMapping("/student/{id}")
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
   * <p>サーバーが決める6項目は {@link StudentDetailCreateRequest} にフィールドが
   * 無いため、送られても値の入る場所がありません。400ではなく200で無視されます
   * （ADR-0021。ADR-0020 Q7・Q22）。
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
   * 受講生詳細の更新です。現段階ではキャンセルフラグ（論理削除）の更新もここで行います。
   *
   * <p>IDの省略は400です（ADR-0021。ADR-0020 Q6 を上書き）。
   * 存在しないID・削除済みのIDは404で（Q4・Q19）、削除済みを false に戻す
   * 復活はできません（Q18）。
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
