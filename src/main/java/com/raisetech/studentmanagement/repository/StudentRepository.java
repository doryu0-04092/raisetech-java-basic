package com.raisetech.studentmanagement.repository;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
// 下の「省略しているアノテーション」を有効にする場合は、対応する import も一緒に戻す。
// import org.apache.ibatis.annotations.Param;

/**
 * DBアクセスを担う。実装クラスは MyBatis が実行時に生成する。
 *
 * <p>インターフェースだけで実装クラスが無いのは、MyBatis が
 * {@code @Select} / {@code @Insert} / {@code @Update} のSQLから実装を組み立てるため。
 *
 * <p>SQLに値を埋めるときは必ず {@code #{}} を使う。
 * {@code ${}} は文字列をそのままSQLに連結するためSQLインジェクションになる。
 */
// @Mapper は省略できる。ただし省略する場合は、代わりに起動クラス側へ
// @MapperScan("com.raisetech.studentmanagement.repository") を付けて
// 走査対象のパッケージを教える必要がある。
// インターフェースが1つなので、ここでは個別に @Mapper を付ける方を選んでいる。
@Mapper
public interface StudentRepository {

  // 一覧検索。キャンセル（論理削除）済みの受講生も含めて全件返す。
  // 一覧から除外すると、キャンセル済みの受講生がレスポンスから消えてしまい、
  // 論理削除のフラグが立ったことを確認する手段が無くなるため、あえて絞っていない。
  // 除外する場合は WHERE is_deleted = false を付ける。
  @Select("SELECT * FROM students")
  List<Student> searchStudentList();

  // コース情報の一覧検索。受講生との突き合わせは StudentConverter が行う。
  @Select("SELECT * FROM students_courses")
  List<StudentCourse> searchStudentCourseList();

  // カッコ内の左側はDBのカラム名、#{} の中は引数 Student のプロパティ名。
  // 両者は自動変換されないので、kana_name と #{kanaName} のように個別に書く。
  // is_deleted は false 固定。登録時点でキャンセル済みの受講生は存在しないため。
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

  // ID1件分の検索。GET /student/{id} の応答に使う。
  // 一覧用の searchStudentList と違い、戻り値が List ではなく Student 1個。
  // 該当なしの場合は null が返る（Service 側で未チェック。docs/adr/0009 参照）。
  @Select("SELECT * FROM students WHERE id = #{id}")
  // @Param("id") と明示することもできる。引数が1つだけのメソッドでは
  // #{} の名前が引数名と一致していなくても値が渡るため、省略している。
  // 引数が2つ以上になった場合は、どの値かを区別できないため @Param が必須になる。
  Student searchStudent(String id);

  // 特定の受講生に紐づくコース情報だけを検索する。
  @Select("SELECT * FROM students_courses WHERE student_id = #{studentId}")
  // @Param("studentId") と明示することもできる。省略の理由は上と同じ。
  List<StudentCourse> searchStudentCourses(String studentId);

  // 受講生情報の更新。
  // ★ WHERE を書き忘れると全件が同じ値で上書きされる。エラーは出ない。
  // is_deleted も更新対象に含める。これによりキャンセル（論理削除）を、
  // 専用のDELETE処理ではなく通常の更新と同じ経路で行える。
  //
  // 未対応: 全カラムを無条件に上書きするため、JSONに項目が欠けていると
  // その列が NULL で上書きされる。NOT NULL の列なら500、NULL許容の列なら
  // 値が静かに消える。対応方針は docs/adr/0009-partial-update-handling.md。
  // そこでの案Cを採る場合、この文は次の形になる。
  //   nickname = COALESCE(#{nickname}, nickname)
  //   ※ UPDATE文の右辺は更新前の値を読むため「送られていなければ現在値を維持」になる
  @Update("UPDATE students SET"
      + " name = #{name}, kana_name = #{kanaName}, nickname = #{nickname},"
      + " email = #{email}, area = #{area}, age = #{age}, gender = #{gender},"
      + " remark = #{remark}, is_deleted = #{isDeleted}"
      + " WHERE id = #{id}")
  void updateStudent(Student student);

  // 受講生コース情報の更新。コース名のみを対象とする。
  // 受講開始日と修了予定日は登録時に自動で決まる値なので、更新の対象にしていない。
  // リクエストのJSONに入っている id で1行を特定する。
  @Update("UPDATE students_courses SET course_name = #{courseName}"
      + " WHERE id = #{id}")
  void updateStudentCourse(StudentCourse studentCourse);
}
