package com.raisetech.studentmanagement.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@link ValidationPattern} のテストです。
 *
 * <p>この正規表現は {@code @Pattern} の引数としてしか使われないため、
 * 誤りがあっても起動時には分かりません。
 */
class ValidationPatternTest {

  private static final Pattern UUID_PATTERN = Pattern.compile(ValidationPattern.UUID);

  private boolean 通るか(String value) {
    return UUID_PATTERN.matcher(value).matches();
  }

  // サーバーが採番する値を必ず通すこと。通らないと自分が作ったIDを
  // 自分で弾くことになる。100回回して形のばらつきを拾う。
  @Test
  void 採番したUUIDを通すこと() {
    for (int i = 0; i < 100; i++) {
      String generated = UUID.randomUUID().toString();
      assertThat(通るか(generated)).as(generated).isTrue();
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "3f2504e0-4f89-41d3-9a0c-0305e82c3301",
      "3F2504E0-4F89-41D3-9A0C-0305E82C3301",
      "00000000-0000-0000-0000-000000000000"
  })
  void 正しい形式を通すこと(String value) {
    assertThat(通るか(value)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "",
      "not-a-uuid",
      "3f2504e0-4f89-41d3-9a0c-0305e82c330",     // 1文字足りない
      "3f2504e0-4f89-41d3-9a0c-0305e82c33011",   // 1文字多い
      "3f2504e04f8941d39a0c0305e82c3301",        // ハイフンが無い
      "3f2504e0-4f89-41d3-9a0c-0305e82c330g",    // 16進でない文字
      " 3f2504e0-4f89-41d3-9a0c-0305e82c3301",   // 前に空白
      "3f2504e0-4f89-41d3-9a0c-0305e82c3301 "    // 後に空白
  })
  void 正しくない形式を弾くこと(String value) {
    assertThat(通るか(value)).isFalse();
  }

  // Hibernate Validator の PatternValidator は m.matches() を呼ぶため、
  // 部分一致では通らない。^ と $ はそのため冗長だが、find() に変わった場合の
  // 保険として残している。この2件はその前提が崩れたときに落ちる。
  @Test
  void 改行を含む値を弾くこと() {
    assertThat(通るか("3f2504e0-4f89-41d3-9a0c-0305e82c3301\n不正な行")).isFalse();
    assertThat(通るか("不正な行\n3f2504e0-4f89-41d3-9a0c-0305e82c3301")).isFalse();
  }
}
