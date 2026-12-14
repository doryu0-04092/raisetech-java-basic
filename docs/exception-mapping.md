# 例外とレスポンスの対応表

RaiseTech Javaコース 動画36「SpringBootでの例外処理」で作った仕組みの一覧。

**この表の目的は、`GlobalExceptionHandler`（660行）を上から追わずに
「この例外は何番になるか」「このステータスはどこから出ているか」を引けるようにすること。**

実装は `src/main/java/com/raisetech/studentmanagement/exception/GlobalExceptionHandler.java`。
判断の経緯は ADR-0016 / 0018 / 0019 / 0020 / 0024 にある。

## 対応表

| 例外 | ステータス | ログレベル | 投げる場所 | 行 |
|---|---|---|---|---|
| `MethodArgumentNotValidException` | **400** | WARN | Spring（ボディの `@Valid` 違反） | 112 |
| `TypeMismatchException` | **400** | WARN | Spring（単独パラメータの型変換失敗。**現時点では到達経路なし**） | 230 |
| `HttpMessageNotReadableException` | **400** | WARN | Spring（JSONの構文エラー・型の不一致） | 179 |
| `NoResourceFoundException` | **404** | **出さない** | Spring（ハンドラが見つからない） | 265 |
| `HandlerMethodValidationException` | **400** | WARN | Spring（パス変数・クエリの検証違反） | 145 |
| `StudentNotFoundException` | **404** | INFO | `StudentService`（更新0件・検索0件・コース更新／追加／状態更新時の生存確認） | 284 |
| `StudentCourseNotFoundException` | **404** | INFO | `StudentService.updateStudentCourse` / `updateCourseStatus`（更新0件） | 306 |
| `DuplicateEmailException` | **409** | WARN | `StudentService.verifyEmailIsNotTaken` | 328 |
| `DuplicateKeyException` | **409** | WARN | DB（一意制約違反。そのまま届いた場合） | 354 |
| `DataAccessException` に包まれた `DuplicateKeyException` | **409** | WARN | DB（MyBatisに包まれて届いた場合） | 399 |
| `DataAccessResourceFailureException` / `QueryTimeoutException` | **503** | **ERROR** | DB（接続不能・タイムアウト） | 391 |
| その他の `DataAccessException` | **500** | **ERROR** | DB（SQLの誤りなど） | 405 |

> **`StudentIdMismatchException`（400）は 2026-12-12 に削除した（ADR-0021）。**
> 更新用のリクエストクラスから `studentCourses[].studentId` を外したため、
> 親子で受講生IDが食い違うリクエストを作れなくなり、投げる条件が消えた。
> 他人のコースを書き換えられない保証は SQL の `AND student_id = #{studentId}`
> が担っており、そちらは残っている（ADR-0020 Q8 のSQL層。404）。

**ハンドラは10個。** うち5個は親クラスのメソッドの上書き（`@Override`）で、
5個が `@ExceptionHandler` を付けた新規である（2026-12-12 に `StudentIdMismatchException` 用を削除、
2026-12-14 に `handleNoResourceFoundException` と `handleTypeMismatch` を追加）。

## ログレベルの決め方

**基準は「そのログを見た運用者が何をするか」である（ADR-0027）。**

| レベル | 運用者の行動 | 言い換え |
|---|---|---|
| **ERROR** | **今すぐ調べる。アラートが鳴る** | サーバーが期待どおり動けなかった |
| **WARN** | **傾向を見る。急増したら調べる** | サーバーは正しく動いたが、何かがおかしい |
| **INFO** | 普段は見ない。障害調査のときに読む | 正常な出来事の記録 |

```
ERRORが出たとき、誰かが動くか
    ↓
動かないなら、それはERRORではない
```

### 「誰のせいか」は基準ではなく近似である

| レベル | 対象 | 近似での説明 |
|---|---|---|
| INFO | 404 | 正常な利用の一部。存在しないIDを引くのは異常ではない |
| WARN | 400 / 409 | クライアント起因。サーバーは正しく動いている |
| ERROR | 500 / 503 | サーバー側の問題。アラートの対象になる |

**この近似は9割当たるが、3つの場合にずれる**（ADR-0027）。

