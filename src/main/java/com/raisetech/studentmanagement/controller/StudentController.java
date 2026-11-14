package com.raisetech.studentmanagement.controller;

import com.raisetech.studentmanagement.controller.converter.StudentConverter;
import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.service.StudentService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 受講生情報のリクエストを受け付ける REST API。
 *
 * <p>{@code @RestController} は {@code @Controller} + {@code @ResponseBody} の合成。
 * 各メソッドの戻り値が「テンプレート名」ではなく「レスポンスボディそのもの」として扱われる。
 * オブジェクトを返すと Jackson が JSON に変換して送り出す。
 *
 * <p>Thymeleaf を呼び出す経路は無くなったため templates/ の HTML は使われない。
 * 削除はせず、フロントエンドを素の HTML + JavaScript に書き換える際の変換元として残している。
 */
@RestController
public class StudentController {

  private final StudentService service;
  private final StudentConverter converter;

  @Autowired
  public StudentController(StudentService service, StudentConverter converter) {
    this.service = service;
    this.converter = converter;
  }

  /**
   * 【GET /studentList】受講生の一覧を返す。
   */
  @GetMapping("/studentList")
  public List<StudentDetail> getStudentList() {
    List<Student> students = service.searchStudentList();
    List<StudentCourse> studentCourses = service.searchStudentCourseList();

    return converter.convertStudentDetails(students, studentCourses);
  }

  /**
   * 【GET /student/{id}】ID を指定して受講生1件を返す。
   *
   * <p>URL を {@code /updateStudent?id=...} から変更した。
   * 前者は「更新画面」という画面名に由来する名前で、リソースを指していなかった。
   *
   * <p>{@code @PathVariable} は URL のパスに埋め込まれた値を引数へ渡す。
   * クエリパラメータを受け取る {@code @RequestParam} との違いは、値の置き場所だけ。
   * <pre>
   *   /student?id=xxx  → @RequestParam   クエリパラメータ
   *   /student/xxx     → @PathVariable   パスの一部
   * </pre>
   * 波かっこ内の名前（{@code {id}}）と引数名（{@code id}）が一致していると紐づく。
   */
  @GetMapping("/student/{id}")
  public StudentDetail getStudent(@PathVariable String id) {
    return service.searchStudent(id);
  }

  /**
   * 【POST /registerStudent】受け取った内容で INSERT し、登録結果を返す。
   *
   * <p>戻り値をメッセージから {@link StudentDetail} へ変更した。
   * 採番された UUID を呼び出し側へ知らせるため。
   * メッセージだけだと、登録した受講生を参照するのに DB を見に行く必要がある。
   *
   * <p>{@code ResponseEntity} はボディに加えてステータスコードとヘッダーを指定できる器。
   * {@code ResponseEntity.ok(...)} は 200 OK を意味する。
   */
  @PostMapping("/registerStudent")
  public ResponseEntity<StudentDetail> registerStudent(
      @RequestBody StudentDetail studentDetail) {
    StudentDetail responseStudentDetail = service.registerStudent(studentDetail);

    return ResponseEntity.ok(responseStudentDetail);
  }

  /**
   * 【POST /updateStudent】受け取った内容で UPDATE する。
   *
   * <p>更新は登録と違い ID が既知なので、返すのは結果メッセージだけでよい。
   */
  @PostMapping("/updateStudent")
  public ResponseEntity<String> updateStudent(@RequestBody StudentDetail studentDetail) {
    service.updateStudent(studentDetail);

    return ResponseEntity.ok("更新処理が成功しました。");
  }
}
