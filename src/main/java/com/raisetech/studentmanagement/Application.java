package com.raisetech.studentmanagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 受講生管理システムの起動クラスです。
 */
// @Configuration + @EnableAutoConfiguration + @ComponentScan = @SpringBootApplication
// @MapperScan("com.raisetech.studentmanagement.repository") ← Mapperに個別に付けるなら不要
@SpringBootApplication
public class Application {

  public static void main(String[] args) {
    SpringApplication.run(Application.class, args);
  }
}