```
呼び出し元で変わる   404。ユーザーなら正常／内部バッチなら契約違反
頻度で変わる         401。1件なら打ち間違い／100件なら攻撃
回復の見込みで変わる  外部APIの一時失敗。リトライ中か最終失敗か
```

**特に2番目はログレベルでは原理的に表現できない。**
1件目と100件目で同じコードが走るため、同じレベルが付く。
件数で判定するには、メトリクスとアラート条件という別の仕組みが必要である。

### 量に関係なく確定しているもの

| 項目 | 決定 |
|---|---|
| 404 | **INFO** |
| 500 / 503 | **ERROR** |
| **クライアント起因をERRORに混ぜない** | **禁止** |

**クライアント起因のものを ERROR に混ぜると、ERROR の件数で異常を検知できなくなる。**
404 を WARN 以上にすると、存在しないIDを叩かれるだけでログが汚れる。

### 400 と 409 は「決まっていない」

**現状はWARNだが、その根拠は「クライアントが1つしかない」という状況にすぎない。**
厳密に基準を当てるとどちらもINFO寄りである（誰も動かない）。
判断には想定クライアント数と想定リクエスト量が必要で、どちらも未定義である。
ADR-0027 の「記録だけ残すもの」に保留として記録してある。

### この基準は現時点では半分しか機能しない

```
監視システム  無い
アラート      無い
当番          無い
```

**鳴らす先が無いため、ERRORとWARNを分ける実務的な意味が成立していない。**
検証できるのは「ERRORを汚さない」の1点だけである（ERROR件数で測れる）。
詳細は ADR-0027 を参照。

## 409 が3行ある理由

**同じ「メールアドレスの重複」が3つの経路で届く。**

```
① DuplicateEmailException          アプリが数えて気付いた      → 通常はここ
② DuplicateKeyException            DBの制約が止めた（素のまま）  → ①をすり抜けた場合
③ DataAccessException に包まれた ②  MyBatisが包んで投げた       → 同上
```

**① は安全装置ではない。** 数えてから書き込むまでの間に別のリクエストが入ると、
両方が「0件」を見て両方とも書き込みに進む（check-then-act）。
**この隙間はアプリ側では塞げない。最後の砦はDBの一意制約である**（ADR-0020 Q13）。

②と③を分けているのは、**ログの文言でどちらの経路を通ったか分かるようにするため。**

```
② 「一意制約違反。サービス層のチェックをすり抜けた」
③ 「一意制約違反。包まれた状態で届いた」
```

### ③ が必要な理由（ここが一番つまずきやすい）

**`@ExceptionHandler` の型一致は2段階で動く。**

```
段階①  例外自身の型で探す          ← ここで見つかったら原因チェーンは一切見ない
段階②  見つからなければ getCause() をたどる
```

`DataAccessException` のハンドラがあるため、`MyBatisSystemException`（= `DataAccessException` の一種）
に包まれた `DuplicateKeyException` は**段階①で `handleDataAccess` に取られる。**

```
包まれて届いた場合
  handleDuplicateKey は呼ばれない → 500 / ERROR になっていた
```

そのため `handleDataAccess` の中で**自分で原因チェーンをたどっている**（ADR-0024）。

```java
if (hasCause(e, DuplicateKeyException.class)) {   // 自分でたどる
```

**実測で確認済み。**

| | ステータス | ログレベル |
|---|---|---|
| チェーンをたどる前 | 500 | ERROR |
| たどった後 | **409** | **WARN** |

## レスポンスの形

全て RFC 9457 の `ProblemDetail` で返す。

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "指定されたIDの受講生が見つかりません: abc",
  "instance": "/student/abc",
  "requestId": "a1b2c3d4",
  "timestamp": "2026-11-23T12:34:56.789Z"
}
```

| 項目 | 中身 |
|---|---|
| `detail` | **クライアントに見せてよい文言のみ。** 固定文またはバリデーションのメッセージ |
| `instance` | リクエストパス |
| `requestId` | ログと突き合わせる識別子（UUIDの先頭8文字）。入口の `RequestIdFilter` が採番する（ADR-0030）。**同じ値がレスポンスヘッダー `X-Request-Id` にも入る** |
| `timestamp` | 発生時刻 |

### 5xx で絶対に出さないもの

**例外メッセージ・クラス名・スタックトレース・SQL・テーブル名・ファイルパス。**

```
レスポンス  "サーバー内部でエラーが発生しました。"（固定文）+ requestId
ログ        例外の全文 + requestId
```

**この2つを requestId でつなぐ。** 調査に必要な情報はログ側にだけ置く。

## リクエストIDとアクセスログ（ADR-0030）

`requestId` を採番するのは `GlobalExceptionHandler` ではなく、入口の
`web/RequestIdFilter`（`OncePerRequestFilter`、`HIGHEST_PRECEDENCE`）である。

```
リクエスト受付
  → MDC に requestId を入れる + X-Request-Id ヘッダーに入れる
  → INFO 受付 GET /studentList
      → （処理。例外が起きれば GlobalExceptionHandler のログもこのIDが付く）
  → INFO 完了 GET /studentList -> 200 (12ms)
  → finally で MDC から削除
