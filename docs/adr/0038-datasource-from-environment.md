# ADR-0038: DB接続先は環境変数で差し替え、認証情報にフォールバックを置かない

- **日付**: 2026-12-17
- **ステータス**: 承認
- **関連**: ADR-0010（既知の未対応事項）, `docs/pre-production-checklist.md`

## 背景

動画47でAWS RDSを、動画48でロードバランサーを構築し、アプリをEC2上で動かす段階に入った。
接続先がローカルのDockerコンテナだけで済む前提が崩れたため、
以前から「RDSを使う前に対応する」と記録していた2件の期限が来た。

変更前の `application.properties` は次の状態だった。

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/raisetech?characterEncoding=UTF-8
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD:root}
```

問題は2つある。

**接続先がローカル固定。** `localhost` は「アプリ自身が動いている機械」を指す相対的な書き方で、
EC2上で動かすとMySQLが存在しないEC2自身を探しにいく。Flywayが起動時に接続するため、
アプリは待ち受けを始める前に落ちる。

**認証情報にフォールバックがある。** `:` の後ろは環境変数が無いときに使われる既定値で、
ローカルの使い捨てコンテナが相手なら手間を省く仕掛けとして機能していた。
RDSが相手になると、渡し忘れたときに**黙って `root` で接続を試みる**動きに変わる。

## 決定

### 1. 認証情報にフォールバックを置かない

```properties
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
```

渡し忘れたまま起動すると、プレースホルダーが解決されず**文字列のまま**接続に使われ、
次のエラーで停止する。

```
Access denied for user '${DB_USERNAME}'@'172.18.0.1' (using password: YES)
```

`Could not resolve placeholder` という形では落ちない。
`@ConfigurationProperties` の束縛は解決できないプレースホルダーを素通しするためである。
ただしエラー文に `${DB_USERNAME}` がそのまま出るので、
**「環境変数が渡っていない」ことは読めば分かる**。`root` に化けて原因が隠れるよりは良い。

### 2. 接続URLは `DB_URL` で上書きでき、既定値はローカルに残す

> **この決定は ADR-0039 で置き換えた（2026-12-18）。**
> 現在は `${DB_URL}` で、既定値を置いていない。`localhost` の値は `.env.example` に移した。
> 引き金は「見直す引き金」の3本ではなく、`.env` の仕組みによって既定値が不要になったことと、
> 動画52で `.bash_profile` を使う場合にこの既定値が生き返ると分かったことである。

```properties
spring.datasource.url=${DB_URL:jdbc:mysql://localhost:3306/raisetech?characterEncoding=UTF-8}
```

認証情報と扱いを変える。**URLは秘密情報ではなく、誤った既定値のまま動き続ける危険が無い**ためである。
`localhost` を向いたまま別の環境で起動すれば、接続できずにその場で落ちる。
黙って別のDBを書き換えてしまう事故は起きない。

### 3. ローカル開発は `.env` から渡す

決定1により、ローカルでも毎回 `DB_USERNAME` と `DB_PASSWORD` の指定が要る。
ファイルから読めるようにして手間を戻す。

```properties
spring.config.import=optional:file:./.env[.properties]
```

`optional:` を付けているので、**`.env` が無くても起動処理は止まらない**。
CIや本番では環境変数そのものを使う。

`.env` は Issue #29 で `.gitignore` 済み。記入例として `.env.example` を追跡対象に置く。

## 影響

- ローカル開発には `.env` の作成が必要になる。`cp .env.example .env` の1回だけ。
- EC2上では環境変数で3つとも渡す。ファイルの変更は不要。
- テストは影響を受けない。`@MybatisTest` と `@WebMvcTest` のスライスしか無く、
  `spring.datasource.username` を解決する経路が通らない（274件とも変更前後で通過を確認）。

## 却下した案

### `application.properties` をRDS向けに直接書き換える

ローカルで動かなくなる。環境ごとにファイルを差し替える運用は、
取り違えたときに**本番のDBへローカルのつもりで接続する**事故につながる。

### プロファイル（`application-prod.properties`）で分ける

接続先が2つだけの現状では、ファイルが増えるわりに得るものが無い。
環境変数での上書きで足りる。接続先が3つ以上に増えたら再検討する。

### 起動時に環境変数の有無を検査するコードを足す

`Could not resolve placeholder` の形で明確に落とすには、`@Value` を持つBeanを別途用意するなどの
作り込みが要る。決定1のエラー文で原因は読み取れるため、検証専用のコードは置かない。

### URLにもフォールバックを置かない

ローカル開発で `DB_URL` の指定が毎回必要になる。
URLは秘密情報ではなく、既定値のまま走っても害が無いため、利便を取る。

## 見直す引き金

- 接続先が3つ以上（ローカル・ステージング・本番など）に増えたとき。プロファイルを再検討する。
- 認証情報をAWS Secrets ManagerやSSMパラメータストアから取る構成に移すとき。
  `.env` と環境変数の使い分けを定義し直す。
- 環境変数の渡し忘れを実際に踏んで、エラー文から原因に辿り着けなかったとき。
  起動時の検査を足す判断に変える。
