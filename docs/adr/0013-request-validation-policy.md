# ADR-0013: リクエスト検証はBean Validationで行い、必須化は項目ごとに判断する

- **ステータス**: 一部置換（ADR-0020 により。`email` と `studentCourses` を必須にした。方式そのもの＝形の検証はBean Validation・省略の禁止は項目ごと、は有効）
- **日付**: 2026-11-17
- **関連**: ADR-0005, ADR-0006, ADR-0009, ADR-0014, ADR-0017, ADR-0020

## 文脈

動画35の課題として、リクエストの検証（バリデーション）を追加する。

追加前は、JSONの項目が欠けていても検証されず、DB制約に当たって500になるか、
NULL許容列なら静かに値が消えていた（ADR-0009）。

**項目を単純に全部必須にはできない。** `StudentDetail` は
`POST /registerStudent` と `POST /updateStudent` の両方でリクエストボディに使われており、
登録時はサーバーがUUIDや日付を採番するため、クライアントは送らない。

| 項目 | 登録時 | 更新時 |
|---|---|---|
| `student.id` | **送らない**（サーバーが採番） | 必要 |
| `studentCourses[].id` | **送らない**（サーバーが採番） | 必要 |
| `studentCourses[].studentId` | **送らない**（サーバーが設定） | 任意 |
| `startDate` / `endDate` | **送らない**（サーバーが設定） | 対象外 |

`id` に `@NotNull` を付けると、**登録リクエストが全部400になる。**

## 決定

**値の「形」の検証はBean Validationで行う。「省略の禁止」は項目ごとに判断する。**

| 項目 | 制約 | 省略時 |
|---|---|---|
| `student.id` | `@Pattern`（UUID形式） | **通る**（登録のため） |
| `student.name` | `@NotBlank` + `@Size(max=100)` | **400** |
| `student.kanaName` | `@NotBlank` + `@Size(max=100)` | **400** |
| `student.email` | `@Email` + `@Size(max=255)` | 通る（ADR-0009 案C に委ねる） |
| ~~同上~~ → **訂正** | **`@NotBlank` + `@Email` + `@Size(max=255)`** | **400**（ADR-0020 Q13・段階5） |
| `student.nickname` | `@Size(max=50)` | 通る |
| `student.area` | `@Size(max=100)` | 通る |
| `student.age` | `@Min(0)` + `@Max(150)` | 通る |
| `student.gender` | `@Size(max=10)` | 通る |
| `student.remark` | `@Size(max=255)` | 通る |
| `student.isDeleted` | なし | 通る（ADR-0009 案C に委ねる） |
| `studentCourses[].id` | `@Pattern`（UUID形式） | 通る |
| `studentCourses[].studentId` | `@Pattern`（UUID形式） | 通る |
| `studentCourses[].courseName` | `@NotBlank` + `@Size(max=100)` | **400** |
| `startDate` / `endDate` | なし | 通る |
| `StudentDetail.student` | `@NotNull` + `@Valid` | **400** |
| `StudentDetail.studentCourses` | `@Valid` | 通る |
| ~~同上~~ → **訂正** | **`@NotEmpty` + `@Valid`** | **400**（ADR-0020 Q9・Q11・段階5） |

コントローラーの2つの `@RequestBody` 引数に `@Valid` を付ける。

> **※ ADR-0021 段階3。2026-12-12 に、上表の制約は `Student` / `StudentCourse` /
> `StudentDetail` から全て削除した。本文は当時の事実として残す。**
>
> **検証の内容は変わっていない。置き場所だけが変わった。**
> リクエスト用のクラスを用途ごとに分けたため、モデル側の制約は
> どの経路からも実行されなくなった。実行されない制約を残すと、
> 読む人に効いていない保証を信じさせる。
>
> | 制約の置き場所 | 検証する内容 |
> |---|---|
> | `StudentCreateRequest` | 登録時の `student`（`id` / `isDeleted` のフィールド自体が無い） |
> | `StudentUpdateRequest` | 更新時の `student`（`id` は **`@NotBlank` で必須**） |
> | `StudentCourseCreateRequest` | 登録時のコース（`courseName` のみ） |
> | `StudentCourseUpdateRequest` | 更新時のコース（`id` + `courseName`） |
> | `StudentDetailCreateRequest` / `StudentDetailUpdateRequest` | `@NotNull` + `@NotEmpty` + `@Valid` |
>
> **上表との差は3点。**
>
> 1. `student.id` の「通る（登録のため）」が解消した。登録用にはフィールドが無く、
>    更新用は `@NotBlank` で必須。1クラスで両立できなかった原因が消えた
>    （ADR-0020 Q6 を上書き）。
> 2. `studentCourses[].studentId` / `startDate` / `endDate` の `@Pattern` と
>    「なし」が消えた。フィールドごと無い（ADR-0020 Q7・Q15 が構造になった）。
> 3. `studentCourses[].id` は登録用には無く、更新用では `@NotBlank` + `@Pattern` で必須。
>
> **「`@Pattern` は null を素通りさせる」という下記の理由は現在も有効である。**
> `@NotBlank` が付いていない項目の null は通る。その性質を前提に、
> 必須にしたい項目には `@NotBlank` を明示している。

## 理由

