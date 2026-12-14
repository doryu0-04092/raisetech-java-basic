package com.raisetech.studentmanagement.repository;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 受講生情報を扱うリポジトリです。
 * SQLは resources/mapper/StudentRepository.xml に書いています。
 */
@Mapper
public interface StudentRepository {

  /**
   * 受講生を一覧で取得します。
   *
   * <p>削除済みは除外します（ADR-0020 Q3）。メソッド名に反して全件ではありません。
   *
   * @return 受講生（削除済みを除く）
   */
  List<Student> searchStudentList();

  /**
   * 同じメールアドレスを持つ、生きている受講生の件数を数えます。
   *
   * <p>引いている列は {@code email} ではなく生成列 {@code email_key} です。
   * DBの一意制約 {@code uk_students_email_live} と同じ列を見るためで、
   * {@code is_deleted = false} を書く必要がありません（ADR-0026）。
   * <b>{@code email_key} の計算式を変えたら、このSQLと
   * {@code src/test/resources/schema.sql} の両方を見直してください。</b>
   * 放置しても例外は出ず、静かに誤った件数を返します。
   * テストは手写しのスキーマで動くため、本番の定義を変えても落ちません（ADR-0032）。
   *
   * <p>大文字小文字は区別しません（照合順序 {@code utf8mb4_0900_ai_ci}）。
   *
   * @param email 調べるメールアドレス
   * @param excludeId 数から除くID。更新時は自分のID、登録時は null
   * @return 件数。0なら登録・更新してよい
   */
  int countLivingStudentsByEmail(@Param("email") String email,
      @Param("excludeId") String excludeId);

  /**
   * 受講生のコース情報の全件検索を行います。
   *
   * <p>削除済みの受講生のコースも含みます。除外ルールを {@code students} 側の
   * 1箇所に持たせるためで、レスポンスには受講生IDで絞られるため出ません。
   *
   * @return 受講生のコース情報（全件）
   */
  List<StudentCourse> searchStudentCourseList();

  /**
   * 受講生の登録を行います。
   *
   * @param student 受講生。IDは採番済みの値を渡します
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
   * <p>該当なしと削除済みは、どちらも null を返します。区別しないのは意図的で、
   * 「そのIDは存在したが削除された」という事実を外部に伝えないためです（ADR-0020 Q2）。
   *
   * @param id 受講生ID
   * @return 受講生。該当なし・削除済みの場合は null
   */
  Student searchStudent(String id);

  /**
   * 受講生IDに紐づく受講生コース情報を検索します。
   *
   * @param studentId 受講生ID
   * @return 受講生IDに紐づく受講生コース情報
   */
  List<StudentCourse> searchStudentCourses(String studentId);

  /**
   * 受講生の更新を行います。
   * {@code is_deleted} も対象に含めるため、キャンセルも同じ経路で行えます。
   *
   * <p>0件になるのは次の3つで、すべて404として扱います。
   * <ul>
   *   <li>指定されたIDの受講生が存在しない（ADR-0020 Q4）</li>
   *   <li>IDが送られていない（ADR-0020 Q6）</li>
   *   <li>指定された受講生が削除済み（ADR-0020 Q19）</li>
   * </ul>
   *
   * <p>一度 {@code is_deleted} が true になった行は、以後どの更新も0件になり
   * 復活もできません（ADR-0020 Q18）。
   *
   * <p>送られなかった項目は {@code COALESCE} が現在値を維持します（ADR-0009 案C）。
   * 対象は {@code nickname} / {@code area} / {@code age} / {@code gender} /
   * {@code remark} / {@code is_deleted} の6つです。
   * {@code name} / {@code kana_name} / {@code email} は必須のため対象外です。
   *
   * @param student 受講生
   * @return 更新した件数。0または1
   */
  int updateStudent(Student student);

  /**
   * 受講生のコース情報の更新を行います。コース名のみを対象とします。
   *
   * <p>{@code id} と {@code studentId} の両方で行を特定します。
   * {@code id} だけでは他人のコースを書き換えられます（ADR-0020 Q8）。
   * {@code studentId} は呼び出し元が親の {@code student.id} を入れてから渡します。
   *
   * <p>0件になるのは次の2つで、どちらも404として扱います。
   * 区別しないのは「そのコースは存在するが他人のものだ」を伝えないためです。
   * <ul>
   *   <li>そのコースIDが他人のものだった（ADR-0020 Q8）</li>
   *   <li>そのコースIDが存在しなかった（ADR-0020 Q10）</li>
   * </ul>
   *
   * @param studentCourse 受講生のコース情報
   * @return 更新した件数。0または1
   */
  int updateStudentCourse(StudentCourse studentCourse);
}
