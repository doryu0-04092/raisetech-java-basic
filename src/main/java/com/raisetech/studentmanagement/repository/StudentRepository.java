package com.raisetech.studentmanagement.repository;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;

/**
 * 受講生情報を扱うリポジトリです。
 * SQLは resources/mapper/StudentRepository.xml に書いています。
 * 実装クラスはMyBatisが実行時に生成します。
 */
// @Mapper ← 起動クラスに @MapperScan を付ければ省略可
@Mapper
public interface StudentRepository {

  /**
   * 受講生を一覧で取得します。
   *
   * <p><b>メソッド名に反して「全件」ではありません。</b>
   * 削除済み（キャンセル済み）の受講生を {@code WHERE is_deleted = false} で除外しています。
   * 削除済みは「存在しないもの」として扱うためです（ADR-0020 Q3）。
   * 除外し忘れても例外は出ないため、件数でしか検証できません。
   *
   * @return 受講生（削除済みを除く）
   */
  List<Student> searchStudentList();

  /**
   * 同じメールアドレスを持つ、生きている受講生の件数を数えます。
   *
   * <p><b>引いている列は {@code email} ではなく生成列 {@code email_key} です（ADR-0026）。</b>
   * 生きている行は {@code email_key} が {@code email} そのものになり、削除済みの行は
   * {@code <id>@<email>} になります。そのため {@code email_key = ?} だけで
   * 「削除済みを除く」が成立し、{@code is_deleted = false} を書く必要がありません。
   *
   * <p><b>理由は性能ではなく、DBの一意制約と同じ列を見るためです。</b>
   * 一意制約は {@code UNIQUE (email_key)} に張ってあります（ADR-0020 Q13）。
   * アプリが {@code email} を、DBが {@code email_key} を見ていると、
   * 同じルールを2つの式で表すことになり、片方だけ直して食い違う余地が残ります。
   *
   * <p>索引が効くのは副産物です。{@code email} には索引が無いため、以前の
   * {@code email = ? AND is_deleted = false} は全行走査でした（5000行で {@code type=ALL}）。
   *
   * <p><b>{@code email_key} の計算式を変えたら、このメソッドのSQLも必ず見直してください。</b>
   * 式が変われば「生きている行の間だけで一意」の定義自体が変わります。
   * 放置しても例外は出ず、静かに誤った件数を返します。
   *
   * <p><b>大文字小文字は区別しません。</b> 列の照合順序が {@code utf8mb4_0900_ai_ci}
   * なので、{@code =} の比較が既に区別しません。これも一意制約の挙動と一致します。
   *
   * <p><b>このメソッドだけでは重複を防げません。</b>
   * 数えてから登録するまでの間に別のリクエストが入ると、両方が「0件」を見て
   * 両方とも登録に進みます（check-then-act）。最後の砦はDBの一意制約です。
   * ここは通常のケースで分かりやすい409を返すためのものです。
   *
   * @param email 調べるメールアドレス
   * @param excludeId 数から除くID。更新時に自分自身を除くために渡します。
   *     登録時は null を渡します
   * @return 件数。0なら登録・更新してよい
   */
  int countLivingStudentsByEmail(@Param("email") String email,
      @Param("excludeId") String excludeId);

  /**
   * 受講生のコース情報の全件検索を行います。
   *
   * <p><b>こちらは本当に全件で、削除済みの受講生のコースも含みます。</b>
   * 除外しないのは、削除済みを除外するルールを {@code students} 側の1箇所だけに
   * 持たせるためです。受講生詳細を組み立てる際に受講生IDで絞られるので、
   * レスポンスには出ません（{@code StudentDetailConverter}）。
   *
   * @return 受講生のコース情報（全件。削除済みの受講生の分も含む）
   */
  List<StudentCourse> searchStudentCourseList();

  /**
   * 受講生の登録を行います。
   * IDは採番済みの値を受け取ります。
   *
   * @param student 受講生
   */
  void registerStudent(Student student);

