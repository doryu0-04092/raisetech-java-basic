# 例外とレスポンスの対応表

RaiseTech Javaコース 動画36「SpringBootでの例外処理」で作った仕組みの一覧。

**この表の目的は、`GlobalExceptionHandler`（619行）を上から追わずに
「この例外は何番になるか」「このステータスはどこから出ているか」を引けるようにすること。**

実装は `src/main/java/com/raisetech/studentmanagement/exception/GlobalExceptionHandler.java`。
判断の経緯は ADR-0016 / 0018 / 0019 / 0020 / 0024 にある。

## 対応表

| 例外 | ステータス | ログレベル | 投げる場所 | 行 |
|---|---|---|---|---|
| `MethodArgumentNotValidException` | **400** | WARN | Spring（ボディの `@Valid` 違反） | 109 |
| `HandlerMethodValidationException` | **400** | WARN | Spring（パス変数・クエリの検証違反） | 153 |
| `StudentIdMismatchException` | **400** | WARN | `StudentService.verifyCoursesBelongTo` | 235 |
| `StudentNotFoundException` | **404** | INFO | `StudentService`（更新0件・検索0件） | 183 |
| `StudentCourseNotFoundException` | **404** | INFO | `StudentService.updateStudent`（更新0件） | 208 |
| `DuplicateEmailException` | **409** | WARN | `StudentService.verifyEmailIsNotTaken` | 264 |
| `DuplicateKeyException` | **409** | WARN | DB（一意制約違反。そのまま届いた場合） | 298 |
| `DataAccessException` に包まれた `DuplicateKeyException` | **409** | WARN | DB（MyBatisに包まれて届いた場合） | 360 |
| `DataAccessResourceFailureException` / `QueryTimeoutException` | **503** | **ERROR** | DB（接続不能・タイムアウト） | 352 |
| その他の `DataAccessException` | **500** | **ERROR** | DB（SQLの誤りなど） | 366 |

**ハンドラは8個。** うち2個は親クラスのメソッドの上書き（`@Override`）で、
6個が `@ExceptionHandler` を付けた新規である。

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
  "errorId": "a1b2c3d4",
  "timestamp": "2026-11-23T12:34:56.789Z"
}
```

| 項目 | 中身 |
|---|---|
| `detail` | **クライアントに見せてよい文言のみ。** 固定文またはバリデーションのメッセージ |
| `instance` | リクエストパス |
| `errorId` | ログと突き合わせる識別子（UUIDの先頭8文字）。**レスポンスとログの両方に出る唯一の手がかり** |
| `timestamp` | 発生時刻 |

### 5xx で絶対に出さないもの

**例外メッセージ・クラス名・スタックトレース・SQL・テーブル名・ファイルパス。**

```
レスポンス  "サーバー内部でエラーが発生しました。"（固定文）+ errorId
ログ        例外の全文 + errorId
```

**この2つを errorId でつなぐ。** 調査に必要な情報はログ側にだけ置く。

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
