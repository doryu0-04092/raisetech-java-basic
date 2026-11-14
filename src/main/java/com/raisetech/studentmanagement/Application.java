package com.raisetech.studentmanagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
// 下の「省略しているアノテーション」を有効にする場合は、対応する import も一緒に戻す。
// import org.mybatis.spring.annotation.MapperScan;
// import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
// import org.springframework.context.annotation.ComponentScan;
// import org.springframework.context.annotation.Configuration;

/**
 * 受講生管理システムの起動クラス。
 *
 * <p>このクラスのパッケージ（{@code com.raisetech.studentmanagement}）以下が
 * コンポーネントの走査対象になる。{@code @Service} や {@code @Component} を付けたクラスが
 * この配下に無いと Bean として登録されない。
 */
// @Configuration          ┐
// @EnableAutoConfiguration├ @SpringBootApplication を分解して書くとこの3つになる。
// @ComponentScan          ┘
//
// @MapperScan("com.raisetech.studentmanagement.repository")
// ↑ MyBatis の Mapper インターフェースをまとめて走査させる指定。
//   現在は StudentRepository に個別に @Mapper を付けているため不要。
//   Mapper が増えてきたら、各インターフェースの @Mapper をやめてこちらに寄せる形にできる。
@SpringBootApplication
public class Application {

  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }
}
