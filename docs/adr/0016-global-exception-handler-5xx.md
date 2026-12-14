# ADR-0016: 例外処理を @RestControllerAdvice に集約し、まず5xxのみを実装する

- **ステータス**: 一部置換（ADR-0018, ADR-0019, ADR-0030 により。`errorId` は ADR-0030 で `requestId` に置き換わり、採番が入口のFilterに移った。catch-all の削除・形式混在の許容・原因チェーンに関する理由記述が変更点。503の振り分け・継承の必須性・ProblemDetail の採用は有効）
- **日付**: 2026-11-19
- **関連**: ADR-0006, ADR-0009, ADR-0013

## 文脈

動画36「SpringBootでの例外処理」に着手する。
これまで例外ハンドラは1つも存在せず、想定外の例外はSpring Bootの既定の挙動に任せていた。

例外には性質の異なる2種類がある。

| | 業務例外 | サーバー側の失敗 |
|---|---|---|
| 性質 | 想定している異常 | 想定外。または外部依存の障害 |
| 投げる場所 | サービス層に集まる | どこからでも発生する |
| HTTP | 4xx | 5xx |
| クライアントに詳細 | 見せる | **隠す** |

後者は業務ロジックに依存せず定型的に書けるため、**先に5xxだけを実装する。**
4xxは、どこで何を投げるべきかの洗い出しを行ってから着手する。

## 決定

`exception/GlobalExceptionHandler` を `@RestControllerAdvice` として追加し、
**`ResponseEntityExceptionHandler` を継承**して、**`ProblemDetail`（RFC 9457）** で返す。

扱う範囲は以下の2つ。

| 例外 | ステータス | 理由 |
|---|---|---|
| `DataAccessException`（接続不能・タイムアウトが原因） | **503** | 時間をおけば回復しうる。再試行の可能性を伝える |
| `DataAccessException`（上記以外） | 500 | 再送しても結果が変わらない |
| `Exception`（その他すべて） | 500 | 最後の砦。原則としてバグ |

### `ResponseEntityExceptionHandler` の継承は必須

**継承せずに `@ExceptionHandler(Exception.class)` だけを置くと、既存の4xxが全部500に化ける。**

コントローラーのアドバイス（`ExceptionHandlerExceptionResolver`）は
`DefaultHandlerExceptionResolver` より先に動くため、Spring MVC が投げる例外
（`MethodArgumentNotValidException`、`HttpMessageNotReadableException` など）を
catch-all が先に拾ってしまう。

親クラスがそれらを個別に受け持つことで、より具体的なハンドラとして優先される。

### レスポンス形式は ProblemDetail

親クラスが4xxに対して `ProblemDetail` を返すため、5xx側も揃える。
形式が混在すると、クライアントがエラーの種類ごとに分岐する必要が生じる。

### errorId を必ず付ける

```json
{"detail":"サーバー内部でエラーが発生しました。","instance":"/student/xxx",
 "status":500,"title":"Internal Server Error",
 "errorId":"640c5550","timestamp":"2026-11-19T14:26:31.391154100Z"}
```

**これが無いと「500が返った」という報告からログの該当箇所を特定できない。**
口頭やチャットで伝えられる長さにするため、UUIDの先頭8文字のみを使う。

ログ側には同じ errorId とスタックトレース全体を出力する。

### クライアントに返さないもの

例外のメッセージ・クラス名・スタックトレース・SQL・テーブル名・ファイルパスは**一切含めない。**
内部構造が漏れると攻撃の下調べに使われる。詳細はログにのみ出す。

## 実測で判明したこと

### 1. MyBatis が例外を包むため、型での振り分けができない

DBを停止してリクエストを送った際の例外チェーン:

```
org.mybatis.spring.MyBatisSystemException
  └ CannotGetJdbcConnectionException        ← 本来503にしたい型
      └ SQLTransientConnectionException
          └ CommunicationsException
              └ java.net.ConnectException
```

