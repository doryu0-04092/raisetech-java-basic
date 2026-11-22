package com.raisetech.studentmanagement.repository;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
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
   * 受講生の全件検索を行います。
   * キャンセル済みの受講生も含みます。除外する場合は WHERE is_deleted = false を付けます。
   *
   * @return 受講生（全件）
   */
  List<Student> searchStudentList();

  /**
   * 受講生のコース情報の全件検索を行います。
   *
   * @return 受講生のコース情報（全件）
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
   * 該当なしの場合はnullを返します。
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
   * <p><b>更新件数を返します。</b> 0件は「指定されたIDの受講生が存在しない」か
   * 「IDが送られていない（{@code WHERE id = NULL}）」のどちらかで、
   * どちらも404として扱います（ADR-0020 Q4・Q6）。
   * 戻り値を {@code void} にすると、失敗が成功と区別できなくなります。
   *
   * @param student 受講生
   * @return 更新した件数。0または1
   */
  // TODO 全カラムを上書きするため、項目が欠けたJSONを送ると値が消える（ADR-0009）
  int updateStudent(Student student);

  /**
   * 受講生のコース情報の更新を行います。
   * コース名のみを対象とします。
   *
   * @param studentCourse 受講生のコース情報
   */
  void updateStudentCourse(StudentCourse studentCourse);
}
