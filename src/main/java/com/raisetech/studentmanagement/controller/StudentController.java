package com.raisetech.studentmanagement.controller;

import com.raisetech.studentmanagement.controller.converter.StudentConverter;
import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import com.raisetech.studentmanagement.service.StudentService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
// 下の「省略しているアノテーション」を有効にする場合は、対応する import も一緒に戻す。
// import org.springframework.beans.factory.annotation.Autowired;
// import org.springframework.stereotype.Controller;
// import org.springframework.web.bind.annotation.RequestMapping;
// import org.springframework.web.bind.annotation.RequestMethod;
// import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 受講生情報のリクエストを受け付ける REST API。
 *
 * <p>{@code @RestController} は {@code @Controller} + {@code @ResponseBody} の合成。
 * 各メソッドの戻り値が「テンプレート名」ではなく「レスポンスボディそのもの」として扱われる。
 * オブジェクトを返すと Jackson が JSON に変換して送り出す。
 *
 * <p>Thymeleaf を呼び出す経路は無くなったため templates/ の HTML は使われない。
 * 削除はせず、フロントエンドを素の HTML + JavaScript に書き換える際の変換元として残している。
 * 詳細は docs/adr/0006-rest-api.md と docs/adr/0007-frontend-migration-three-stages.md。
 */
// @Controller    ┐ @RestController を分解して書くとこの2つになる。
// @ResponseBody  ┘ @ResponseBody をクラスに付けると全メソッドの戻り値がボディ扱いになる。
@RestController
public class StudentController {

  private final StudentService service;
  private final StudentConverter converter;

  // @Autowired
  //
  // コンストラクタが1つだけのクラスでは、Spring 4.3 以降この指定を省略できる。
  // 省略してもコンストラクタインジェクションは働くので、付けても挙動は変わらない。
  //
  // コンストラクタを2つ以上持たせる場合は、どれを使うか判断できないため明示が必要になる。
  // なお Lombok の @RequiredArgsConstructor を使えばこのコンストラクタ自体を省略できるが、
  // 何が注入されているかがコード上から見えなくなるため、ここでは手書きしている。
  public StudentController(StudentService service, StudentConverter converter) {
    this.service = service;
    this.converter = converter;
  }

  /**
   * 【GET /studentList】受講生の一覧を返す。
   *
   * <p>受講生とコース情報をそれぞれ全件取得し、Converter で突き合わせて返す。
   */
  // @RequestMapping(value = "/studentList", method = RequestMethod.GET)
  // ↑ @GetMapping はこれの短縮形。以降のメソッドの @GetMapping / @PostMapping も同様。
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
   *
   * <p>未対応: 存在しない ID を渡すと 500 になる（Service 側で NPE）。
   * 本来は 404 を返すべき。docs/adr/0009-partial-update-handling.md 参照。
   */
  @GetMapping("/student/{id}")
  // @PathVariable("id") と明示することもできる。
  // 波かっこ内の名前（{id}）と引数名（id）が一致している間は ("id") を省略できるため書いていない。
  // 引数名を id 以外に変える場合は明示が必要。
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
   * 新規作成の意味に厳密に合わせるなら 201 Created と Location ヘッダーを返す形になるが、
   * 講座の構成に合わせて 200 のままにしている。
   */
  @PostMapping("/registerStudent")
  // @RequestBody は省略できない。付けないとフォームデータ（@ModelAttribute）扱いになり、
  // JSON を送ると 415 Unsupported Media Type で弾かれる。
  public ResponseEntity<StudentDetail> registerStudent(
      @RequestBody StudentDetail studentDetail) {
    StudentDetail responseStudentDetail = service.registerStudent(studentDetail);

    return ResponseEntity.ok(responseStudentDetail);
  }

  /**
   * 【POST /updateStudent】受け取った内容で UPDATE する。
   *
   * <p>更新は登録と違い ID が既知なので、返すのは結果メッセージだけでよい。
   *
   * <p>未対応: このエンドポイントは全カラムを上書きする全置換更新だが、
   * 項目が欠けた JSON も受け付けてしまう。NOT NULL の列（name, kanaName, isDeleted）が
   * 欠けると 500 になり、NULL 許容の列が欠けると値が静かに消える。
   * 対応方針は docs/adr/0009-partial-update-handling.md。
   */
  @PostMapping("/updateStudent")
  public ResponseEntity<String> updateStudent(@RequestBody StudentDetail studentDetail) {
    service.updateStudent(studentDetail);

    return ResponseEntity.ok("更新処理が成功しました。");
  }
}
