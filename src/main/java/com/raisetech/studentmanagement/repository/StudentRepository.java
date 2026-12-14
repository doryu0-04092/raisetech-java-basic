package com.raisetech.studentmanagement.repository;

import com.raisetech.studentmanagement.domain.StudentSearchCriteria;
import com.raisetech.studentmanagement.model.CourseStatus;
import com.raisetech.studentmanagement.model.CourseStatusValue;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.time.LocalDateTime;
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
   * 条件を指定して受講生を検索します（ADR-0033）。
   *
   * <p>{@code null} の項目は「その条件で絞らない」という意味です。
   * 空文字は {@code LIKE '%%'} になってしまうため、呼び出し側が null に
   * 直してから渡します（{@code StudentSearchCondition#toCriteria}）。
   *
   * <p><b>{@code isDeleted} を指定しなければ削除済みを除外します</b>（ADR-0020 Q3）。
   * 指定したときだけその値で絞るため、{@code isDeleted=true} で削除済みだけを見られます。
   *
   * <p>コース側の条件（{@code courseName} / {@code studentId} / {@code status}）を
   * 指定すると {@code students_courses} と {@code JOIN} します。
   * {@code status} はさらに {@code course_statuses} とも {@code JOIN} します。
   * 1受講生が複数コースを持つため {@code DISTINCT} が必要です。
   * <b>外すと同じ受講生が複数行返ります。</b>
   *
   * <p>並び順は {@code name, id} で固定です。{@code name} だけでは同姓同名で
   * 順序が決まらないため、{@code id} を第2キーに置いています。
   *
   * @param criteria 検索条件。全項目 null なら削除済みを除く全件
   * @return 条件に一致した受講生
   */
  List<Student> searchStudents(StudentSearchCriteria criteria);

  /**
   * 指定した受講生IDのコース情報をまとめて取得します。
   *
   * <p>検索結果に含まれる受講生の分だけを引くために使います。
   * 全件を引いてから突き合わせると、絞り込んだ意味が無くなります。
   *
   * <p><b>空のリストを渡してはいけません。</b> {@code IN ()} というSQLになり
   * 構文エラーで落ちます。呼び出し側が0件のときに呼ばないようにしています
   * （{@code StudentService#searchStudentList}）。
   *
   * @param studentIds 受講生IDのリスト。<b>空にしてはいけません</b>
   * @return それらの受講生のコース情報
   */
  List<StudentCourse> searchStudentCoursesByStudentIds(
      @Param("studentIds") List<String> studentIds);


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
   * コースIDの一覧から、対応する受講状態をまとめて取得します。
   *
   * <p><b>空のリストを渡してはいけません。</b> {@code IN ()} という構文になり、
   * SQLの文法エラーで落ちます。呼び出し側で空を判定してください。
   *
   * @param courseIds コースIDの一覧。空であってはなりません
   * @return 受講状態の一覧。コースIDの昇順
   */
  List<CourseStatus> searchCourseStatusesByCourseIds(@Param("courseIds") List<String> courseIds);

  /**
   * 受講状態の登録を行います。
   *
   * <p>コースの登録と同じトランザクションで呼びます。状態を持たないコースを
   * 作らないためです（ADR-0035）。
   *
   * @param courseStatus 受講状態。IDは採番済みの値を渡します
   */
  void registerCourseStatus(CourseStatus courseStatus);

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

  /**
   * コースの受講状態を更新します。
   *
   * <p><b>コースIDだけでなく受講生IDでも絞ります。</b>
   * {@code course_statuses} は受講生IDを持たないため、{@code students_courses} への
   * 副問い合わせで「そのコースがその受講生のものか」を確かめます。
   * これが無いと、他人のコースIDを送れば状態を書き換えられます
   * （{@code updateStudentCourse} と同じ理由。ADR-0020 Q8）。
   *
   * <p>0件になるのは次の3つで、どれも404として扱います。
   * <ul>
   *   <li>そのコースIDが他人のものだった</li>
   *   <li>そのコースIDが存在しなかった</li>
   *   <li>そのコースに状態の行が無かった（SQLを直接叩いた場合のみ）</li>
   * </ul>
   *
   * <p>同じ状態への更新も1件を返します。{@code updated_at} が必ず変わるためです。
   *
   * @param courseId コースID
   * @param studentId 受講生ID。呼び出し元がURLのパスの値を入れてから渡します
   * @param status 新しい受講状態
   * @param updatedAt この状態になった日時
   * @return 更新した件数。0または1
   */
  int updateCourseStatus(@Param("courseId") String courseId,
      @Param("studentId") String studentId,
      @Param("status") CourseStatusValue status,
      @Param("updatedAt") LocalDateTime updatedAt);
}