```

| | 値の置き場 |
|---|---|
| 成功・失敗を問わず | レスポンスヘッダー `X-Request-Id` |
| 失敗時のみ | レスポンスボディの `requestId` |
| 全ログ行 | `logging.pattern.correlation=[%X{requestId:-}]` により先頭に `[xxxxxxxx]` |

**ハンドラ側はIDを発行しない。** `MDC.get()` で読むだけなので、ログの第1引数に
IDを渡し忘れて1行だけ追跡不能になる、という事故が構造的に起きなくなった。

**Filter を通らない経路では `requestId` が null になる。** 起動時のログや、
Tomcat がアプリに渡す前に弾いたリクエストが該当する（ADR-0030「この仕組みでも追えないもの」）。

**クライアントが送った `X-Request-Id` は読まない。** 前段のプロキシが付けた値か
攻撃者が付けた値かをサーバー側で区別できないため（ADR-0030）。
動画46〜49（EC2・RDS・ELB）で構成が変わった時点で再検討する。

### 実測（2026-12-14、ポート8081・MySQL 8.4 稼働下）

| 確認したこと | 結果 |
|---|---|
| 起動時ログの相関欄 | `[]`。`requestId_IS_UNDEFINED` にはならない（`:-` が効いている） |
| 200 のヘッダー | `X-Request-Id: f8780d76`。**ボディには入らない**（ADR-0030 決定5） |
| 200 のログ行 | 受付・SQL6行・完了の**8行すべてに同じID** |
| 404 / 409 / 400 のヘッダーとボディ | 4件とも**完全一致** |
| 所要時間 | 完了ログに `(69ms)` など |
| **スレッドの使い回し** | keep-alive で `nio-8081-exec-4` が2件処理。**IDは混ざらず各8行に分離** |
| **未処理の例外（500）** | 完了行を出さず `中断` を ERROR で出す。**スタックトレースにIDが付く** |

**ハンドラ以外のログにもIDが付いた。** これが `errorId` 方式との決定的な差である。

```
[nio-8081-exec-1] [f8780d76] c.r.s.web.RequestIdFilter        : 受付 GET /studentList
[nio-8081-exec-1] [f8780d76] c.r.s.r.S.searchStudentList      : ==>  Preparing: SELECT * FROM students WHERE is_d...
[nio-8081-exec-1] [f8780d76] c.r.s.r.S.searchStudentList      : <==      Total: 8
[nio-8081-exec-1] [f8780d76] c.r.s.r.S.searchStudentCourseList: <==      Total: 13
[nio-8081-exec-1] [f8780d76] c.r.s.web.RequestIdFilter        : 完了 GET /studentList -> 200 (69ms)
```

**MyBatis が出した SQL のログにIDが付いている。** `grep <id>` だけで、そのリクエストが
どのSQLを何件返したかまで追える。`errorId` は第1引数に手渡す方式だったため、
ライブラリのログには原理的に付けられなかった。HikariCP と Hibernate Validator の
ログ行にも同じく付くことを確認した。

### ログに出す値は forLog を通す（ログ偽造の防止）

**ログは改行で1件を区切る。** クライアント由来の値に改行が混ざると、1件が2件に見える。
2026-12-14 に実測したところ、**認証不要のGET 1本で本物と区別できない行を作れた。**

```
送ったもの
GET /student/x%0A2026-12-14T21:00:00.000+09:00  WARN 99999 --- [nio-8081-exec-9] [deadbeef]c.r.s.FAKE : 偽造したログ行