`@ExceptionHandler(DataAccessResourceFailureException.class)` を置いても**一致しない。**
`MyBatisSystemException` は `UncategorizedDataAccessException` の系列であり、別の枝にある。

> **※ 訂正（ADR-0019）。上の2行および直前の見出しは誤り。**
> 狭い型のハンドラを**単独で**置けば、`MyBatisSystemException` に包まれていても
> 原因チェーン経由で一致する（実測で503を確認）。
> Springの型一致は「①例外自身の型 → 見つからなければ ②原因を再帰的に」の2段構え。
> 真因は下の段落のとおり、**広い型のハンドラを併記したこと**である。
> なお原因経由で一致した場合、ハンドラの引数には原因側の例外が渡る。

さらに **Springは例外自身の型で一致するハンドラが見つかると、原因チェーンを辿らない。**
`DataAccessException` のハンドラが先に一致するため、包まれた中身は見られない。

**対応**: `DataAccessException` のハンドラ内で原因チェーンを自分で辿り、
`DataAccessResourceFailureException` または `QueryTimeoutException` が含まれるかで分岐する。
自分自身を原因に持つ例外があるため、ループには無限ループ対策を入れている。

### 2. DB停止時、レスポンスまで30秒かかる

HikariCPの `connection-timeout` の既定値が30000msのため、
接続プールが枯渇した状態で30秒待ってから503が返る。

```
HTTP 503 / 経過: 30.110708秒
```

**この間スレッドが占有される。** 障害時にリクエストが積み上がると枯渇しうる。
`spring.datasource.hikari.connection-timeout` の短縮は未実施（残る課題）。

## 影響

**全エンドポイントのエラーレスポンス形式が変わった。**

```
変更前: {"timestamp":"...","status":400,"error":"Bad Request","path":"..."}
変更後: {"detail":"Invalid request content.","instance":"/registerStudent",
         "status":400,"title":"Bad Request"}
```

Content-Type も `application/json` から `application/problem+json` に変わる。

### 検証結果（ポート8081で実測）

| テスト | 結果 |
|---|---|
| バリデーション違反（name欠落） | **400**（500に化けていない） |
| 壊れたJSON | **400** |
| 存在しないURL | **404** |
| 存在しないIDの取得 | **500** + errorId |
| DB停止中のリクエスト | **503** + errorId（30.1秒） |
| 正常系の一覧取得 | **200**（11件、データ不変） |

ログ側では errorId でスタックトレースと発生行まで追跡できることを確認した。

## 残る課題

- ~~**4xx（業務例外）が未実装。** どこで何を投げるかの洗い出しを先に行う~~
  — **2026-11-22〜23 に実装済み**（ADR-0020。23項目の決定を段階0〜7で実装）
- ~~`DataIntegrityViolationException`（一意制約違反など）がクライアント起因なのに500に入っている。
  4xx（409想定）への振り分けは4xxの設計時に行う。コードにTODOを残した~~
  — **2026-11-22 に409へ振り分けた**（ADR-0020 Q14・段階5）。
  ただし対象は `DuplicateKeyException`（一意制約違反のみ）に絞った。
  `DataIntegrityViolationException` は NOT NULL 違反や外部キー違反も含み、
  それらは値を変えても通らないため409にしてはならない
- ~~**バリデーションの詳細がクライアントに届かない。**
  `detail` は `"Invalid request content."` の固定文で、どの項目が違反したかが分からない。
  親クラスの `handleMethodArgumentNotValid` を上書きして項目情報を載せる必要がある（ADR-0013関連）~~
  — **2026-11-19 に解決**（ADR-0017）。違反1件分の日本語メッセージを `detail` に入れる
- `spring.datasource.hikari.connection-timeout` の調整は未実施
- `ProblemDetail` の `type` に自前のURIを割り当てていない（既定の `about:blank` のまま）
