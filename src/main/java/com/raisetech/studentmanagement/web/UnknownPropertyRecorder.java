package com.raisetech.studentmanagement.web;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.deser.DeserializationProblemHandler;

/**
 * リクエストJSONに未知の項目があったことを記録するハンドラーです。
 *
 * <p>無視する動作そのものは変えません（ADR-0020 Q22）。
 * 記録を残すだけで、デシリアライズの結果は従来どおりです。
 *
 * <h2>なぜこの形にしたか</h2>
 *
 * <p>未知項目を拾う方法は2つありました。
 *
 * <pre>
 * A. 各クラスに @JsonAnySetter のメソッドを置く
 *      → Student / StudentCourse / StudentDetail の3クラスに書く。
 *        後からクラスを足すと書き忘れる
 * B. DeserializationProblemHandler を1個登録する  ← 採用
 *      → 登録1箇所。将来のクラスも自動的に対象になる
 * </pre>
 *
 * <p>ADR-0020 の時点ではどちらが動くか未計測だったため、段階7で実測して B を選びました。
 *
 * <h2>FAIL_ON_UNKNOWN_PROPERTIES が無効でも呼ばれる</h2>
 *
 * <p>Spring Boot は既定でこの機能を無効にしており、未知項目は静かに捨てられます。
 * それでもこのハンドラーは呼ばれます。Jackson は
 * 「ハンドラーに相談 → 誰も処理しなければ FAIL 設定を見る」という順で動くためです。
 * 設定を変える必要はありません。
 *
 * <h2>保存先はリクエストスコープ</h2>
 *
 * <p>デシリアライズはリクエストのスレッド上で動くため、
 * {@link RequestContextHolder} 経由でリクエスト属性に置けます。
 * 読み出すのは {@link IgnoredFieldsResponseAdvice} です。
 *
 * <p>フィールドに溜めてはいけません。このハンドラーは
 * {@code JsonMapper} が1個だけ持つ共有インスタンスであり、
 * 全リクエストで同じオブジェクトが使われます。
 */
public class UnknownPropertyRecorder extends DeserializationProblemHandler {

  private static final String ATTRIBUTE = UnknownPropertyRecorder.class.getName() + ".names";

  /**
   * 1リクエストで記録する項目名の上限です。
   *
   * <p>巨大なJSONを投げられたときに、ヘッダーとログが無制限に膨らむのを防ぎます。
   */
  private static final int MAX_NAMES = 10;

  @Override
  public boolean handleUnknownProperty(DeserializationContext context, JsonParser parser,
      ValueDeserializer<?> deserializer, Object beanOrClass, String propertyName) {

    record(propertyName);

    // false = 「自分では処理していない」。Jackson の既定動作（無視）に戻る。
    // true を返すと値を消費したことになり、挙動を変えてしまう。
    return false;
  }

  private static void record(String propertyName) {
    RequestAttributes attributes = RequestContextHolder.getRequestAttributes();

    // バッチ処理など、リクエスト外でJSONを読む経路では null になる。記録しない。
    if (attributes == null) {
      return;
    }

    @SuppressWarnings("unchecked")
    Set<String> names =
        (Set<String>) attributes.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);

    if (names == null) {
      // LinkedHashSet にしているのは、重複を除きつつ送られた順を保つため。
      // 同じ項目名が studentCourses の各要素に入っていると重複する。
      names = new LinkedHashSet<>();
      attributes.setAttribute(ATTRIBUTE, names, RequestAttributes.SCOPE_REQUEST);
    }

    if (names.size() < MAX_NAMES) {
      names.add(propertyName);
    }
  }

  /**
   * 記録された項目名を取り出し、記録を消します。
   *
   * <p>消すのは、同一リクエストでヘッダーが二重に付くのを防ぐためです。
   *
   * @return 送られた順の項目名。1件も無ければ空リスト
   */
  static List<String> drain() {
    RequestAttributes attributes = RequestContextHolder.getRequestAttributes();

    if (attributes == null) {
      return Collections.emptyList();
    }

    @SuppressWarnings("unchecked")
    Set<String> names =
        (Set<String>) attributes.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);

    if (names == null || names.isEmpty()) {
      return Collections.emptyList();
    }

    attributes.removeAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
    return List.copyOf(names);
  }
}
