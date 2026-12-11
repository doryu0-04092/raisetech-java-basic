package com.raisetech.studentmanagement.exception;

/**
 * 指定されたIDの受講生が存在しないことを表します。
 *
 * <p>3つの状況を兼ねます。どれも「対象が無い」ことに帰着するためです。
 * <ul>
 *   <li>存在しないIDを送ってきた（ADR-0020 Q4）</li>
 *   <li>IDを送ってこなかった（ADR-0020 Q6）</li>
 *   <li>削除済みの受講生を指定してきた（ADR-0020 Q2・Q19）</li>
 * </ul>
 *
 * <p>404への変換は {@link GlobalExceptionHandler} が行います（ADR-0020 Q20）。
 * 非検査例外にしているのは呼び出し元に回復の分岐が無いためです（ADR-0028）。
 */
public class StudentNotFoundException extends RuntimeException {

  private final String studentId;

  /**
   * 例外を生成します。{@code super} に渡すメッセージはログ用です。
   *
   * @param studentId 見つからなかった受講生ID。送られていない場合は null
   */
  public StudentNotFoundException(String studentId) {
    super("受講生が見つかりません: id=" + studentId);
    this.studentId = studentId;
  }

  /**
   * 見つからなかった受講生IDを返します。
   *
   * <p>404の文言に含めています（ADR-0020 Q1）。含められるのは、この値が
   * {@code @Pattern} を通っているからです。null の場合は文言に含めません。
   *
   * @return 受講生ID。送られていない場合は null
   */
  public String getStudentId() {
    return studentId;
  }
}
