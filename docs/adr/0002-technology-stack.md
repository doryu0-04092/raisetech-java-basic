# ADR-0002: 技術スタックの選定

- **ステータス**: 承認
- **日付**: 2026-11-15
- **関連**: ADR-0004

## 文脈

RaiseTech Javaコースの指定に従って受講生管理システムを構築する。
技術要件は講座側で Java / Spring Boot / MyBatis / MySQL と決まっている。

## 決定

| 分類 | 選定 | バージョン |
|---|---|---|
| 言語 | Java | 21（Eclipse Temurin 21.0.11 LTS） |
| フレームワーク | Spring Boot | 4.1.2 |
| ビルド | Gradle（Groovy DSL） | Wrapper同梱 |
| O/Rマッパー | MyBatis | mybatis-spring-boot-starter 4.1.0 |
| DB | MySQL | 8.4（Docker） |
| マイグレーション | Flyway | spring-boot-flyway + flyway-mysql |
| ボイラープレート削減 | Lombok | compileOnly |
| テスト | JUnit | junit-bom 6.0.0 |
| ローカルDB環境 | Docker Compose | `compose.yaml` |

## 理由

- **言語・フレームワーク・O/Rマッパー・DB** は講座指定。選定の余地がない
- **Docker** を選んだのはローカルにMySQLを直接入れないため。
  `compose.yaml` を消せば環境が消えるので、学習用として後片付けが容易
- **Lombok** は `compileOnly` にしている。アノテーション処理はコンパイル時だけ必要で、
  実行時のjarに含める必要がない
- **MyBatis** では必ず `#{}`（プレースホルダ）を使う。`${}` は文字列をそのままSQLに
  埋め込むためSQLインジェクションになる

## 影響

- **Thymeleaf への依存が宙に浮いている。** ADR-0006 でREST化した結果、
  `spring-boot-starter-thymeleaf` は現在どこからも使われていない。
  ADR-0007 の段階2でテンプレートを静的HTMLに置き換えた時点で削除する
- `spring-boot-starter-validation` は**入っていない**。ADR-0009 を採用する場合に必要になる

> **※ テストスライス2件が未導入であることを 2026-12-12 に確認した。2件とも導入済み（下記の追記）。**
> どちらも**今後テストを行う際に必要になる**ため、導入時は本ADRに追記する。
>
> | 必要なもの | 用途 | 状態 |
> |---|---|---|
> | `org.springframework.boot:spring-boot-starter-webmvc-test` | `@WebMvcTest`。URLのパス・`@Valid` の付け忘れ・400応答が ProblemDetail の形かを検証する | **導入済み（2026-12-12）** |
> | `org.mybatis.spring.boot:mybatis-spring-boot-starter-test:4.1.0` | `@MybatisTest`。SQLの列名・`WHERE` 句・DB制約を検証する（動画43） | **導入済み（2026-12-14）** |
>
> **`@WebMvcTest` は Spring Boot 4 で別の成果物に分かれた。**
> Boot 3 では `spring-boot-starter-test` に同梱されていたため、宣言なしで使えた。
> Gradleのキャッシュ内の全jarを検索して `WebMvcTest.class` が0件であることを確認した。
> 現在同梱されているテストスライスは `@JsonTest` だけである。
>
> ```
> spring-boot-test-autoconfigure-4.1.2.jar
>   └─ JsonTest.class    ← これだけ
> ```
>
> インポート元も変わっている。
>
> ```java
> // Boot 3
> import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
> // Boot 4
> import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
> ```
>
> **※ 追記（2026-12-12）: `spring-boot-starter-webmvc-test` を導入した。**
> 動画41が `@WebMvcTest` を扱うため。新機能の追加ではなく、Boot 4 の分割で
> 失われたものを戻す位置づけである。解決したのは `spring-boot-webmvc-test:4.1.2`
> （`spring-boot-test-autoconfigure` と `spring-boot-webmvc` を推移的に引く）。
>
> **DBを起動しないことを実測で確認した。** `@WebMvcTest(StudentController.class)` の
> コンテキストで `DataSource` のBean数は **0** であり、`GlobalExceptionHandler` は
> スライスに含まれる。したがってコントローラーのテストに MySQL は不要である。
>
> `@SpringBootTest` + `MockMvc`（依存の追加なしで可能）を採らなかったのは、
> Flyway が起動時に走るため **テスト実行に Docker が必須になる**ためである。
> DBが必要になるのは `@MybatisTest`（動画43）からで、そこまで範囲を広げる理由がない。
>
> **`@JsonTest` は使わない方針である。**
> JSONの変換テストは素の `JsonMapper` で書いた（2026-12-12）。
> 全 `DeserializationFeature` を比較して**差分0件**、`application.properties` に
> `spring.jackson.*` が**1行もない**ことを確認したため、Springを起動せずに
> 単体テストとして成立する。`@JsonTest` ができることは `@WebMvcTest` が
> すべて含むため、導入の機会は来ない見込みである。
>
> | | 素の `JsonMapper` | `@JsonTest` | `@WebMvcTest` |
> |---|---|---|---|
> | JSONとクラスの階層の一致 | **検証する** | 検証する | 検証する |
> | 本番の Jackson 設定 | ✗ | 検証する | **検証する** |
> | URLのパス・`@Valid`・応答の形 | ✗ | ✗ | **検証する** |
> | Spring の起動 | 不要 | 必要 | 必要 |
>
> **`spring.jackson.*` を `application.properties` に追加する場合は、この判断を見直す。**
> 追加しても素の `JsonMapper` は追従しないため、本番とテストが静かにずれる。

- ローカルDBの認証情報は `${DB_USERNAME:root}` / `${DB_PASSWORD:root}` とフォールバック付き。
  **ローカルDockerコンテナ向けだから許容している。**
  AWS RDS に接続する段階（動画47以降）では、フォールバックを外して環境変数を必須にする

## 検討した代替案

- **JPA / Hibernate** — 却下。講座がMyBatis指定
- **ローカルにMySQLを直接インストール** — 却下。アンインストールが面倒で、
  学習用のため最終的に環境ごと破棄する前提に合わない
- **H2（インメモリDB）** — 却下。本番と同じMySQLで検証したい
  - **2026-12-14 に ADR-0032 がこの判断を上書きした。** リポジトリ層のテストは H2 で実行する。
    本番と同じMySQLで検証する方針は達成できていない。`schema.sql` が `db/migration` の
    手写しになり、両者のズレを検出できない代償を負う（ADR-0032 参照）

## 補足: Javaバージョンの固定について

`build.gradle` に `java { toolchain { ... } }` も `sourceCompatibility` も書いていない。
そのため**実行時にPATHで見つかったJDKのバージョンでビルドされる**。
現在は Temurin 21 が1つだけ入っているため問題は出ていないが、
別バージョンのJDKを入れた時点でビルド結果が変わる。
複数人で開発する場合や CI を入れる場合は toolchain を明示する必要がある。
