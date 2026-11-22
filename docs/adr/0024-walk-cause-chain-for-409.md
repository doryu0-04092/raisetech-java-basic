# ADR-0024: 原因チェーンの走査を409にも適用する

- **ステータス**: 承認
- **日付**: 2026-11-23
- **関連**: ADR-0019（決定の適用範囲を広げる）, ADR-0020, ADR-0023

## 文脈

ADR-0023 の棚卸しで、**ADR-0019 の決定が片方にしか適用されていない**ことが分かった。

ADR-0019 はこう決めている。

> 原因経由の一致は「より広い型のハンドラが1つも無いこと」に依存する
>     ↓
> 一意制約違反（`DataIntegrityViolationException`）を409に振り分けるには
> `DataAccessException` のハンドラが今後も必要
>     ↓
> 広い型を足した瞬間、狭い型のハンドラはテストAの状態になる
>     ↓
> コンパイルは通り、警告も出ず、ログにも何も出ない
>
> **自分で辿る形にしておけば、ハンドラ構成の変化で壊れない。**

**ADR-0020 段階5で足したのは、まさに警告された形だった。**

```java
@ExceptionHandler(DuplicateKeyException.class)   // 狭い型 ← 段階5で追加
@ExceptionHandler(DataAccessException.class)     // 広い型 ← 既存
```

`handleDataAccess` の `isConnectionProblem` は503のために原因チェーンを辿るが、
`DuplicateKeyException` は探していなかった。

### 失敗の形

```
Springの型一致は2段構え
  ① 例外自身の型で探す → 見つかったら確定。原因は見ない
  ② 見つからなければ原因を再帰的に探す

現在  DuplicateKeyException が最上位で飛ぶ → ①段で狭い型が勝つ → 409
包まれると
      MyBatisSystemException               → ①段で広い型が一致  → 500
        └ DuplicateKeyException                原因は見られない
```

今動いているのは**MyBatisの例外変換の実装に依存した暗黙の契約**である。
バッチ実行（`ExecutorType.BATCH`）への変更やライブラリ更新で包まれた瞬間に壊れる。
いずれも「409のことを考えている作業」ではない。**関係ない変更で壊れるのが問題である。**

### 500になると何が起きるか

| 影響 | 内容 |
|---|---|
| クライアントが直せない | 409なら「値を変えれば通る」と分かる。500は何度送っても同じと判断する |
| 再送を繰り返す | サーバーのバグだと思うため |
| **アラートが鳴る** | 5xxは `ERROR` で出し、サーバー異常として監視する。**クライアント起因で鳴る** |

最後はADR-0020が明確に害だと書いた項目である。

> 5xxは「サーバーの異常」として監視される数値なので、
> クライアント起因のものを混ぜると異常検知が機能しなくなる

## 決定

**原因チェーンの走査を汎用化し、409の判定にも使う。**

### 1. `hasCause` を切り出す（可変長引数）

```java
private boolean hasCause(Throwable e, Class<?>... types) {
  Throwable current = e;
  while (current != null) {
    for (Class<?> type : types) {
      if (type.isInstance(current)) {
        return true;
      }
    }
    // 自分自身を原因に持つ例外があるため、無限ループを避ける
    Throwable cause = current.getCause();
    current = (cause == current) ? null : cause;
  }
  return false;
}
```

**可変長引数にした理由。** 型ごとに呼ぶ形（`hasCause(e, A) || hasCause(e, B)`）にすると、
同じチェーンを型の数だけ辿る。元の `isConnectionProblem` は1周で2種類を見ていたため、
そのままでは劣化する。1周に戻した。

### 2. `isConnectionProblem` は定義だけを持つ

```java
private boolean isConnectionProblem(Throwable e) {
  return hasCause(e, DataAccessResourceFailureException.class, QueryTimeoutException.class);
}
```

走査は `hasCause` が行い、このメソッドは「接続の問題とは何か」だけを表す。
**判定結果は変更前と同一である**（実測で確認）。

### 3. `handleDataAccess` に409の分岐を足す

