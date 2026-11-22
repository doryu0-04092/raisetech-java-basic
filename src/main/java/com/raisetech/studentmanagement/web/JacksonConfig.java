package com.raisetech.studentmanagement.web;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * JSONの読み書きに関する設定です。
 *
 * <p>Spring Boot 4 は Jackson 3（{@code tools.jackson}）を使います。
 * {@code ObjectMapper} が不変になったため、既存のインスタンスに後から
 * ハンドラーを足すことができません。ビルダーの段階で登録します。
 */
@Configuration
public class JacksonConfig {

  /**
   * 未知項目の記録ハンドラーを登録します。
   *
   * <p>{@code JsonMapperBuilderCustomizer} は Spring Boot 4 のインターフェースです。
   * Jackson 2 時代の {@code Jackson2ObjectMapperBuilderCustomizer} とは別物で、
   * 引数が {@code tools.jackson.databind.json.JsonMapper.Builder} になっています。
   *
   * <p>登録はここ1箇所だけです。モデルクラスには何も書きません。
   *
   * @return ビルダーに手を入れる処理
   */
  @Bean
  public JsonMapperBuilderCustomizer unknownPropertyRecorderCustomizer() {
    return builder -> builder.addHandler(new UnknownPropertyRecorder());
  }
}
