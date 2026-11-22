package com.raisetech.studentmanagement.controller;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.service.StudentService;
import jakarta.validation.Valid;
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
   * @param id 受講生ID
   * @return 受講生詳細
   */
  @GetMapping("/student/{id}")
  // @PathVariable("id") ← 波かっこ内の名前と引数名が同じなので省略可
  public StudentDetail getStudent(@PathVariable String id) {
    return service.searchStudent(id);
  }

  /**
   * 受講生詳細の登録です。 採番したIDを含む登録結果を返します。
   *
   * @param studentDetail 受講生詳細
   * @return 登録した受講生詳細
   */
  @PostMapping("/registerStudent")
  public ResponseEntity<StudentDetail> registerStudent(
      @Valid @RequestBody StudentDetail studentDetail) {
    StudentDetail responseStudentDetail = service.registerStudent(studentDetail);

    return ResponseEntity.ok(responseStudentDetail);
  }

  /**
   * 受講生詳細の更新です。 現段階ではキャンセルフラグ（論理削除）の更新もここで行います。
   *
   * <p>存在しないID・IDの省略・削除済みのIDは、すべて404になります
   * （ADR-0020 Q4・Q6・Q19）。削除済みを false に戻す復活はできません（Q18）。
   *
   * @param studentDetail 受講生詳細
   * @return 実行結果
   */
  @PostMapping("/updateStudent")
  public ResponseEntity<String> updateStudent(
      @Valid @RequestBody StudentDetail studentDetail) {
    service.updateStudent(studentDetail);

    return ResponseEntity.ok("更新処理が成功しました。");
  }
}
