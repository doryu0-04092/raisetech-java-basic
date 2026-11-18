package com.raisetech.studentmanagement.validation;

/**
 * バリデーションで使う正規表現をまとめたクラスです。
 *
 * <p>アノテーションの引数はコンパイル時定数でなければならないため、
 * {@code static final} へのリテラル代入の形で宣言します。メソッドの戻り値は使えません。
 */
public final class ValidationPattern {

  /**
   * UUID（ハイフン区切りの36文字）。大文字小文字のどちらも許可します。
   * null は検査されないため、必須にする場合は @NotBlank を併記します。
   */
  public static final String UUID =
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

  // 定数だけを持つクラスなのでインスタンス化させない
  private ValidationPattern() {
  }
}