出たもの（修正前）
2026-12-14T20:12:13+09  WARN 25732 --- [nio-8081-exec-1] [666e23a4]...GlobalExceptionHandler : 検証に失敗...
2026-12-14T21:00:00.000+09  WARN 99999 --- [nio-8081-exec-9] [deadbeef]c.r.s.FAKE  : 偽造したログ行: ...
                                                          ↑ 偽のID。本物と区別できない
```

偽のタイムスタンプ・PID・スレッド名、そして**偽のリクエストID**まで付く。
ADR-0030 が作ろうとしている追跡記録そのものを書き換えられる状態だった。

入口は3箇所あり、いずれも `GlobalExceptionHandler` がクライアント由来の値を
無加工でログに入れていた箇所である。

| 場所 | ログに入れていた値 | 必要なもの |
|---|---|---|
| `allViolationsForLog(HandlerMethodValidationException)` | デコード済みのパス変数 | GET 1本 |
| `allViolationsForLog(BindingResult)` | 弾かれた値そのまま | `@Size` 超過の文字列に改行 |
| `handleHttpMessageNotReadable` | Jackson のメッセージ | 壊れたJSON |

**`forLog(Object)` を1つ作り、3箇所ともこれを通す形にした。** 制御文字を `_` に置き換え、
200文字で切る。切るのは、検証違反の値が長さ制限を超えて届くため
（1リクエストでログを膨らませられる）。

**各箇所で個別に対処しないのは、ログを新しく足す人が1箇所だけ忘れるのを防ぐため。**

#### 仕組みで保証する方法（現時点では採らない）

`forLog` は呼び出し側の規律に依存する。**出力をJSONにすれば、エンコーダが値を
必ず `"` で囲んで `\n` にエスケープするため、偽造は構造的に不可能になる。**
Spring Boot 4.1.2 に同梱されており、設定1行で切り替わる（jar内に存在を確認済み）。

```properties
logging.structured.format.console=ecs
```

**今は入れない。** 理由は3つ。

- ログを機械が読んでいない（監視ツールも通知も未導入）。偽造行は人が見れば気づける
- 開発中の読みやすさが落ちる。1行が長大なJSONオブジェクトになる
- `forLog` で実害（偽造・長さ）は塞いだ

**見直す引き金**: ログを機械が読み始めたとき。具体的には
「ERRORが出たら通知」の設定、ログのファイル出力や外部サービスへの送信、
CIでのログ解析のいずれか。動画51以降で現実になる見込み。
そのときは本番だけJSON、開発はプレーンテキストというプロファイル分けになるため、
ADRを1本立てること。

#### 「Springが防いでくれる」ではない

**安全な道具が用意されていて、その隣に危険な道具も置いてある。選ぶのは書く側である。**

| 層 | 安全な側 | 危険な側 | 誰が選ぶか |
|---|---|---|---|
| SQL | `#{}` | `${}` | **書く人** |
| HTML | `th:text` | `th:utext` | **書く人** |
| JSONの出力 | Jackson が自動 | — | 自動 |
| HTTPヘッダー | Tomcat が改行を拒否 | — | 自動 |
| **ログ** | **無い** | — | **書く人** |

判断基準は1つ。**出力先の「形」が仕様で決まっていれば自動、決まっていなければ手動。**
ログだけは形が決まっていないため、誰も代わりにやらない。

実測（2026-12-14）: mapper XML の `${}` は0件・`#{}` は33件、
テンプレートの `th:utext` は0件・`th:text` は12件。
**守られているのはそう書いてきたからであり、Springが保証したからではない。**
SQLは ADR-0012 に方針がある。ログには方針が無かったため漏れていた。

修正後の実測: 行頭が本物のタイムスタンプでない行は**0件**。攻撃文字列は
`id=x_2026-12-14T21:00:00...` のように改行が `_` になり、1行に収まった。

**`RequestIdFilter` 側は元から安全だった。** ログに入れているのは `getRequestURI()` で、
パーセントエンコードされたままの生のパスのため `%0A` は4文字のまま残る。
`getServletPath()` / `getPathInfo()` / `getParameter()` はデコード済みであり、
差し替えると偽造の入口になる。コード側にコメントで明示した。

