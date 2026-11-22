# ADR-0009: 全置換更新に部分JSONが届く問題への対応方針

- **ステータス**: **承認**（2026-11-22 に案Cを実装。ただし `id` と `email` の行は ADR-0020 により置換。下記「実装時に変わった2行」を参照）
- **日付**: 2026-11-15
- **関連**: ADR-0005, ADR-0006, ADR-0020, ADR-0021, ADR-0022

## 文脈

ADR-0006 のREST化後、`POST /updateStudent` に `@RequestBody` でJSONを受けている。
このエンドポイントは **UPDATE文で全カラムを上書きする全置換更新**だが、
JSONに項目が欠けていても受け付けてしまう。

実際に検証した結果。

| 送ったJSON | 応答 | 実際に起きること |
|---|---|---|
| `isDeleted` を省略 | **500** | `is_deleted` が NOT NULL なので DB が拒否 |
| `name` を省略 | **500** | 同上 |
| `nickname` / `area` / `remark` / `age` を省略 | **200** | **値が静かに消える（データ損失）** |
| 不正なJSON | 400 | Jackson がパース前に拒否（正常） |
| `age` に文字列 | 400 | 同上（正常） |
| 未知のフィールド `isAdmin` | 200 | 静かに無視される |
| 存在しないIDで更新 | 200 | 0件更新されるが成功を返す |

**問題の本質は `is_deleted` 固有ではない。**
「全置換エンドポイントが部分JSONを受け付ける」ことであり、
NOT NULL列なら500、NULL許容列なら**静かなデータ損失**になる。後者の方が深刻。

> この問題は実作業中に実害として確認済み。検証中に受講生2件の
> `kanaName` / `area` / `remark` / `nickname` を消失させ、復旧作業が必要になった。

## 決定（案）

**カラムごとに2つの方式を使い分けるハイブリッド構成を採る。**

| カラム | 方式 | 挙動 |
|---|---|---|
| `id` | **D**（`@NotNull` + `@Valid`） | 省略で **400** |
| `name` | **D** | 省略で **400** |
| `kanaName` | **D** | 省略で **400** |
| `email` | **C**（`COALESCE`） | 省略で現在値を保持 |
| `isDeleted` | **C** | 省略で現在のキャンセル状態を保持 |
| `nickname` / `area` / `age` / `gender` / `remark` | **C** | 省略で現在値を保持 |

### 案D: Bean Validation

```java
public class Student {
  @NotNull private String id;
  @NotNull private String name;
  @NotNull private String kanaName;
}
```

```java
public ResponseEntity<String> updateStudent(@Valid @RequestBody StudentDetail studentDetail)
```

`spring-boot-starter-validation` の追加が必要（現在 `build.gradle` に無い）。

### 案C: SQL側で現在値にフォールバック

```sql
UPDATE students SET
  nickname   = COALESCE(#{nickname}, nickname),
  area       = COALESCE(#{area}, area),
  is_deleted = COALESCE(#{isDeleted}, is_deleted)
WHERE id = #{id}
```

`COALESCE(a, b)` は最初のNULLでない引数を返す標準SQL関数。
UPDATE文の右辺は更新前の値を読むため、`col = COALESCE(#{col}, col)` は
「送られていなければ現在値を維持」を意味する。

## 理由

- **DとCは別レイヤーで動くため衝突しない。** `@NotNull` は Java 側（リクエスト到着時）、
  `COALESCE` は SQL 側（UPDATE実行時）。カラム単位の使い分けが成立する
- **必須項目（`id` / `name` / `kanaName`）は D。** これらは省略が明確な誤りなので、
  500ではなく **400 Bad Request** を返すのが正しいHTTPセマンティクス。
  現在は500を返しており、「サーバーの不具合」と区別がつかない
- **`isDeleted` は C の方が安全。** D にすると省略時に400になるが、
  C にすると**省略時に現在のキャンセル状態が保たれる**。
  仮に `isDeleted` を省略できる形にしたまま D を外すと、
  キャンセル済みの受講生が更新のたびに復活する事故が起きうる
- **NULL許容列は C。** これが静かなデータ損失を止める唯一の手段

### 注意点

- **同じカラムに D と C の両方を付けると C が死ぬ。** `@NotNull` で弾かれるため
  `COALESCE` に NULL が届かない。カラムごとにどちらか一方にする
- **`age` を空にできなくなる。** C は「NULLなら現在値」なので、
  `age` を意図的にクリアする手段が消える。
  文字列は `""`（空文字）が値として扱われるため `COALESCE` を通り、クリアできる
- **意味がPATCH寄りに変わる。** 「送った項目だけ更新する」挙動になるため、
  `POST /updateStudent` という全置換の名前と実際の挙動がずれる。
  整合させるなら `PATCH /student/{id}` にするべき


## 実装時に変わった2行（2026-11-22・段階5.5）

本ADRは2026-11-15に書いた。その後 ADR-0020 で4xxの振る舞いを決めた結果、
**上の表の2行がそのままでは実装できなくなっていた。**

