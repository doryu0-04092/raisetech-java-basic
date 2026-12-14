package com.raisetech.studentmanagement.service;

import com.raisetech.studentmanagement.domain.StudentDetail;
import com.raisetech.studentmanagement.model.CourseStatus;
import com.raisetech.studentmanagement.model.Student;
import com.raisetech.studentmanagement.model.StudentCourse;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * 受講生とコース情報から受講生詳細を組み立てるコンバーターです。
 *
 * <p>package-private です。他の層から使う必要が出たら public にします（ADR-0011）。
 */
@Component
class StudentDetailConverter {

  /**
   * 受講生に紐づくコース情報と受講状態をマッピングします。
   *
   * <p>受講生に紐づかないコースは捨てます。一覧検索ではコース側を全件引くため、
   * 削除済みの受講生のコースも渡ってきます。ここで絞られることが、
   * 除外ルールを {@code students} 側の1箇所に持たせられる根拠です。
   *
   * <p>受講状態はコース経由で紐づけます。{@code course_statuses} は受講生IDを
   * 持たないため、先に紐づいたコースのIDを集めてから絞ります。
   *
   * <p><b>状態が見つからないコースがあっても落としません。</b>
   * コース1件につき状態1行はDBの一意制約と登録時のトランザクションで
   * 保証していますが（ADR-0035）、SQLを直接叩けば状態の無いコースを作れます。
   * その場合、そのコースの状態だけが配列から欠けます。
   *
   * <p>一方、<b>状態の「値」が4つの状態以外だった場合はここまで届きません。</b>
   * 読み出し時に MyBatis の enum 変換が失敗し、500 になります。
   * そのため不正な値はDBのCHECK制約で入らないようにしてあります（V5）。
   *
   * @param students 受講生一覧
   * @param studentCourses 受講生のコース情報一覧
   * @param courseStatuses 受講状態一覧
   * @return 受講生詳細情報のリスト
   */
  public List<StudentDetail> convertStudentDetails(List<Student> students,
      List<StudentCourse> studentCourses, List<CourseStatus> courseStatuses) {

    // コースIDで引けるようにしておく。受講生ごとに毎回なめると O(受講生×状態) になる。
    Map<String, CourseStatus> statusByCourseId = courseStatuses.stream()
        .collect(Collectors.toMap(CourseStatus::getCourseId, Function.identity(),
            // 一意制約があるため重複しない。万一重複したら後勝ちにして落とさない。
            (first, second) -> second));

    return students.stream()
        .map(student -> {
          StudentDetail studentDetail = new StudentDetail();
          studentDetail.setStudent(student);

          List<StudentCourse> ownCourses = studentCourses.stream()
              .filter(studentCourse -> student.getId().equals(studentCourse.getStudentId()))
              .toList();
          studentDetail.setStudentCourses(ownCourses);

          Set<String> ownCourseIds = ownCourses.stream()
              .map(StudentCourse::getId)
              .collect(Collectors.toSet());

          studentDetail.setCourseStatuses(ownCourseIds.stream()
              .map(statusByCourseId::get)
              .filter(Objects::nonNull)
              // Set から取ると順不同になるため、コースIDの昇順に固定する。
              // studentCourses の並び（SQLの返却順）とは一致しない。
              // 2つの配列は courseId で突き合わせる前提であり、添字では対応しない（ADR-0035）。
              .sorted(Comparator.comparing(CourseStatus::getCourseId))
              .toList());

          return studentDetail;
        })
        .toList();
  }
}