#### `MDC.remove` を外しても、現状のアプリでは漏れが観測できない

後始末を削除した状態で keep-alive により同一スレッド（`nio-8081-exec-1`）に
2リクエストを乗せたが、**挙動は削除前と同一**だった。

理由は、各リクエストの先頭で `MDC.put` が古い値を上書きするためである。
Tomcat のスレッドはリクエスト処理中しかログを出さないため、
上書きより前にログが出る瞬間が存在しない。

**つまり `RequestIdFilterTest` の後始末2件は、現時点では到達不能な事故を守っている。**
到達するのは次のいずれかを入れたときである。

- `@Async` / `CompletableFuture`（別スレッドに移るためMDCが引き継がれない）
- `@Scheduled`（Filterを通らないスレッドでログを出す）
- `shouldNotFilterErrorDispatch()` を `false` にする

**テストは残す。** 今は空振りでも、上記を入れた瞬間に意味を持ち、
そのときに「なぜ消すのか」を思い出す手がかりがテスト名として残る。

## 自作例外が4つとも非検査例外である理由

**ロールバックではない**（ADR-0028）。`@Transactional` の既定のロールバック対象が
`RuntimeException` と `Error` だけであることは事実だが、
`@Transactional(rollbackFor = Exception.class)` を付ければ検査例外でも巻き戻る。

**本当の理由は、この表そのものにある。**

```
この表の「ステータス」の列を見ると、
どの例外も「決まったステータスを返す」以外にやることが無い
      ↓
呼び出し元に回復の分岐が無い
      ↓
扱いを強制しても throws が増えるだけ
```

| | 言語仕様が強制すること | 使い分けの意図 |
|---|---|---|
| **検査例外** | 宣言か `catch` が必須 | 呼び出し元に**別の正常な分岐がある** |
| **非検査例外** | 何も要求しない | 呼び出し元に**分岐が無い** |

**注意: 非検査例外は「処理を終了する」という意味ではない。**
投げた層は打ち切られるが、`GlobalExceptionHandler` が受け取って
レスポンスを組み立てるという**別の正常な仕事**に変わる。
`DataIntegrityViolationException`（非検査）を捕まえて409に変換している処理は、
非検査例外から回復している例である（ADR-0024）。

**この選択で失っているもの。** 検査例外ならシグネチャに `throws` が現れ、
呼び出し元は例外の経路を忘れられない。非検査例外ではそれが型に現れないため、
**この表を読まないと分からない。** ADR-0025 の順序（型 > ドキュメント）に反した形で、
穴が埋まるのは `src/test` ができてからである。

## 壊れたJSONの400（2026-12-12 実測）

> **この節の `errorId` は 2026-12-14 に `requestId` へ置き換わった（ADR-0030）。**
> 以下は置き換え前の実測記録であり、当時の値のまま残す。仕組みは変わったが、
> 「固定文言しか返さない」「ログと突き合わせられる」という結論は変わっていない。

`handleHttpMessageNotReadable` を上書きする前は、400と `ProblemDetail` は返っていたが
`errorId`・`timestamp`・`instance` が無く、ログが1行も出ていなかった。
突き合わせる相手が存在しないため「400が返った」以上のことが調査できなかった（Issue #3）。

ポート8081で起動し、`POST /registerStudent` に4パターン送った結果。

| 送った内容 | ステータス | detail | ログ |
|---|---|---|---|
| 配列の閉じ括弧が無い | 400 | 固定文言 | WARN 1件 |
| `studentCourses` が配列でなくオブジェクト | 400 | 固定文言 | WARN 1件 |
| JSONですらない文字列 | 400 | 固定文言 | WARN 1件 |
| プロパティ名の位置に `,` | 400 | 固定文言 | WARN 1件 |

4件とも `Content-Type: application/problem+json`、`instance: /registerStudent`、
`errorId` 8文字、`timestamp` がISO-8601で付いた。`detail` は4件とも同じ固定文言で、
Jacksonのメッセージ・クラス名・行番号・送った本文の断片はいずれも含まれなかった。
`errorId` はレスポンスとログで一致した。

