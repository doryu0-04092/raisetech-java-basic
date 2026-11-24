package com.raisetech.studentmanagement.exception;

/**
 * リクエストの中で受講生IDが食い違っていることを表します。
 *
 * <p>更新リクエストは受講生とそのコース情報を1つのJSONで受け取ります。
 * コース側も {@code studentId} を持っているため、親と子で別の値を送れてしまいます。
 *
 * <pre>
 * {
 *   "student":       { "id": "AさんのID", ... },
 *   "studentCourses":[ { "studentId": "BさんのID", ... } ]   ← 食い違い
 * }
 * </pre>
 *
 * <p><b>400を返します（ADR-0020 Q8）。</b> どちらが正しいのかサーバーには判断できず、
 * 推測して片方を採用すると、クライアントの意図と違う行を書き換える恐れがあります。
 * リクエスト自体が自己矛盾しているので、送り直してもらうのが正しい応答です。
 *
 * <p><b>404との違い。</b>
 * <ul>
 *   <li>この例外（400）はリクエスト<b>単体</b>で矛盾が分かる。DBを見る必要がない</li>
 *   <li>{@link StudentCourseNotFoundException}（404）はDBを見ないと分からない</li>
 * </ul>
 * 前者を先に判定するため、DBに触る前に全件を検査します。
 *
 * <p><b>登録時の「無視」との違い（ADR-0020 Q7）。</b>
 * 登録では {@code studentId} をサーバーが採番するので、送られてきても無視して上書きします。
 * 更新では {@code studentId} が「どの行を更新するか」の判定に使われるため、
 * 食い違いを無視すると意味が変わってしまいます。
 *
 * <p>{@code studentId} が送られてこなかった場合はこの例外になりません。
 * 矛盾していないので、サーバーが親のIDで埋めます。
 *
 * <p>{@link StudentNotFoundException} と同じ理由で非検査例外にしています（ADR-0028）。
 */
public class StudentIdMismatchException extends RuntimeException {

  private final String courseId;
  private final String expectedStudentId;
  private final String actualStudentId;

  /**
   * 例外を生成します。
   *
   * <p>{@code super} に渡すメッセージは<b>ログ用</b>です。
   * クライアントに返す文言はハンドラ側が持ちます。
   *
   * @param courseId 食い違いが見つかったコース情報のID
   * @param expectedStudentId 親側（{@code student.id}）の値
   * @param actualStudentId 子側（{@code studentCourses[].studentId}）の値
   */
  public StudentIdMismatchException(String courseId, String expectedStudentId,
      String actualStudentId) {
    super("リクエスト内で受講生IDが食い違っています: courseId=" + courseId
        + ", student.id=" + expectedStudentId
        + ", studentCourses[].studentId=" + actualStudentId);
    this.courseId = courseId;
    this.expectedStudentId = expectedStudentId;
    this.actualStudentId = actualStudentId;
  }

  /**
   * 食い違いが見つかったコース情報のIDを返します。
   *
   * <p>ログに出すための値です。
   *
   * @return コース情報のID。送られていない場合は null
   */
  public String getCourseId() {
    return courseId;
  }

  /**
   * 親側（{@code student.id}）の値を返します。
   *
   * <p>ログに出すための値です。
   *
   * @return 受講生ID
   */
  public String getExpectedStudentId() {
    return expectedStudentId;
  }

  /**
   * 子側（{@code studentCourses[].studentId}）の値を返します。
   *
   * <p>ログに出すための値です。<b>レスポンスに含めてはいけません。</b>
   * 検証を通っていないクライアント入力です（ADR-0020 Q1と同じ理由）。
   *
   * @return 受講生ID
   */
  public String getActualStudentId() {
    return actualStudentId;
  }
}
