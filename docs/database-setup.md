# ローカルDB環境の構築手順

MySQLの構成は [compose.yaml](../compose.yaml) に定義されている。
手打ちの `docker run` は使わない（設定がどこにも残らず再現できないため）。

## 起動

```bash
docker compose up -d --wait mysql
```

`--wait` はヘルスチェックの通過まで待機する。
MySQLは起動してから接続を受け付けるまで数十秒かかるため、
これを付けずに直後へ処理を続けると接続エラーになる。

サービス名 `mysql` を付けているのは、**付けないとアプリのコンテナも起動する**ため（ADR-0041）。
アプリもコンテナで動かす場合は [docker.md](docker.md) を参照。

初回起動時に以下が自動で行われる。

- データベース `raisetech` の作成（`MYSQL_DATABASE`）
- 文字セット `utf8mb4` / 照合順序 `utf8mb4_0900_ai_ci`
- タイムゾーン **JST**（`TZ` と `--default-time-zone=+09:00`）

## 停止・破棄

```bash
docker compose down        # コンテナ停止。データは名前付きボリュームに残る
docker compose down -v     # ボリュームごと削除。データは全て消える
```

## テーブルの作成

**Flyway導入済み。アプリ起動時に `db/migration/` 配下の未適用マイグレーションが自動実行される。**
手動でDDLを流す必要はない。

初回起動時のログに以下が出れば成功。

```
Migrating schema `raisetech` to version "1 - create students tables"
Successfully applied 1 migration to schema `raisetech`
```

適用履歴は `flyway_schema_history` テーブルに記録される。

```bash
docker exec mysql-study mysql -uroot -proot raisetech \
  -e "SELECT version, description, success FROM flyway_schema_history;"
```

### 開発用テストデータの投入

テストデータはマイグレーションに含めない（全環境で実行され本番に流れ込むため）。
アプリを一度起動してテーブルができたあと、手で投入する。

```bash
docker exec -i mysql-study mysql -uroot -proot --default-character-set=utf8mb4 raisetech \
  < src/main/resources/db/testdata.sql
```

## 接続情報

| 項目 | 値 |
|---|---|
| ホスト | 環境変数 `DB_URL`（**必須**） |
| データベース | `raisetech` |
| ユーザー | 環境変数 `DB_USERNAME`（**必須**） |
| パスワード | 環境変数 `DB_PASSWORD`（**必須**） |

接続先も認証情報も `application.properties` に直接書かず環境変数で渡す。
**3つともフォールバックを置いていない**ため、1つでも未設定だと起動時に落ちる（ADR-0038・0039）。

ローカル開発では `.env` に書いておけばよい。

```bash
cp .env.example .env
```

`compose.yaml` 側も同じ `DB_PASSWORD` を参照するため、変数ひとつで両方に効く。
ただし `compose.yaml` には `:-root` のフォールバックが残してある。
ローカルのコンテナを起動するためだけの値だからである。

### EC2（AWS）から接続する場合（環境は削除済み）

> **この節は当時の手順の記録であり、現在この環境は存在しない。**
> 2026-12-18 にAWSのリソースを全て削除した（README の「AWS環境（削除済み）」を参照）。
> 再構築するときの参考として残してある。

**パスワードは人が扱わない。** RDSのマネージドマスターパスワードを使い、
Secrets Manager に保管された値を EC2 の IAM ロール経由で取得する（ADR-0040）。

EC2 の `~/.bash_profile` に取得処理を書いてあるため、サーバーを再起動しても設定は残る。
ファイルに書いてあるのはシークレットのARNと取得コマンドだけで、**パスワードは含まれない。**

アプリを起動するときは**ログインシェルを明示する**。

```bash
ssh <ホスト> 'bash -lc "setsid nohup java -jar ~/app.jar > ~/app.log 2>&1 < /dev/null &"'
```

`bash -lc` の `-l` が無いと `.bash_profile` が読まれず、環境変数が空のまま起動して落ちる。

パスワードは**7日ごとに自動で変更される。** アプリは起動時に1回読むだけなので、
変更後は**アプリの再起動が要る**（詳細と対応案は ADR-0040）。

---

## 設計上の注意

### タイムゾーンを明示する理由

`TZ` と `--default-time-zone` を指定しないと、MySQLコンテナは **UTC** で動作する。
アプリ側がJSTの場合、サーバーが生成する値が9時間ずれる。

影響を受けるのは次の場合。

- `DEFAULT CURRENT_TIMESTAMP` や `NOW()` など**サーバー側が値を生成する**とき
- `TIMESTAMP` 型を使うとき
- Java側で `Instant` / `ZonedDateTime` など**タイムゾーンを持つ型**を使うとき

