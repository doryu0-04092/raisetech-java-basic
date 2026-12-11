package com.raisetech.studentmanagement.exception;

/**
 * 指定されたコース情報が、その受講生のものとして存在しないことを表します。
 *
 * <p>2つの状況を兼ねます（ADR-0020 Q8・Q10）。
 * <ul>
 *   <li>他人のコースIDを送ってきた</li>
 *   <li>存在しないコースIDを送ってきた</li>
 * </ul>
 *
 * <p><b>403ではなく404です。</b> 403は「そのコースは存在するが他人のものだ」を
 * 伝えてしまいます。区別せず404を返せば、総当たりしても何も分かりません。
 *
 * <p><b>認可の欠陥は塞ぎません。</b> 塞ぐのは親子の整合性だけです。
 * 認証機構が無いため、誰でも任意の {@code student.id} を名乗れます
 * （ADR-0010 のIDOR相当の課題）。
 *
 * <p>404への変換は {@link GlobalExceptionHandler} が行います（ADR-0020 Q20）。
 */
public class StudentCourseNotFoundException extends RuntimeException {

  private final String courseId;
  private final String studentId;

  /**
   * 例外を生成します。{@code super} に渡すメッセージはログ用です。
   *
   * @param courseId 見つからなかったコース情報のID
   * @param studentId 親として指定されていた受講生ID
   */
  public StudentCourseNotFoundException(String courseId, String studentId) {
    super("受講生のコース情報が見つかりません: courseId=" + courseId + ", studentId=" + studentId);
    this.courseId = courseId;
    this.studentId = studentId;
  }

  /**
   * 見つからなかったコース情報のIDを返します。
   *
   * <p><b>レスポンスに含めてはいけません。</b> 含めると、存在しないIDと
   * 他人のIDをクライアント側で見分けられます。テストで固定する作業は Issue #2。
   *
   * @return コース情報のID
   */
  public String getCourseId() {
    return courseId;
  }

  /**
   * 親として指定されていた受講生IDを返します。ログ用です。
   *
   * @return 受講生ID
   */
  public String getStudentId() {
    return studentId;
  }
}