**副産物: Jackson 3 は既定で `StreamReadFeature.INCLUDE_SOURCE_IN_LOCATION` が無効である。**
ログの `at [Source: ...]` が `REDACTED` になり、本文そのものは出ない。
ただし**解釈できなかったトークンは例外メッセージ本体に入る**（実測で
`Unrecognized token 'これはJSONではない'` が出た）。本文の断片がログに残り得る点は
`allViolationsForLog` と同じ扱いで、レスポンス側には出さないことで担保している。

**自動テストは 2026-12-14 に実装した（Issue #2 の残り2件）。** `StudentControllerTest` の G群で
4パターンを固定している。レスポンスに Jackson のメッセージ・行番号・列番号・
送った本文の断片が出ないことも併せて検証した。

## 存在しないURLの404（Issue #5）

**上書きしないと、他の4xxと応答の形が揃わない。**
親クラスの `handleNoResourceFoundException` の既定実装は `handleExceptionInternal` に
`body = null` を渡しており、その場合は `ErrorResponse` の既定 ProblemDetail が使われる
（`ResponseEntityExceptionHandler.java:630`）。

```
上書き前
{"detail":"No static resource nonexistent.","instance":"/nonexistent",
 "status":404,"title":"Not Found"}
         ↑ requestId も timestamp も無い。文言が英語で、静的リソース処理の存在を明かす

上書き後（2026-12-14 実測）
{"detail":"指定されたURLは存在しません。","instance":"/nonexistent",
 "status":404,"title":"Not Found","requestId":"53744dd0","timestamp":"..."}
```

**メソッド名は `handleNoResourceFound` ではなく `handleNoResourceFoundException` である。**
Issue #5 の本文は前者と書いていた。`@Override` を付けていなければ気づかずに
既定実装が動き続けるため、名前の取り違えは静かに失敗する。

### この経路だけログを出さない

他の8ハンドラと違い、ここは `LOG` を呼ばない。メソッドとパスは `RequestIdFilter` の
アクセスログが既に記録しており（ADR-0030 決定2）、重ねても運用者の行動が変わらないため
（ADR-0027 の基準）。存在しないURLに「なぜ」は無く、アクセスログ以上の情報が出せない。

### パスは文言に入れない

ADR-0020 Q1 は「検証を通った値は文言に入れてよい」としているが、
**このパスは検証を通っていない**ため対象外である。`instance` には入るが、
そちらはパーセントエンコードされたまま（`<script>` → `%3Cscript%3E`）になる。

### `../` を含むパスは Tomcat が先に弾く（Issue #5 本文の訂正）

Issue #5 は `/student/../../etc/passwd` が404になると記録していたが、
**それは MockMvc での実測値だった。** 本物の Tomcat は 400 の HTML を返し、
アプリには届かない（2026-12-14 実測）。`X-Request-Id` も付かない。
**MockMvc には本物の Tomcat が無いため、コネクタ層の挙動は観測できない。**

## 検索条件の型変換エラー（ADR-0033）

`?ageFrom=abc` のように、数値の項目に数値でない値が来た場合の扱い。

### どのハンドラが受けるか

**`handleTypeMismatch` ではない。** 検索条件はオブジェクトに束縛するため、
型変換の失敗は `MethodArgumentNotValidException` の中の項目エラーになる。

```
?ageFrom=abc
  → StudentSearchCondition への束縛で失敗
  → BindingResult に FieldError が1件（isBindingFailure() == true）
  → MethodArgumentNotValidException
  → handleMethodArgumentNotValid が受ける
```

`handleTypeMismatch` に来るのは非Stringの `@RequestParam` や `@PathVariable` だが、
**現時点ではそのようなパラメータが1つも無い**ため到達経路が無い。
到達しないと分かっていて上書きを残しているのは、1つ足した時点で漏れるため。

### 生の値がレスポンスに出ていた（2026-12-14 実測）

`FieldError#getDefaultMessage()` に入っているのは Spring が組み立てた英語の文言で、
**クライアントが送った値がそのまま埋まっている。**

```
GET /students?ageFrom=SECRET値

変更前（実測）
{"detail":"Failed to convert property value of type 'java.lang.String' to required
           type 'java.lang.Integer' for property 'ageFrom'; For input string: \"SECRET値\"",
 "instance":"/students","status":400,"title":"Bad Request",
 "requestId":"aa3cefec","timestamp":"..."}

変更後
{"detail":"検索条件の値の形式が正しくありません。",
 "instance":"/students","status":400,"title":"Bad Request",
 "requestId":"...","timestamp":"..."}
```