逆に `DATETIME` と `LocalDateTime` の組み合わせは、どちらもタイムゾーンを
持たないためドライバが変換を行わず、ずれは発生しない。
現在のテーブルはこの組み合わせだが、`created_at` を追加した時点で
上記1番目に該当するため、環境側で揃えておく。

### `CREATE DATABASE` をマイグレーションに書かない理由

Flywayは「接続先のデータベースが既に存在する」前提で、その中でマイグレーションを
実行する。`CREATE DATABASE` や `USE` をマイグレーションに書くと、

- 接続時点でDBが無ければそもそも接続自体が失敗する
- `USE` が接続のスキーマを切り替え、Flywayの履歴管理が壊れる
- DB名がファイルに固定され、テスト用DBや本番DBに同じ資産を流せなくなる

データベースの作成は「環境構築」の責務なので `compose.yaml` 側に置く。

### 名前付きボリュームを使う理由

匿名ボリューム（`docker run` でボリューム名を省略した場合に作られる）は
`d38ec3c09df5...` のようなランダムな名前になり、どのデータがどこにあるか
追跡できない。コンテナを作り直すと参照が切れ、孤立したまま残り続ける。
`compose.yaml` では `mysql-data` と命名し、
`student-management_mysql-data` として管理できるようにしている。

### mysql クライアントに `--default-character-set=utf8mb4` を必ず付ける理由

コンテナ内の `mysql` クライアントは、コンテナのロケールが未設定のため
**接続の文字セットを latin1 として扱う**。この状態でUTF-8のSQLファイルを流すと、
MySQLは「latin1の文字列が来た」と解釈して utf8mb4 へ変換するため、
**INSERT時に二重エンコードが発生する。**

```
東京都新宿区（正しいUTF-8）  : E69DB1 E4BAAC ...  （6文字）
latin1セッションで投入した結果: C3A6C29DC2B1 ...   （18文字）
```

厄介なのは、**同じ latin1 セッションで SELECT すると変換が逆向きにかかり、
元のバイト列に戻るため正常に見えてしまう**ことである。
`mysql` クライアント越しの目視確認では絶対に気づけない。

一方、アプリ（Connector/J）は正しく utf8mb4 で接続するため、
格納されている二重エンコード済みの文字列をそのまま読み出し、
APIのレスポンスが文字化けする。**DBは正しいのにアプリだけ壊れて見える。**

#### 検証方法

セッションの文字セット変換を受けない `HEX()` と `CHAR_LENGTH()` で確認する。

```sql
SELECT HEX(area), CHAR_LENGTH(area) FROM students;
-- 東京都新宿区 なら CHAR_LENGTH は 6。18 なら二重エンコード
```

テーブルコメントも同じ経路で壊れるため、併せて確認する。

```sql
SELECT TABLE_NAME, CHAR_LENGTH(TABLE_COMMENT), TABLE_COMMENT
FROM information_schema.TABLES WHERE TABLE_SCHEMA='raisetech';
-- 受講生情報 なら 5。15 なら二重エンコード
```

### Flywayの運用ルール

- **適用済みのマイグレーションファイルは編集しない。**
  Flywayは適用時にファイルのチェックサムを `flyway_schema_history` に記録しており、
  内容が変わると次回起動時に不一致を検出して**起動に失敗する**。
  スキーマを変えたいときは既存ファイルを直さず `V2`, `V3` を追加する。
- ファイル名は `V<バージョン>__<説明>.sql`。**アンダースコアは2つ。**
  1つだと命名規則に合わず、マイグレーションとして認識されない。
- `CREATE DATABASE` / `USE` は書かない（理由は上記の節）。
- テストデータは `db/migration/` に置かない。全環境で実行されるため。
- **既存の稼働中DBに後から導入する場合**は `spring.flyway.baseline-on-migrate=true` を使い、
  現在の状態をベースラインとして記録させる（V1は実行されず、V2以降だけ適用される）。
  今回はローカル開発環境でデータが再現可能だったため、テーブルを削除してV1から作り直した。
- **スキーマを変えるマイグレーションを追加したら、同じPR内で `docs/er-diagram.md` も更新する。**
  ER図は手書きで維持しており、生成ツールを入れていないため自動では追従しない。
  実際に `V2` で追加した `remark` / `is_deleted` がER図に反映されないまま残っていた。
  現在の構造を調べるときはER図ではなくDB本体（`SHOW CREATE TABLE`）を正とする。