```java
if (isConnectionProblem(e)) {
  → 503（既存）
}

if (hasCause(e, DuplicateKeyException.class)) {
  LOG.warn("[{}] 一意制約違反。包まれた状態で届いた ...");
  → 409
}

→ 500（既存）
```

**ログの文言を `handleDuplicateKey` と分けた。** どちらの経路を通ったかがログで分かる。

### 4. `handleDuplicateKey`（狭い型）は残す

消すと最上位の場合も `handleDataAccess` 経由になり、
**読む人が「409はどこで作っているのか」を探しにくくなる。**

結果として2経路になる。**どちらを通っても409になる**のが目的である。

| 飛んでくる型 | 通る場所 | 応答 |
|---|---|---|
| `DuplicateKeyException`（最上位） | `handleDuplicateKey` | 409 |
| 何かに包まれている | `handleDataAccess` の追加分岐 | 409 |

## 実測（ポート8081）

### 修正前後の比較

**包まれた例外を本物の経路で作ることはできない。**
MyBatisが包むかどうかはライブラリ側が決めており、設定やリクエスト内容で切り替えられない。
そこで**手で包んだ例外を一時的に投げて**、ハンドラの分岐を測った。

```java
// 検証用。測り終えて削除済み
if ("wrapped-409-test@example.com".equals(student.getEmail())) {
  throw new MyBatisSystemException(new DuplicateKeyException("検証用の包まれた一意制約違反"));
}
```

| | 修正前 | 修正後 |
|---|---|---|
| ステータス | **500** | **409** |
| `detail` | サーバー内部でエラーが発生しました。 | そのメールアドレスは既に登録されています。 |
| ログレベル | **ERROR** | **WARN** |
| ログの文言 | DBアクセスに失敗 | 一意制約違反。包まれた状態で届いた |
| ERRORログ件数 | **1件** | **0件** |

修正前の計測は、追加した分岐を `if (false && ...)` で一時的に無効化して行った。
**踏まない経路のコードは、壊れていても気付けない**ため、
分岐を書いただけで終わらせず、修正前の挙動も測った。

チェーンがログに出ていることも確認した。

```
org.mybatis.spring.MyBatisSystemException: 検証用の包まれた一意制約違反
  Caused by: org.springframework.dao.DuplicateKeyException: 検証用の包まれた一意制約違反
```

### 既存の経路が壊れていないこと

`isConnectionProblem` を書き換えたため、503の確認は必須である。

| 検証 | 結果 |
|---|---|
| 503（DBを停止） | **503** / 30秒 / errorId あり（従来どおり） |
| サービス層の409（`DuplicateEmailException`） | **409**（従来どおり） |
| 回帰9項目 | すべて維持 |
| ERRORログ（通常運用） | 0件 |

## 影響

- レスポンス形式は変わらない
- 現在の409・503・400・404は変わらない
- **500のうち、一意制約違反が包まれていた場合だけ409に変わる。** これが本来の挙動である
- Postmanコレクションの変更は不要

## 残る課題

- **同じ形の欠陥が増えないことを機械で保証していない。**
  `DataAccessException` のハンドラに今後も分岐が増える場合、
  その都度「包まれた場合も通るか」を手で確認する必要がある。
  自動テストの導入（動画38・39）後に、包まれた例外のテストを足す
- `QueryTimeoutException` 側（接続は生きているがクエリがタイムアウト）は依然として未実測。
  ADR-0019 からの継続課題
- 一意制約が増えた場合、どの制約に違反したかを見分ける必要がある。
  現状は `uk_students_email_live` の1つだけなのでメールアドレスの重複として扱える

## 検討した代替案

| 案 | 内容 | 判定 |
|---|---|---|
| `handleDuplicateKey` を削除し、`handleDataAccess` に一本化する | 判定箇所が1つになる | **却下**。409の在り処が広い型のハンドラの中に埋まり、読みにくくなる |
| `handleDataAccess`（広い型）を削除し、狭い型だけにする | ADR-0019 の②段で原因経由の一致が効くようになる | **却下**。503の振り分けが書けなくなる。ADR-0019 が検討済み |
| 何もしない（今動いているので放置） | 変更ゼロ | **却下**。ADR-0019 が実測した失敗の形そのものであり、壊れたときに気付く手段が無い |
