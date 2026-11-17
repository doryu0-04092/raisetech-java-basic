package com.raisetech.studentmanagement.domain;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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

  // @Valid を付けないと Student 側の制約が一切実行されない。
  // コントローラーの @Valid はこのクラスの直下しか見ないため、入れ子は個別に指示する。
  @NotNull(message = "student は必須です")
  @Valid
  private Student student;

  // リストの場合、@Valid は要素1つずつに適用される。
  @Valid
  private List<StudentCourse> studentCourses;
}