- **`@NotNull` / `@NotBlank` を付けた3項目（`name` / `kanaName` / `courseName`）は、
  登録でも更新でも必須。** DBも `NOT NULL` なので、付けても登録を壊さない
- **形の制約（`@Size` / `@Pattern` / `@Email` / `@Min`）は null を素通りさせる。**
  そのため全項目に付けても登録を壊さない。ADR-0009の案C（`COALESCE`）とも衝突しない
- **`email` と `isDeleted` には必須制約を付けない。** ADR-0009 で案C（`COALESCE`）に
  割り当てた項目であり、`@NotBlank` を付けると案Cが機能しなくなる
  — **`email` は 2026-11-22 に `@NotBlank` を付けた**（ADR-0020 Q13）。
  `@Email` が空文字を正常と判定するため、形の制約だけでは `""` を通してしまう。
  その代わり `email` からは `COALESCE` を外した（ADR-0009 の「同じカラムに案Dと案Cの
  両方を付けると案Cが死ぬ」に該当）。`isDeleted` はこの記述のまま有効
- **`StudentDetail.student` の `@NotNull` は500を1つ消す。** これが null のとき
  `registerStudent` が `student.setId()` で NPE を起こして500になっていた

### 氏名・フリガナに形の制約を付けない理由

`@Pattern(regexp = "^[ァ-ヶー]+$")` のようにカタカナを強制すると、
「ヴ」「全角スペース」「中黒（・）」が弾かれる。
外国人の氏名（「ヴァン・ダイク ジョン」等）が登録できなくなり、
姓名の区切りにスペースを使っている既存データも更新できなくなる。

**実在する名前を拒否する方向に働くため、長さの上限のみとする。**

### `gender` を3択に絞らない理由

既存データを確認した結果、`男性`×5 / `女性`×2 / `その他`×2 /
**空文字×1 / NULL×1** が存在した。

`@Pattern(regexp = "^(男性|女性|その他)$")` を入れると、
**空文字とNULLの2件が更新不能になる。** データを整理してから改めて判断する。

## 影響

- `build.gradle` に `spring-boot-starter-validation` を追加
- **`message` に書いた日本語はクライアントに届かない。** 検証した結果、
  Spring Boot 4.1.2 の既定では以下のどちらを設定しても項目名・理由が出ない。

  ```
  server.error.include-message=always
  server.error.include-binding-errors=always
  spring.mvc.problemdetails.enabled=true
  ```

  返るのは `{"timestamp","status":400,"error":"Bad Request","path"}` のみ。
  **項目単位のエラーを返すには `@ControllerAdvice` で `BindingResult` を読む実装が必要**（動画36）。
  ~~現状、クライアントは「何かが不正」までしか分からない~~
  — **2026-11-19 に解決**（ADR-0016・ADR-0017）。`GlobalExceptionHandler` が
  `BindingResult` を読み、違反1件分の日本語メッセージを `ProblemDetail.detail` に入れる。
  **上記の「日本語はクライアントに届かない」は現在成立しない**
- ~~**UUIDの正規表現が3箇所に重複している。** 共通の定数か独自アノテーション
  （`@Uuid`）に切り出すのが望ましいが、今は明示性を優先して各フィールドに書いている~~
  — **2026-11-19 に解決**（ADR-0014）。`ValidationPattern.UUID` に切り出した
- `@Pattern` はバージョン4（`UUID.randomUUID()` が生成する形）までは検査していない。
  ハイフン区切りの16進数であれば通る

## 残る課題

- **更新時の `id` 必須化ができていない。** `id` を省略した更新は
  `WHERE id = NULL` で0件更新になり、200が返る（ADR-0009）。
  解決には以下のいずれかが必要。

  | 案 | 内容 |
  |---|---|
  | バリデーショングループ | `@NotNull(groups = Update.class)` で登録と更新を出し分ける |
  | リクエストクラスの分離 | `StudentRegisterRequest` / `StudentUpdateRequest` に分ける |
  | **IDをパスに移す** | `PUT /student/{id}` にすると `@PathVariable` で検証できる（A7と同時にやる） |

- ~~`GET /student/{id}` の `id` に `@Pattern` を付けていない。
  パス変数の制約違反がどのステータスで返るか未検証のため、動画36で例外処理を入れてから判断する~~
  — **2026-11-22 に対応済み**（ADR-0020 Q1・段階6）。`@Pattern` を付け、
  `handleHandlerMethodValidationException` を上書きして400を返す
- 業務ルール（修了日が開始日より前、同一コースの二重登録など）はService層の責務であり、
  アノテーションでは表現できない。未実装

## 検討した代替案

| 案 | 内容 | 判定 |
|---|---|---|
| 全項目を `@NotNull` にする | 単純で分かりやすい | **却下**。登録リクエストが全部400になる |
| DDLの制約をそのまま写す | `VARCHAR(100)` → `@Size(max=100)` だけ揃える | **部分採用**。長さは揃えたが、それだけでは `@Email` や `@NotBlank` のようにDBが表現できない検査が抜ける |
| バリデーショングループを今入れる | 登録用・更新用を1クラスで出し分ける | **保留**。A7（PUT化）でIDをパスに移せば不要になる可能性がある |
