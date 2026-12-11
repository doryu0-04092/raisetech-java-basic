package com.raisetech.studentmanagement.domain;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生詳細です。
 * 受講生1人と、その受講生のコース情報をまとめた、APIでやり取りする単位になります。
 *
 * <p><b>レスポンス専用になりました（ADR-0021 段階3）。</b>
 * 入力はリクエスト用のクラスが受け取り、{@code toStudentDetail()} がこの型に移します。
 *
 * <pre>
 * 登録: StudentDetailCreateRequest → StudentDetail → サービス → リポジトリ
 * 更新: StudentDetailUpdateRequest → StudentDetail → サービス → リポジトリ
 * 検索: リポジトリ → コンバーター → StudentDetail → レスポンス
 * </pre>
 *
 * <p><b>入力検証の制約は持ちません。</b>
 * {@code @Valid} が当たるのはコントローラーの引数とその入れ子だけです。
 * このクラスはもう引数に現れないため、制約を付けても一度も実行されません。
 * 実行されない {@code if} と同じで、読む人に誤った保証を信じさせるだけでした。
 *
 * <p>以前ここにあった2つの制約の移動先です。
 *
 * <table border="1">
 *   <caption>制約の移動先</caption>
 *   <tr><th>制約</th><th>意味</th><th>移動先</th></tr>
 *   <tr><td>{@code @NotNull} on {@code student}</td><td>student は必須</td>
 *       <td>{@code StudentDetailCreateRequest} / {@code StudentDetailUpdateRequest}</td></tr>
 *   <tr><td>{@code @NotEmpty} on {@code studentCourses}</td>
 *       <td>コースは1件以上（ADR-0020 Q9・Q11）</td>
 *       <td>同上</td></tr>
 * </table>
 *
 * <p><b>「コースは1件以上」はDBでは強制できません。</b>
 * MySQLに「子が1件以上」を保証する手段が無いため、SQLを直接叩けば
 * コース0件の受講生を作れます。アプリ層のみの保証です。
 */
// @NoArgsConstructor ← 他にコンストラクタが無い間は自動生成されるので省略可
@Getter
@Setter
public class StudentDetail {

  private Student student;

  private List<StudentCourse> studentCourses;
}
