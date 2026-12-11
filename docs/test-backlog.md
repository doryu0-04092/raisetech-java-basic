# テスト候補の一覧

書くべきテストの候補をここに集める。**各クラスのコメントには書かない。**

## なぜ1箇所に集めるか

「あとでテストを足す」はコードの性質ではなく作業の予定である。
各クラスのコメントに散らすと、編集のたびに読み込まれ、
書いたあとも消し忘れて残る。1箇所にあれば、書いた分を消していける。

**コメントは本来テストが担うべき保証の代替である。**
`email_key` の計算式を変えたら壊れる、という警告をコメントに書いても、
読まなければ静かに壊れる。テストなら誰も読まなくても落ちる。
ADR-0025 の「網羅の保証は型・DB制約・テストに移す」の続きである。

| 層 | 壊れたときに起きること |
|---|---|
| 型 | コンパイルが通らない |
| DB制約 | 書き込みが失敗する |
| テスト | ビルドが落ちる |
| **コメント** | **読んだ人だけが気づく** |

## 書けない依存

2件とも ADR-0002 に未導入として記録済み。導入は ADR 案件。

| 必要なもの | 用途 |
|---|---|
| `org.springframework.boot:spring-boot-starter-webmvc-test` | `@WebMvcTest` |
| `org.mybatis.spring.boot:mybatis-spring-boot-starter-test:4.1.0` | `@MybatisTest` |

---

## 候補

### リポジトリ（`@MybatisTest` が必要）

| # | テスト | 代替しているコメント |
|---|---|---|
| R1 | 削除済みの受講生のメールアドレスは重複として数えないこと | `StudentRepository#countLivingStudentsByEmail` の「`email_key` の計算式を変えたらこのSQLも見直してください」 |
| R2 | 大文字小文字が違うメールアドレスを重複として数えること | 同上（照合順序 `utf8mb4_0900_ai_ci` への依存） |
| R3 | `excludeId` を渡すと自分の行を数えないこと | なし。ADR-0026 の挙動が無検証 |
| R4 | 一覧検索が削除済みを含めないこと | `searchStudentList` の「メソッド名に反して全件ではありません」 |
| R5 | 存在しないIDの更新が0件を返すこと | `updateStudent` の0件3パターン |
| R6 | 削除済みの受講生の更新が0件を返すこと | 同上 |
| R7 | 他人のコースIDでの更新が0件を返すこと | `updateStudentCourse` の「`id` だけでは他人のコースを書き換えられます」 |
| R8 | 省略した項目が `COALESCE` で現在値を維持すること | `updateStudent` の `COALESCE` 6項目 |
| R9 | 一意制約が生きている行の間でだけ効くこと | `DuplicateEmailException` の「削除済みのメールアドレスは重複にならない」 |

### コントローラー・例外ハンドラ（`@WebMvcTest` が必要）

| # | テスト | 代替しているコメント |
|---|---|---|
| C1 | 404の応答にコース情報のIDを含めないこと | `StudentCourseNotFoundException#getCourseId` の「レスポンスに含めてはいけません」 |
| C2 | 409の応答にメールアドレスを含めないこと | `DuplicateEmailException#getEmail` |
| C3 | 5xxの応答に例外のメッセージ・クラス名・SQLを含めないこと | `GlobalExceptionHandler` の方針（ADR-0016） |
| C4 | 4xx・5xxの応答に `errorId` が入ること | ADR-0020 Q21 |
| C5 | `DuplicateKeyException` が包まれて届いても409になること | `GlobalExceptionHandler` の「ハンドラ構成の変化で静かに500へ落ちる」（ADR-0019・ADR-0024） |
| C6 | URLのパスが `/studentList` `/student/{id}` `/registerStudent` `/updateStudent` であること | なし |
| C7 | `@Valid` が付いていること（制約違反が400になること） | なし。外しても他のテストは全部通る |
| C8 | 壊れたJSONの応答に `errorId` が入ること | **未実装。** `HttpMessageNotReadableException` はハンドラを持たず Spring の既定を返す |

---

## 書き終えたもの

| # | テスト | 件数 |
|---|---|---|
| S1 | `ValidationPatternTest` | 13件 |
| S2 | `StudentDetailConverterTest` | 7件 |

どちらも依存の追加なしで書けた（2026-12-12）。

**S1 で分かったこと。** `@Pattern` の正規表現の `^` と `$` は冗長である。
Hibernate Validator の `PatternValidator` が `m.matches()` を呼ぶため、
部分一致では通らない。外しても挙動は変わらない（変異で確認）。
コードはそのままにしている（`find()` に変わった場合の保険）。

## 書いたら消す

テストを書いたら、この表から行を消し、代替していたコメントも消す。
コメントが残っているとテストと二重管理になる。