| カラム | 本ADRの指定 | 実際 | 置き換えた理由 |
|---|---|---|---|
| `email` | 案C（`COALESCE`） | **案D**（`@NotBlank`） | ADR-0020 Q13 で必須にした |
| `id` | 案D（`@NotNull`） | **どちらでもない。省略で404** | ADR-0020 Q6 |

### `email` — そのまま実装すると `COALESCE` が死ぬ

ADR-0020 Q13 で `email` を必須にした。理由は2つある。

```
@Email は空文字を正常と判定する（仕様。null と空文字は検証対象外）
DBが NOT NULL なので、省略すると500になっていた
```

本ADRの「注意点」に書いたとおり、**同じカラムに案Dと案Cの両方を付けると案Cが死ぬ。**
`@NotBlank` で先に弾かれ、NULL が `COALESCE` まで届かない。
よって `email` には `COALESCE` を付けていない。

### `id` — そのまま実装すると登録が壊れる

```
@NotNull を id に付ける
      ↓
登録リクエストにも適用される（同じ StudentDetail / Student クラスを共用している）
      ↓
登録時はサーバーがUUIDを採番するため id は送られない
      ↓
登録が全部400になる
```

**ADR-0020 Q6 は「IDの省略は404」とした。** 本来400が正しいとQ6自身に記録してある。
400にできないのはクラスを共用しているためで、
**ADR-0021（リクエストクラスの用途別分割）または ADR-0022（`id` をパス変数に移す）で解消する。**

### 実装したのは案Cの6カラム

```sql
UPDATE students SET
  name       = #{name},
  kana_name  = #{kanaName},
  email      = #{email},
  nickname   = COALESCE(#{nickname},  nickname),
  area       = COALESCE(#{area},      area),
  age        = COALESCE(#{age},       age),
  gender     = COALESCE(#{gender},    gender),
  remark     = COALESCE(#{remark},    remark),
  is_deleted = COALESCE(#{isDeleted}, is_deleted)
WHERE id = #{id} AND is_deleted = false
```

`name` / `kana_name` / `email` は `@NotBlank` があるため NULL が届かない。
`WHERE` の `AND is_deleted = false` は段階3で入れたもの（ADR-0020 Q19）。

### 注意点のうち実際に効いたもの

**`age` を未入力に戻せなくなった。** 受け入れた。

```
@Min(value = 0) があるため 0 は正当な値である
      ↓
0 を「NULLにする合図」にすると0歳を登録できなくなる
      ↓
-1 などの番兵値も同じ問題を持つ
```

年齢を未入力に戻す要件が出た時点で、別の仕組みを新しいADRとして起こす。

**空文字と NULL は別の状態になる。**

```
"nickname": ""     空文字は NULL でないので COALESCE を通り、'' が保存される
"nickname": null   現在値が維持される
```

文字列項目は空文字でクリアできるが、入る値は `''` であり `NULL` ではない。

### PATCH への整合は ADR-0022 に移した

本ADRの注意点に「整合させるなら `PATCH /student/{id}` にするべき」と書いた。
この件は **ADR-0022（URLのREST化）** に引き継いだ。
`PUT` ではなく `PATCH` を選んだ理由が本ADRの案Cである。
## 影響

- `spring-boot-starter-validation` の追加が必要（動画35の先取りになる）
  — **2026-11-20 に追加済み**（ADR-0013）
- `@ControllerAdvice` でバリデーションエラーをJSONに整形する処理が別途必要。
  入れないと 400 のレスポンスボディがSpringの既定形式になる
  — **実装済み**（ADR-0016・ADR-0017。`GlobalExceptionHandler`）
- **存在しないIDでの更新が200を返す問題は、この案では解決しない。**
  更新件数を見て404を返す処理が別途必要
  — **2026-11-22 に解決**（ADR-0020 Q4・段階2）
- **存在しないIDでの取得が500（NPE）になる問題も解決しない。**
  `StudentService.searchStudent` の null チェックが別途必要
  — **2026-11-22 に解決**（ADR-0020 Q4・段階2）

## 承認した経緯

方式は2026-11-15に合意していたが、**実装はユーザー自身が進める方針**だったため提案のまま置いていた。
その後 ADR-0020 で4xxの振る舞いを決める際に本ADRが前提として参照され、
段階的な実装計画の中に組み込んだ（段階5.5）。2026-11-22 に案Cを実装して承認に変えた。

**案Dは一部のみ実装している。** `name` / `kana_name` は `@NotBlank` で実装済み。
`id` は上記のとおり ADR-0020 Q6 に置き換わり、ADR-0021 または ADR-0022 で解消する。

## 検討した代替案

| 案 | 内容 | 判定 |
|---|---|---|
| **A** | `isDeleted` を `boolean`（プリミティブ型）にする | **却下**。JSONのキーが `deleted` に変わる（ADR-0005）。さらに省略時に `false` になり、キャンセル済みが静かに復活する |
| **B** | Service層で null のときに既定値を入れる | **却下**。NULL許容列のデータ損失は止まらず、Aと同じ復活リスクがある |
| **E** | `is_deleted` の NOT NULL 制約を外す | **却下**。500は消えるが「削除されたかどうか不明」という状態が生まれる |
