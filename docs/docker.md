# Dockerでの起動

## 使い方

```bash
docker compose up -d --build      # ビルドして起動（DB込み）
docker compose logs -f app        # ログを追う
docker compose down               # 停止（データは残る）
docker compose down -v            # 停止＋ボリューム削除（DBを初期化する）
```

起動すると `localhost:8080` でアプリが応答する。別のポートを使いたいときは `APP_PORT` を渡す。

```bash
APP_PORT=8081 docker compose up -d --build
```

## ログの見方

```bash
docker compose logs app           # まとめて見る
docker compose logs -f app        # 追い続ける（Ctrl+C で抜ける）
docker compose logs --tail 50 app # 直近50行
docker compose ps                 # 動いているか、健康かを見る
docker compose exec app sh        # コンテナの中に入る
```

起動が成功したときにログへ出る目印は次の3つ。

```
HikariPool-1 - Start completed.
Successfully validated 5 migrations
Tomcat started on port 8080 (http)
```

## 構成

| ファイル | 役割 |
| --- | --- |
| `Dockerfile` | アプリのイメージを作る。2段構成 |
| `.dockerignore` | イメージに入れないものを指定する |
| `compose.yaml` | `mysql` と `app` の2サービスを定義する |

### なぜ2段構成なのか

ビルド段でjarを作り、実行段はそのjarだけを受け取る。**完成イメージにソースコードもGradleもJDKも入らない。**

1段で作ると数百MB膨らむうえ、配布先でソースを読めてしまう。
動画52の「お客さんにソースコードは要らない」が、イメージの中でも成立する形になる。

実測したサイズは **514MB**（JREベース）。

### `.dockerignore` は `.gitignore` とは別物

**Dockerは `.gitignore` を見ない。** 書き忘れると `.env` がイメージに焼き込まれ、イメージを渡した相手が読める。
Issue #29 で `.gitignore` に入れた対策はDockerには効かない。

## よくある失敗（実測）

### ① ホストを `localhost` にした

`compose.yaml` のDB接続先を `jdbc:mysql://localhost:3306/...` にすると起動に失敗する。

```
Unable to obtain connection from database: Communications link failure
Caused by: org.flywaydb.core.internal.exception.sqlExceptions.FlywaySqlUnableToConnectToDbException
```

**コンテナ内の `localhost` は「そのコンテナ自身」を指す。** アプリが自分の3306番を探しにいって失敗する。
正しくはサービス名の `mysql` を書く。Composeがサービス名で名前解決できるようにしている。

エラー文に `localhost` が出ないため、原因に気づきにくい。
`Communications link failure` を見たら、まず**ホスト名がサービス名になっているか**を疑う。

### ② `DB_URL` を渡さなかった

```
Caused by: java.lang.RuntimeException:
  Driver com.mysql.cj.jdbc.Driver claims to not accept jdbcUrl, ${DB_URL}
```

ADR-0039 でフォールバックを外したため、渡し忘れると起動時に落ちる。
**メッセージに `${DB_URL}` がそのまま出る**ので、渡し忘れだと読み取れる。

### ③ ソースを直したのに反映されない

`docker compose up -d` は**イメージを作り直さない。** ソースを変えても動くのは古いイメージのまま。

実測（`Application.java` に1行足して試したもの）:

```
変更前のイメージID                sha256:38571af53812f4...
up（--build なし）のあと          sha256:38571af53812f4...   ← 変わらない
up --build のあと                 sha256:4e5430710954...     ← 変わった
```

**`--build` を付ける。** なお BuildKit は**ファイルの中身で**キャッシュを判定するため、
`touch` でタイムスタンプだけ変えても作り直されない。

### ④ 初期化SQLが走らない

MySQLの `MYSQL_DATABASE` による初回作成や初期化SQLは、**ボリュームが空のときだけ**実行される。
一度起動したあとは、設定を変えても走らない。

```bash
docker compose down -v      # ボリュームごと消してやり直す
```

### ⑤ DBの起動前にアプリが立ち上がる

Flywayは起動時にDBへ接続するため、MySQLが待ち受けを始める前にアプリが立つと落ちる。
`compose.yaml` では `condition: service_healthy` で待たせている。

```yaml
depends_on:
  mysql:
    condition: service_healthy
```

`depends_on` だけでは**コンテナの起動順しか保証されない**（起動＝待ち受け開始ではない）。
正しく待てていれば、起動時のログにこの順で出る。

```
Container mysql-study  Waiting
Container mysql-study  Healthy
Container app-study    Starting
```

## 切り分けの入口

| 症状 | 最初に疑うこと |
| --- | --- |
| `Communications link failure` | ホスト名がサービス名になっているか |
| `claims to not accept jdbcUrl` | 環境変数の渡し忘れ |
| 直したのに反映されない | `--build` を付けたか |
| 初期化が走らない | ボリュームに古いデータが残っていないか |
| 起動直後だけ落ちる | `condition: service_healthy` があるか |

「アプリのコードを疑う前に、**まずコンテナ側を疑う**」のが時間を無駄にしないこつ。
