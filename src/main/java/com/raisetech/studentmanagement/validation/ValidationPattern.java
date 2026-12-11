package com.raisetech.studentmanagement.validation;

/**
 * バリデーションで使う正規表現をまとめたクラスです。
 *
 * <p>アノテーションの引数はコンパイル時定数でなければならないため、
 * {@code static final} へのリテラル代入にしています。メソッドの戻り値は使えません。
 */
public final class ValidationPattern {

  /**
   * UUID（ハイフン区切りの36文字）。大文字小文字のどちらも許可します。
   * null は検査されないため、必須にする場合は {@code @NotBlank} を併記します。
   */
  public static final String UUID =
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

  private ValidationPattern() {
  }
}
