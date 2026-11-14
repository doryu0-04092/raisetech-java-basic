package com.raisetech.studentmanagement.domain;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生詳細です。
 * 受講生1人と、その受講生のコース情報をまとめた、APIでやり取りする単位になります。
 */
// @NoArgsConstructor ← 他にコンストラクタが無い間は自動生成されるので省略可
@Getter
@Setter
public class StudentDetail {

  private Student student;

  private List<StudentCourse> studentCourses;
}