  /**
   * 受講生のコース情報の登録を行います。
   *
   * @param studentCourse 受講生のコース情報
   */
  void registerStudentCourse(StudentCourse studentCourse);

  /**
   * 受講生の検索を行います。
   *
   * <p><b>該当なしと削除済みは、どちらも null を返します。</b>
   * 呼び出し側から両者を区別できないのは意図的です。削除済みは「存在しないもの」として
   * 扱うためで（ADR-0020 Q2）、区別して返すと「そのIDは存在したが削除された」という
   * 事実を外部に伝えてしまいます。
   *
   * @param id 受講生ID
   * @return 受講生
   */
  // @Param("id") ← 引数が1つなので省略可
  Student searchStudent(String id);

  /**
   * 受講生IDに紐づく受講生コース情報を検索します。
   *
   * @param studentId 受講生ID
   * @return 受講生IDに紐づく受講生コース情報
   */
  // @Param("studentId") ← 引数が1つなので省略可
  List<StudentCourse> searchStudentCourses(String studentId);

  /**
   * 受講生の更新を行います。
   * is_deleted も対象に含めるため、キャンセルも通常の更新と同じ経路で行えます。
   *
   * <p><b>更新件数を返します。</b> 0件になるのは次の3つで、すべて404として扱います。
   * <ul>
   *   <li>指定されたIDの受講生が存在しない（ADR-0020 Q4）</li>
   *   <li>IDが送られていない。{@code WHERE id = NULL} になる（ADR-0020 Q6）</li>
   *   <li>指定された受講生が削除済み（ADR-0020 Q19）</li>
   * </ul>
   * 戻り値を {@code void} にすると、失敗が成功と区別できなくなります。
   *
   * <p><b>論理削除そのものは通ります。</b> {@code WHERE} が見るのは更新前の行の状態なので、
   * {@code is_deleted} を false から true にする更新は成立します。一度 true になった行は
   * 以後どの更新も0件になり、復活もできません（ADR-0020 Q18）。
   *
   * <p><b>送られなかった項目は現在値を維持します。</b>
   * SQLの {@code COALESCE(#{col}, col)} が「NULLなら更新前の値」を返すためです
   * （ADR-0009 案C）。これが無いと、項目を省略したJSONで値が NULL に上書きされ、
   * しかも200が返るため消えたことが伝わりません。
   *
   * <p>対象は {@code nickname} / {@code area} / {@code age} / {@code gender} /
   * {@code remark} / {@code is_deleted} の6つです。
   * {@code name} / {@code kana_name} / {@code email} は {@code @NotBlank} があるため
   * NULL が届かず、{@code COALESCE} を付けても死んでしまうので付けていません。
   *
   * @param student 受講生
   * @return 更新した件数。0または1
   */
  int updateStudent(Student student);

  /**
   * 受講生のコース情報の更新を行います。
   * コース名のみを対象とします。
   *
   * <p><b>{@code id} と {@code studentId} の両方で行を特定します。</b>
   * {@code id} だけで特定していたため、他人のコースIDを送れば書き換えられる状態でした
   * （ADR-0020 Q8）。
   *
   * <p><b>更新件数を返します。</b> 0件になるのは次の2つで、どちらも404として扱います。
   * <ul>
   *   <li>そのコースIDが他人のものだった（ADR-0020 Q8）</li>
   *   <li>そのコースIDが存在しなかった（ADR-0020 Q10）</li>
   * </ul>
   * <b>2つを区別しないのは意図的です。</b> 区別して返すと
   * 「そのコースは存在するが他人のものだ」という事実を伝えてしまいます。
   *
   * <p>{@code studentCourse.studentId} には、呼び出し元が親の {@code student.id} を
   * 入れてから渡します。クライアントが送ってきた値をそのまま使うわけではありません。
   *
   * @param studentCourse 受講生のコース情報
   * @return 更新した件数。0または1
   */
  int updateStudentCourse(StudentCourse studentCourse);
}
