# ADR-0019: @ExceptionHandler の型一致は原因チェーンにも及ぶ。ADR-0016 の理由記述を訂正する

- **ステータス**: 承認
- **日付**: 2026-11-21
- **関連**: ADR-0016（理由記述を訂正）, ADR-0018

## 文脈

ADR-0016 に、DB障害時に503を返せなかった理由として以下を記録していた。

> `@ExceptionHandler(DataAccessResourceFailureException.class)` を置いても**一致しない。**
> `MyBatisSystemException` は `UncategorizedDataAccessException` の系列であり、別の枝にある。

**この記述が誤っていた。** 親クラスのソースを読む過程で、逆の内容を述べたコメントを見つけた。

```java
// ResponseEntityExceptionHandler#handleException の else 節
else {
    // Unknown exception, typically a wrapper with a common MVC exception as cause
    // (since @ExceptionHandler type declarations also match nested causes):
    // We only deal with top-level MVC exceptions here, so let's rethrow the given
    // exception for further processing through the HandlerExceptionResolver chain.
    throw ex;
}
```

**「`@ExceptionHandler` の型宣言は入れ子の原因にも一致する」と明記されている。**

## 正しい機構

`ExceptionHandlerMethodResolver#resolveExceptionMapping`（spring-web 7.0.10）の実体。

```java
public @Nullable ExceptionHandlerMappingInfo resolveExceptionMapping(Throwable exception, MediaType mediaType) {
    ExceptionHandlerMappingInfo mappingInfo = resolveExceptionMappingByExceptionType(exception.getClass(), mediaType);
    if (mappingInfo == null) {
        Throwable cause = exception.getCause();
        if (cause != null) {
            mappingInfo = resolveExceptionMapping(cause, mediaType);   // 原因を再帰的に探す
        }
    }
    return mappingInfo;
}
```

2段構えになっている。

```
① 例外自身の型で探す
     見つかった   → 確定。原因は見ない
     見つからない → ②へ
② 原因（getCause）で探す。再帰的に
     見つかった   → 確定。ハンドラの引数には原因側が渡る
```

複数の型が一致する場合は `ExceptionMappingComparator`（継承距離）で最も近いものが選ばれる。

## 実測（ポート8081、DB停止、HikariCPの既定30秒）

### テストA: 狭い型と広い型を併記（ADR-0016 当時の構成の再現）

```java
@ExceptionHandler(DataAccessResourceFailureException.class)  // 503
@ExceptionHandler(DataAccessException.class)                 // 500
```

```
HTTP 500 / application/problem+json / 30.02秒
ERROR [52fef8d3] ★広い型のハンドラが起動
                 受け取った型=org.mybatis.spring.MyBatisSystemException
```

**狭い型のハンドラは起動しなかった。** 当時の不具合を再現。

### テストB: 狭い型のハンドラだけを置く

```java
@ExceptionHandler(DataAccessResourceFailureException.class)  // 503 のみ
```

```
HTTP 503 / application/problem+json / 30.03秒
ERROR [8c02808b] ★狭い型のハンドラが起動
                 受け取った型=org.springframework.jdbc.CannotGetJdbcConnectionException
```

**503が出た。** しかも引数に渡ってきたのは**ラッパーではなく原因側**である。

```
MyBatisSystemException                 ← 実際に飛んできた例外
  └ CannotGetJdbcConnectionException   ← ハンドラの引数に入ってきたのはこちら
```

`ExceptionHandlerExceptionResolver` は例外と原因の両方を引数候補として差し出すため、
宣言した型に合う方が渡る。**ADR-0016 に記載が無かった事実。**

## ADR-0016 の訂正箇所

| 場所 | 記述 | 判定 |
|---|---|---|
| L73 見出し | 「MyBatis が例外を包むため、型での振り分けができない」 | **誤り**。単独で置けば振り分けられる |
| L85 | 「`DataAccessResourceFailureException` を置いても一致しない」 | **誤り**。テストBで503を確認 |
| L86 | 「`UncategorizedDataAccessException` の系列であり、別の枝にある」 | 事実は正しいが、①段の説明にすぎない |
| L88 | 「例外自身の型で一致するハンドラが見つかると、原因チェーンを辿らない」 | **正しい**。②段の補足が必要 |
| L89 | 「`DataAccessException` のハンドラが先に一致するため、包まれた中身は見られない」 | **正しい。これが真因** |
| 全体 | 原因経由で一致した場合に引数に原因が渡ること | **記載漏れ** |

**真因はL89に書けていた。** 誤っていたのはその手前の断定であり、
**正しい真因の直前に、それと矛盾する断定が残っている**状態だった。

## 決定

**実装は変えない。`isConnectionProblem` による自前の原因チェーン走査を維持する。**

理由を以下に差し替える。記録されていた理由より、実際の理由の方が強い。

```
原因経由の一致は「より広い型のハンドラが1つも無いこと」に依存する
    ↓
一意制約違反（DataIntegrityViolationException）を409に振り分けるには
DataAccessException のハンドラが今後も必要（ADR-0016・0018の残る課題。コードにTODOあり）
    ↓
広い型を足した瞬間、狭い型のハンドラはテストAの状態になる
    ↓
コンパイルは通り、警告も出ず、ログにも何も出ない。
DB障害のときだけ静かに500が返るようになる
```

**自分で辿る形にしておけば、ハンドラ構成の変化で壊れない。**
狭い型のハンドラに頼る形は、ハンドラの「型の広さ」が暗黙の契約になる。

## 運用ルールの追加

README のルール1は「採用済みのADRは書き換えない。本文は残す」としていた。
これは**判断が変わった場合**を想定したもので、今回のような**事実誤認**には適さない。

```
判断が変わった場合 → 原文を残すのが正しい。前の判断にも理由があった
事実誤認だった場合 → 原文を残すと、誤った知識が流通し続ける
```

ADR-0019 を読まない読者は、ADR-0016 のL85を読んで誤って理解する。

**原文は消さず、該当箇所の直下に訂正への参照を差し込む**形に改める。
README のルール1に条項を追加した。

## 残る課題

- `QueryTimeoutException` 側（接続は生きているがクエリがタイムアウトする状況）は未実測。
  `isConnectionProblem` は両方を見ているが、確認できているのは接続不能の経路のみ
- `spring.datasource.hikari.connection-timeout` の調整は未実施（503に30秒かかる）
- 4xx（業務例外）は引き続き未実装。`DataIntegrityViolationException` の409への振り分けもその際に行う
