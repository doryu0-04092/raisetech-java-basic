package com.raisetech.studentmanagement.repository;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * DBアクセスを担う。実装クラスは MyBatis が実行時に生成する。
 */
@Mapper
public interface StudentRepository {

  // 一覧検索。キャンセル（論理削除）済みの受講生も含めて全件返す。
  // 一覧から除外すると、画面の「キャンセル」列が常に未チェックになり、
  // フラグが立ったことを画面で確認できなくなるため、あえて絞っていない。
  // 除外する場合は WHERE is_deleted = false を付ける。
  @Select("SELECT * FROM students")
  List<Student> searchStudentList();

  @Select("SELECT * FROM students_courses")
  List<StudentCourse> searchStudentCourseList();

  // カッコ内の左側はDBのカラム名、#{} の中は引数 Student のプロパティ名。
  // 両者は自動変換されないので、kana_name と #{kanaName} のように個別に書く。
  @Insert("INSERT INTO students"
      + " (id, name, kana_name, nickname, email, area, age, gender, remark, is_deleted)"
      + " VALUES"
      + " (#{id}, #{name}, #{kanaName}, #{nickname}, #{email}, #{area}, #{age}, #{gender},"
      + " #{remark}, false)")
  void registerStudent(Student student);

  // 受講生コース情報のINSERT。ここも左側はカラム名、#{} はプロパティ名。
  // student_id / course_name / start_date / end_date は
  // studentId / courseName / startDate / endDate と対応する。
  @Insert("INSERT INTO students_courses"
      + " (id, student_id, course_name, start_date, end_date)"
      + " VALUES"
      + " (#{id}, #{studentId}, #{courseName}, #{startDate}, #{endDate})")
  void registerStudentCourse(StudentCourse studentCourse);

  // ID1件分の検索。更新画面に既存の値を表示するために使う。
  // 一覧用の searchStudentList と違い、戻り値が List ではなく Student 1個。
  // 該当なしの場合は null が返る。
  @Select("SELECT * FROM students WHERE id = #{id}")
  Student searchStudent(String id);

  // 特定の受講生に紐づくコース情報だけを検索する。
  @Select("SELECT * FROM students_courses WHERE student_id = #{studentId}")
  List<StudentCourse> searchStudentCourses(String studentId);

  // 受講生情報の更新。
  // ★ WHERE を書き忘れると全件が同じ値で上書きされる。エラーは出ない。
  // is_deleted も更新対象に含める。これによりキャンセル（論理削除）を、
  // 専用のDELETE処理ではなく通常の更新と同じ経路で行える。
  @Update("UPDATE students SET"
      + " name = #{name}, kana_name = #{kanaName}, nickname = #{nickname},"
      + " email = #{email}, area = #{area}, age = #{age}, gender = #{gender},"
      + " remark = #{remark}, is_deleted = #{isDeleted}"
      + " WHERE id = #{id}")
  void updateStudent(Student student);

  // 受講生コース情報の更新。コース名のみを対象とする。
  // 画面から hidden で送られてくる id で1行を特定する。
  @Update("UPDATE students_courses SET course_name = #{courseName}"
      + " WHERE id = #{id}")
  void updateStudentCourse(StudentCourse studentCourse);
}
