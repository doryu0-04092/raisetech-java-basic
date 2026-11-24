package com.raisetech.studentmanagement.exception;

/**
 * 指定されたコース情報が、その受講生のものとして存在しないことを表します。
 *
 * <p>2つの状況を兼ねます。どちらも「その受講生のコースとしては無い」ことに帰着するため
 * 同じ例外にしています（ADR-0020 Q8・Q10）。
 * <ul>
 *   <li>他人のコースIDを送ってきた</li>
 *   <li>存在しないコースIDを送ってきた</li>
 * </ul>
 *
 * <p><b>403ではなく404にします。</b> 403を返すと「そのコースは存在するが他人のものだ」
 * という事実を伝えてしまいます。どちらの状況でも区別なく404を返すことで、
 * 他人のコースIDを総当たりしても何も分からない状態にします。
 *
 * <p><b>これは認可の欠陥を塞ぐものではありません。</b>
 * 塞ぐのは「親子の整合性」だけです。認証機構が無い現状では、
 * 誰でも任意の {@code student.id} を名乗れるため、その受講生のコースであれば
 * 誰からでも更新できます。ADR-0010 に記録されたIDOR相当の課題は残ります。
 *
 * <p>HTTPのステータスコードはこのクラスが知りません。404への変換は
 * {@link GlobalExceptionHandler} が行います（ADR-0020 Q20）。
 * {@link StudentNotFoundException} と同じ理由で非検査例外にしています（ADR-0028）。
 */
public class StudentCourseNotFoundException extends RuntimeException {

  private final String courseId;
  private final String studentId;

  /**
   * 例外を生成します。
   *
   * <p>{@code super} に渡すメッセージは<b>ログ用</b>です。
   * クライアントに返す文言はハンドラ側が持ちます。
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
   * <p>ログに出すための値です。<b>レスポンスに含めてはいけません。</b>
   * 含めると、存在しないIDと他人のIDをクライアント側で見分けられてしまいます。
   *
   * @return コース情報のID
   */
  public String getCourseId() {
    return courseId;
  }

  /**
   * 親として指定されていた受講生IDを返します。
   *
   * <p>ログに出すための値です。
   *
   * @return 受講生ID
   */
  public String getStudentId() {
    return studentId;
  }
}
