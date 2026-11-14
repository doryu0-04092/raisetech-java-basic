package org.example.repository;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.example.model.Student;

@Mapper                                               // @Repository → @Mapper
public interface StudentRepository {                  // class → interface（中身はMyBatisが自動生成）

  @Select("SELECT id, name, score FROM students ORDER BY id")
  List<Student> findAll();                            // for文 → SELECT文

  @Select("SELECT id, name, score FROM students WHERE id = #{id}")
  Student findById(int id);                           // findByName → findById

  @Insert("INSERT INTO students (name, score) VALUES (#{name}, #{score})")
  @Options(useGeneratedKeys = true, keyProperty = "id")   // 採番されたidを student.setId() で受け取る
  void save(Student student);                         // studentList.add → INSERT文

  @Update("UPDATE students SET score = #{score} WHERE id = #{id}")
  int updateScore(@Param("id") int id, @Param("score") int score);   // 新規：メモリ版には不要だった

  @Delete("DELETE FROM students WHERE id = #{id}")
  boolean deleteById(int id);                         // MyBatisが「行数 > 0」をbooleanに変換する
}
