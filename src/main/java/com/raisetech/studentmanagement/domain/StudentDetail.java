package com.raisetech.studentmanagement.domain;

import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
// 下の「省略しているアノテーション」を有効にする場合は、対応する import も一緒に戻す。
// import lombok.Data;
// import lombok.NoArgsConstructor;

/**
 * 受講生1人と、その受講生のコース情報をまとめたオブジェクト。
 *
 * <p>DBのテーブルに1対1で対応する {@code model} 配下のクラスと違い、
 * これは「APIでやり取りする単位」を表す。リクエストのJSONを受ける器と
 * レスポンスのJSONを組む器の両方を兼ねている。
 *
 * <p>JSONは次の形になる。
 * <pre>
 *   {
 *     "student":        { "id": "...", "name": "...", ... },
 *     "studentCourses": [ { "id": "...", "courseName": "...", ... } ]
 *   }
 * </pre>
 *
 * <p>キー名はフィールド名から決まるため、フィールド名を変えるとAPIの形も変わる。
 */
// @Data
// ↑ 理由は Student.java のコメントと同じ。必要な @Getter と @Setter だけを個別に指定している。
//
// @NoArgsConstructor
// ↑ 他のコンストラクタを定義していない間はコンパイラが自動で作るため省略している。
//   Jackson がリクエストのJSONからこのクラスを組むときに使う。
@Getter
@Setter
public class StudentDetail {

  private Student student;

  private List<StudentCourse> studentCourses;
}
