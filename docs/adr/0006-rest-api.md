# ADR-0006: コントローラーをREST API化する

- **ステータス**: 一部置換（ADR-0022 により。URLの形と「複数形にしない」判断が変更点。REST API化そのもの・`@RestController` の採用・旧URLを残さない判断は有効）
- **日付**: 2026-11-15
- **関連**: ADR-0002, ADR-0007, ADR-0009

## 文脈

動画31までで Thymeleaf による画面（SSR = サーバーサイドレンダリング）を作っていた。
コントローラーは `Model` に値を詰めてテンプレート名を返し、Thymeleafが HTML を組み立てていた。

動画33〜34でREST化が扱われる。

## 決定

`@Controller` を **`@RestController`** に変え、ハンドラーの戻り値をHTMLテンプレート名から
JSONにシリアライズされるオブジェクトに変える。

| 項目 | 変更前 | 変更後 |
|---|---|---|
| クラスアノテーション | `@Controller` | `@RestController` |
| 一覧取得 | `GET /studentList` → テンプレート名 | `GET /studentList` → `List<StudentDetail>` |
| 単体取得 | `GET /updateStudent?id=xxx` | **`GET /student/{id}`** + `@PathVariable` |
| 登録 | `POST` + `@ModelAttribute`（フォーム） | `POST` + **`@RequestBody`**（JSON） |
| 登録の戻り値 | リダイレクト | **`ResponseEntity<StudentDetail>`**（採番結果が返る） |
| 更新の戻り値 | リダイレクト | `ResponseEntity<String>` |
| 新規登録画面 | `GET /newStudent` | **削除** |

## 理由

- `@RestController` は `@Controller` + `@ResponseBody`。全ハンドラーの戻り値が
  レスポンスボディになり、Jackson がオブジェクトをJSONに変換する。
  Thymeleafの呼び出し経路が完全に消える
- `@PathVariable` にしたのは、**IDは「どのリソースか」を指すのでパスに属する**から。
  `@RequestParam`（`?id=xxx`）は絞り込み条件を表すもので、リソースの特定には向かない
- 登録のレスポンスを `StudentDetail` にしたのは、**サーバー側が採番したUUIDと日付を
  クライアントに返す必要がある**から。以前は「登録成功」の文字列だけで、
  登録した受講生を参照するにはDBを見に行く必要があった
- `ResponseEntity` はステータスコードとヘッダーを戻り値と一緒に制御できる容器。
  将来 201 Created や Location ヘッダーを返す余地が残る

## 影響

### Thymeleafが未使用になった

`build.gradle` の `spring-boot-starter-thymeleaf` と
`application.properties` の `spring.thymeleaf.cache=false` が**無意味になった**。
ADR-0007 の段階2完了時に削除する。

### テンプレートを意図的に残している

`src/main/resources/templates/` の3ファイル（計70個の `th:` 属性）を**削除していない**。
講師は動画34の10:16で削除している。

残した理由は **ADR-0007 の段階2で静的HTMLに翻訳する元ネタになる**から。
`th:field` や `th:each` が何を出力していたかが分からないと、同じ画面を再現できない。

> **※ 訂正（ADR-0023）。「消すと画面の仕様が失われる」は成り立たない。**
> 3ファイルは初期コミット `93979a9` に入っており、削除しても
> `git show 93979a9:src/main/resources/templates/studentList.html` で取り出せる。
> 残す理由として成立するのは「Gitを掘らずに手元で見られる方が楽」までである。
> ADR-0020 Q1 のIDエコーが `instance` と重複していたのと同じ形で、
> **既に別の仕組みが提供している価値を、理由として書いていた。**
> 判断そのもの（ADR-0007 段階2まで残す）は変えない。

### 旧URLの挙動

`GET /updateStudent?id=xxx` は **404 ではなく 405 Method Not Allowed** を返す。
`/updateStudent` というパス自体はPOST用に残っているため。

### 検証方法が変わった

ブラウザで画面を開く方式では確認できなくなり、Postman が必須になった。
コレクションは `docs/postman/StudentManagement.postman_collection.json` に置く。

### 例外処理の不備が露呈した

REST化によって、エラー時にクライアントへ返るものがHTMLエラーページからJSONになった。
現在 `@ControllerAdvice` / `@ExceptionHandler` が**どこにも無い**ため、
次のような状態になっている（ADR-0009で扱う）。

| 操作 | 現在の応答 | 本来 |
|---|---|---|
| 存在しないIDで取得 | **500**（`StudentService` でNPE） | 404 |
| `isDeleted` を省略して更新 | **500**（NOT NULL違反） | 400 |
| `name` を省略して更新 | **500** | 400 |
| NULL許容列を省略して更新 | **200 ＋ 値が消える** | 400 または値を保持 |

## 検討した代替案

- **`@Controller` のまま各メソッドに `@ResponseBody`** — 却下。全メソッドが
  JSONを返すなら `@RestController` で一括指定する方が意図が明確
- **テンプレートも削除する（講師と同じ）** — 却下。段階2の作業量が増える
- **URLを `/students/{id}` と複数形にする** — 却下。講座の表記が `/student/{id}`。
  REST的には複数形が一般的だが、講座との差分を増やさない判断
