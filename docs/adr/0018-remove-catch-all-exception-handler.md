# ADR-0018: 想定外の例外を拾う catch-all ハンドラを削除し、503の振り分けだけを残す

- **ステータス**: 承認
- **日付**: 2026-11-20
- **関連**: ADR-0016（一部置換）, ADR-0017

## 文脈

ADR-0016 で `@ExceptionHandler(Exception.class)` を「最後の砦」として置いた。
その後、**それが本当に必要だったのかという疑義が出た。**

> 自動的に書かなかったとしても500番台として扱われるし、
> 何のエラーだったのかはログを見れば分かる状態になっているのではないか

**主張の是非を実測で確認した。** `@RestControllerAdvice` を一時的に無効化し、
同じリクエストを投げて挙動を比較した。

### 実測結果（ハンドラ無しの状態）

| 項目 | ハンドラ無し | ADR-0016のハンドラ有り |
|---|---|---|
| NPEのステータス | **500** | 500 |
| NPEのボディ | `{"timestamp","status":500,"error":"Internal Server Error","path":"..."}` | ProblemDetail + errorId |
| **内部情報の漏洩** | **無し**（例外メッセージもクラス名も出ない） | 無し |
| **ログのスタックトレース** | **ERROR で全文出る** | ERROR で全文出る |
| 検証違反 | 400 | 400 |
| DB停止時 | **500** | **503** |

ハンドラ無しでもTomcatが出していたログ:

```
ERROR o.a.c.c.C.[.[.[/].[dispatcherServlet] : Servlet.service() for servlet
  [dispatcherServlet] ... threw exception [Request processing failed:
  java.lang.NullPointerException: Cannot invoke "Student.getId()"
  because "student" is null] with root cause
java.lang.NullPointerException: ...
	at com.raisetech.studentmanagement.service.StudentService.searchStudent(StudentService.java:93)
```

**「500になる」「ログを見れば分かる」「内部情報は漏れない」の3点は、
ハンドラを書く前から既に成立していた。**

さらに検証違反のログは、**既定の `DefaultHandlerExceptionResolver` の方が情報量が多かった。**

```
WARN DefaultHandlerExceptionResolver : Resolved [MethodArgumentNotValidException:
  Field error in object 'studentDetail' on field 'student.name':
  rejected value [null];
  codes [NotBlank.studentDetail.student.name, NotBlank.student.name,
         NotBlank.name, NotBlank.java.lang.String, NotBlank];
  default message [名前は必須です]]
```

ADR-0017 で書き直したWARNには項目名・拒否値・メッセージしか入っておらず、
**4段階の違反コードが失われている。** つまりログに関しては劣化していた。

## 決定

**`@ExceptionHandler(Exception.class)`（`handleUnexpected`）を削除する。**

ハンドラが実際に足していたのは以下の2つだけであり、1つ目は `DataAccessException`
のハンドラ側にある。

1. **DB障害時に500ではなく503を返す** ← 設定では実現できず、ハンドラが必要。**残す**
2. errorId によるログとの突き合わせ ← 503側には残る。想定外の500では捨てる

### 残すもの

| 対象 | 残す理由 |
|---|---|
| `@ExceptionHandler(DataAccessException.class)` | **503の振り分けはこれでしか書けない** |
| 同ハンドラ内の500分岐 | 接続起因でない場合に「受けなかったことにする」手段が無い。再スローは解決の経路が変わるため採らない |
| `handleMethodArgumentNotValid` の上書き | ADR-0017の決定（メッセージ1件をボディに入れる）。今回の結論の対象外 |
| `ResponseEntityExceptionHandler` の継承 | 上記の上書きに必要 |

### 許容した代償: レスポンス形式の混在

ADR-0016 では「形式が混在するとクライアントが分岐する必要が生じる」として
5xxも `ProblemDetail` に揃えていた。**これを崩す。**

| ステータス | 形式 |
|---|---|
| 400（検証違反・JSON構文エラー）・404 | `application/problem+json` |
| 503（DB障害） | `application/problem+json` |
| **500（想定外）** | **`application/json`（Spring Bootの既定形式）** |

想定外の500は本来発生してはならないものであり、クライアントが形式を見て分岐する
対象ではない（再試行しても直らず、表示できるのは「エラーが発生しました」だけ）。
**起きてはならないものの形式を揃えるためにコードを持つ価値は無いと判断した。**

## ハンドラの本当の価値は4xxの置き場であること

今回の結論は「5xxの成果物としてはほぼ不要だった」である。
一方で `@RestControllerAdvice` 自体は捨てられない。

```
業務例外 → 404 / 409 に変換する
    ↑ これを書ける場所は @RestControllerAdvice しかない
```

アドバイスクラスが無ければ、独自例外を投げても**全部500になる。** 変換する場所が無いため。

**「定型だから5xxを先に作る」という順序自体は妥当だったが、
その時点での見返りはほとんど無かった。** 見返りは4xxを載せた時点で出る。

## 検証結果（削除後、ポート8081で実測）

| テスト | 結果 |
|---|---|
| 検証違反（name欠落 + age超過） | **400** / `"detail":"年齢は150以下で指定してください"`（ADR-0017は維持） |
| 検証違反のログ | **2件すべて出力**（`GlobalExceptionHandler` のWARN） |
| 存在しないID（NPE） | **500** / `application/json` / 内部情報の漏洩なし |
| NPEのログ | ERROR + スタックトレース（`StudentService.java:93` まで特定可能） |
| 壊れたJSON | **400** / `problem+json` |
| 存在しないURL | **404** / `problem+json` |
| **DB停止中のリクエスト** | **503** / `problem+json` / errorId あり / 30.02秒 |
| 正常系の一覧取得 | **200** / 受講生11件、データ不変 |

## 残る課題

ADR-0016 の課題を引き継ぐ。

- ~~**4xx（業務例外）が未実装。** どこで何を投げるかの洗い出しを先に行う~~
  — **2026-11-22〜23 に実装済み**（ADR-0020）
- ~~`DataIntegrityViolationException` がクライアント起因なのに500に入っている（4xxの設計時に409へ振り分け）~~
  — **2026-11-22 に `DuplicateKeyException` のみ409へ**（ADR-0020 Q14・段階5）。
  **本ADRの結論と関係する注意点がある。** 狭い型のハンドラを足したため、
  ADR-0019 が警告した「広い型が先に一致して狭い型が呼ばれない」状態になりうる。
  — **2026-11-23 に対応済み**（ADR-0024）。原因チェーンの走査を409にも適用した
- **検証違反のログから4段階の違反コードが失われている。** ADR-0017の書き直しによる劣化。
  原因の特定に効くため、戻すかどうかは要判断
- `HandlerMethodValidationException`（パス変数・クエリパラメータ）は未対応
  — **2026-11-22 に対応済み**（ADR-0020 Q1・段階6）。親クラスのメソッドを上書きした
- `spring.datasource.hikari.connection-timeout` の調整は未実施（503に30秒かかる）
- 想定外の500に errorId が付かなくなった。必要になった時点で再度ハンドラを置く
