# ADR-0004: DBスキーマをFlywayで管理する

- **ステータス**: 承認
- **日付**: 2026-11-15
- **関連**: ADR-0002, ADR-0008

## 文脈

動画21で `schema.sql` に直接DDLを書いてMySQLに流していた。
動画22でマイグレーションツールの導入が扱われる。

手でDDLを流す方式には次の問題がある。

- 誰がどのDDLをどの順で流したか分からない
- 別の環境（他人のPC、本番）に同じ構造を再現する手順が人の記憶に依存する
- 「このDDLはもう流したか」を判断できない

## 決定

Flyway を使い、`src/main/resources/db/migration/` に `V<バージョン>__<説明>.sql` を置く。
アプリ起動時に未適用のものが自動で適用される（`spring.flyway.enabled=true`）。

現在の構成。

| ファイル | 内容 |
|---|---|
| `V1__create_students_tables.sql` | `students` / `students_courses` を新規作成 |
| `V2__add_remark_and_is_deleted.sql` | `students` に `remark` と `is_deleted` を追加 |

## 理由

- 適用履歴が `flyway_schema_history` テーブルに残るため、どこまで当たっているかがDBに聞ける
- 環境の再現が `docker compose up` ＋アプリ起動だけで済む
- 講座の指定でもある

## 影響

### 適用済みファイルを編集できなくなる

Flywayは適用時にファイルのチェックサムを `flyway_schema_history` に記録している。
内容を変えると次回起動時に不一致を検出して**起動に失敗する**。
スキーマを変えたいときは既存ファイルを直さず `V3`, `V4` を追加する。

### 現在のテーブル構造が1箇所に無くなる

これが最も大きい副作用。`V1`（CREATE）と `V2`（ALTER）を頭の中で合成しないと
現在の構造が分からない。実際に ER図が `V2` の追加列を反映しないまま放置された。
対応方針は ADR-0008。

**現在の構造の正はDB本体**とする。

```bash
docker exec mysql-study mysql -uroot -proot --default-character-set=utf8mb4 \
  -e "SHOW CREATE TABLE raisetech.students\G"
```

## 運用ルール

- 適用済みのマイグレーションファイルは編集しない
- ファイル名のアンダースコアは2つ（`V1__`）。1つだと認識されない
- `CREATE DATABASE` / `USE` は書かない。DBの作成は `compose.yaml` の `MYSQL_DATABASE` が行う。
  マイグレーションにDB名を書くと、DB名を変えたい環境で流せなくなる
- テストデータは `db/migration/` に置かない。全環境で実行されてしまう。
  開発用のデータは `src/main/resources/db/testdata.sql` に分けて手で流す
- 既存の稼働中DBに後から導入する場合は `spring.flyway.baseline-on-migrate=true` を使う

## 検討した代替案

- **`schema.sql` を手で流し続ける** — 却下。上記の問題
- **Liquibase** — 却下。XML/YAMLでDDLを書く方式で、SQLをそのまま書けるFlywayの方が
  学習段階ではSQL自体の練習になる。講座の指定もFlyway
- **Hibernate の `ddl-auto`** — 却下。MyBatisを使っているため該当しない
