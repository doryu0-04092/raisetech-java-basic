package com.raisetech.studentmanagement.repository;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 受講生情報を扱うリポジトリです。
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
  @Select("SELECT * FROM students")
  List<Student> searchStudentList();

  /**
   * 受講生のコース情報の全件検索を行います。
   *
   * @return 受講生のコース情報（全件）
   */
  @Select("SELECT * FROM students_courses")
  List<StudentCourse> searchStudentCourseList();

  /**
   * 受講生の登録を行います。
   * IDは採番済みの値を受け取ります。
   *
   * @param student 受講生
   */
  @Insert("INSERT INTO students"
      + " (id, name, kana_name, nickname, email, area, age, gender, remark, is_deleted)"
      + " VALUES"
      + " (#{id}, #{name}, #{kanaName}, #{nickname}, #{email}, #{area}, #{age}, #{gender},"
      + " #{remark}, false)")
  void registerStudent(Student student);

  /**
   * 受講生のコース情報の登録を行います。
   *
   * @param studentCourse 受講生のコース情報
   */
  @Insert("INSERT INTO students_courses"
      + " (id, student_id, course_name, start_date, end_date)"
      + " VALUES"
      + " (#{id}, #{studentId}, #{courseName}, #{startDate}, #{endDate})")
  void registerStudentCourse(StudentCourse studentCourse);

  /**
   * 受講生の検索を行います。
   * 該当なしの場合はnullを返します。
   *
   * @param id 受講生ID
   * @return 受講生
   */
  @Select("SELECT * FROM students WHERE id = #{id}")
  // @Param("id") ← 引数が1つなので省略可
  Student searchStudent(String id);

  /**
   * 受講生IDに紐づく受講生コース情報を検索します。
   *
   * @param studentId 受講生ID
   * @return 受講生IDに紐づく受講生コース情報
   */
  @Select("SELECT * FROM students_courses WHERE student_id = #{studentId}")
  // @Param("studentId") ← 引数が1つなので省略可
  List<StudentCourse> searchStudentCourses(String studentId);

  /**
   * 受講生の更新を行います。
   * is_deleted も対象に含めるため、キャンセルも通常の更新と同じ経路で行えます。
   *
   * @param student 受講生
   */
  // TODO 全カラムを上書きするため、項目が欠けたJSONを送ると値が消える（ADR-0009）
  @Update("UPDATE students SET"
      + " name = #{name}, kana_name = #{kanaName}, nickname = #{nickname},"
      + " email = #{email}, area = #{area}, age = #{age}, gender = #{gender},"
      + " remark = #{remark}, is_deleted = #{isDeleted}"
      + " WHERE id = #{id}")
  void updateStudent(Student student);

  /**
   * 受講生のコース情報の更新を行います。
   * コース名のみを対象とします。
   *
   * @param studentCourse 受講生のコース情報
   */
  @Update("UPDATE students_courses SET course_name = #{courseName}"
      + " WHERE id = #{id}")
  void updateStudentCourse(StudentCourse studentCourse);
}
