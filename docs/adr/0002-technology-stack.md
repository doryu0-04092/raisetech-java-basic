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
- ローカルDBの認証情報は `${DB_USERNAME:root}` / `${DB_PASSWORD:root}` とフォールバック付き。
  **ローカルDockerコンテナ向けだから許容している。**
  AWS RDS に接続する段階（動画47以降）では、フォールバックを外して環境変数を必須にする

## 検討した代替案

- **JPA / Hibernate** — 却下。講座がMyBatis指定
- **ローカルにMySQLを直接インストール** — 却下。アンインストールが面倒で、
  学習用のため最終的に環境ごと破棄する前提に合わない
- **H2（インメモリDB）** — 却下。本番と同じMySQLで検証したい

## 補足: Javaバージョンの固定について

`build.gradle` に `java { toolchain { ... } }` も `sourceCompatibility` も書いていない。
そのため**実行時にPATHで見つかったJDKのバージョンでビルドされる**。
現在は Temurin 21 が1つだけ入っているため問題は出ていないが、
別バージョンのJDKを入れた時点でビルド結果が変わる。
複数人で開発する場合や CI を入れる場合は toolchain を明示する必要がある。
