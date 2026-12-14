package com.raisetech.studentmanagement.domain;

import com.raisetech.studentmanagement.model.CourseStatus;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 受講生詳細です。
 * 受講生1人と、その受講生のコース情報をまとめた、APIでやり取りする単位です。
 *
 * <p><b>入力検証の制約を付けてはいけません。</b>
 * {@code @Valid} が当たるのはコントローラーの引数とその入れ子だけで、
 * このクラスは引数に現れません。付けても一度も実行されないため、
 * 読む人に効いていない保証を信じさせます（ADR-0021 段階3）。
 *
 * <pre>
 * 登録: StudentDetailCreateRequest → StudentDetail → サービス → リポジトリ
 * 更新: StudentUpdateRequest → Student → サービス → リポジトリ
 * 検索: リポジトリ → コンバーター → StudentDetail → レスポンス
 * </pre>
 *
 * <p>「コースは1件以上」はリクエストクラスの {@code @NotEmpty} が担います
 * （ADR-0020 Q9・Q11）。MySQLに「子が1件以上」を保証する手段が無いため、
 * SQLを直接叩けばコース0件の受講生を作れます。
 */
@Getter
@Setter
public class StudentDetail {

  private Student student;

  private List<StudentCourse> studentCourses;

  // コースと同じ順で並べず、courseId で突き合わせる別配列にしている（ADR-0035）。
  // studentCourses の要素に混ぜると、コース情報の更新と状態の更新が
  // 同じリクエストで送れるように見えてしまう（ADR-0034 で分けると決めた）。
  private List<CourseStatus> courseStatuses;
}