`requestId` と `timestamp` は元から付いていた。漏れていたのは文言の中身だけである。
存在しないURLの404（Issue #5）とは不足している箇所が違う。

### 直し方

レスポンスとログの両方で同じ差し替えを通す。`messageOf(FieldError)` に切り出した。

```java
private String messageOf(FieldError fieldError) {
  return fieldError.isBindingFailure() ? MESSAGE_TYPE_MISMATCH : fieldError.getDefaultMessage();
}
```

`isBindingFailure()` は「値を型に変換できなかった」違反で true になる。
`@Size` などの制約違反では false なので、こちらの文言はそのまま使われる。

| 呼び出し元 | 用途 |
| --- | --- |
| `firstMessage(BindingResult)` | レスポンスに返す1件 |
| `allViolationsForLog(BindingResult)` | ログに出す全違反 |

**項目名も返さない。** クライアントが送ったパラメータ名であり、未知の名前が
そのまま返る。どの項目かはログで追える。

### ログ側にも同じ値が生のまま出ていた（2026-12-14 実測）

**レスポンスを直しただけでは足りなかった。**

`allViolationsForLog` は拒否された値を `forLog` に通すが、
その隣に既定のメッセージを連結していた。既定のメッセージには同じ値が
**生のまま入っている**ため、`forLog` を通した値と通していない値が
同じ行に並んでいた。

```
GET /students?isDeleted=yes%0A2026-12-14%20WARN%2099999%20---%20%5Bdeadbeef%5D%20FORGED%0D%09X
```

```
リクエストの検証に失敗（1件） GET /students: isDeleted=[yes_2026-12-14 WARN ... FORGED__X] Failed to convert ... Invalid boolean value [yes
2026-12-14 WARN 99999 --- [deadbeef] FORGED
	X]
```

前半は `forLog` が改行を潰しているが、後半は本物の改行を含む偽造行になる。
認証の無い `GET` 一本でログ行を1行足せる状態だった。

`forLog` の200文字打ち切りも同じ理由で効かず、3000文字で**3441文字**のログ行が出た。
`ageFrom` / `ageTo` / `isDeleted` は数値・真偽値のため `@Size` が効かず、
長さを縛るものが `forLog` しか無い。

**この経路が新しい理由。** 束縛の失敗（`isBindingFailure()`）は、
クエリパラメータをオブジェクトで受け取るまで発生しなかった。
他の項目はすべて `@RequestBody`（型エラーは Jackson が投げ、
`handleHttpMessageNotReadable` が `forLog` を通す）か、
`String` のパス変数（変換が起きない）である。

既存のログ偽造テストはパス変数とリクエストボディしか通っていない。
クエリパラメータ経由の改行と長さのテストを追加した。

### `handleTypeMismatch` に `@Override` を付けた

到達経路が無いまま残す以上、署名がずれて親の既定が静かに復活すると気付けない。
`@Override` を付けておけば、そのときコンパイルで落ちる。
親の既定は `"Failed to convert '" + ex.getPropertyName() + "' with value: '" + ex.getValue() + "'"`
を返すため、復活すると同じ漏れが戻る。

## この表の更新ルール

1. **`@ExceptionHandler` を追加・削除・変更したら、同じPR内でこの表も更新する。**
2. 行番号がずれるため、**実装を直したら行番号も直す。** 現在の一覧は次で取れる。

   ```bash
   grep -n "@ExceptionHandler\|@Override" \
     src/main/java/com/raisetech/studentmanagement/exception/GlobalExceptionHandler.java
   ```
3. **ログレベルを決めるときは ADR-0027 の基準に照らす。** 個別に決めない。
   問いは1つで、**「このログを見た運用者は何をするか」**である。
   動かないならERRORではない。
4. **「誰のせいか」で迷ったら、それは近似が通用しない場合である。**
   呼び出し元・頻度・回復の見込みのどれかが絡んでいる。ADR-0027 を読む。
5. **新しい自作例外を足すときは、非検査例外にする判断を ADR-0028 の問いに照らす。**
   問いは「呼び出し元は別の正常な処理に進めるか」である。
   進めるなら検査例外を検討する。進めないなら非検査例外にする。
