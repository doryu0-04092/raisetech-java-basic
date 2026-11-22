# ADR-0022: URLを操作名ベースからリソースベースに変える

- **ステータス**: **提案**（未承認・未実装）
- **日付**: 2026-11-22
- **関連**: ADR-0006, ADR-0009, ADR-0013, ADR-0015, ADR-0020, ADR-0021

## 文脈

ADR-0006 でコントローラーをREST API化したが、**URLは動画の表記をそのまま引き継いだ。**
現在のURLは「何をするか」を名前に含んでおり、リソースを指していない。

```
GET  /studentList        ← 一覧を取る、という操作名
GET  /student/{id}       ← リソースを指している（これだけREST的）
POST /registerStudent    ← 登録する、という操作名
POST /updateStudent      ← 更新する、という操作名
```

RESTでは**URLがリソースを指し、操作はHTTPメソッドで表す。**
現状は操作名がURLに入っているため、同じリソースに対する操作が別のパスに分散している。

### 段階2で実害が表面化した

ADR-0020 の段階2（存在しない受講生に404を返す）を実装したところ、
**サービス層のメソッドの形が検索と更新で揃わなくなった。**

```java
// 検索: 引数そのものが ID
public StudentDetail searchStudent(String id) {
  ...
  throw new StudentNotFoundException(id);

// 更新: 引数はオブジェクト。ID は中に埋まっている
public void updateStudent(StudentDetail studentDetail) {
  Student student = studentDetail.getStudent();
  ...
  throw new StudentNotFoundException(student.getId());
```

**原因はIDの受け取り方である。**

| | エンドポイント | IDの場所 |
|---|---|---|
| 検索 | `GET /student/{id}` | URLのパス（`@PathVariable`） |
| 更新 | `POST /updateStudent` | リクエストボディのJSON |

同じ「IDで1件を特定する」操作なのに、片方は引数、片方はオブジェクトの中身を辿る。
**URLの形がそのままコードの形に出ている。**

### 他にもここが根になっている課題が3つある

| 課題 | 記録場所 | 内容 |
|---|---|---|
| 更新時の `id` 必須化 | ADR-0013 | `id` をパスに移せば `@PathVariable` で検証できる。ボディにあるため `@NotNull` を付けると登録が壊れる |
| 更新時のIDの省略が404 | ADR-0020 Q6 | 本来400が正しいが、同じクラスを登録と更新で共用しているため400にできず404で妥協した |
| リクエストクラスの用途別分割 | ADR-0021 | 同上。`id` をパスに移すと、分割で解決すべき対象が1つ減る |

**A7としてこれまで保留していた項目**でもある（2026-11-19に意図的に保留。
ADRにはせず進捗メモにのみ記録していた）。本ADRでその保留を解き、実施する方針に変える。

## 決定（案）

**URLをリソースベースに変える。操作はHTTPメソッドで表す。**

| 操作 | 現在 | 変更後 |
|---|---|---|
| 一覧取得 | `GET /studentList` | **`GET /student`** |
| 単体取得 | `GET /student/{id}` | `GET /student/{id}`（変更なし） |
| 登録 | `POST /registerStudent` | **`POST /student`** |
| 更新 | `POST /updateStudent` | **`PATCH /student/{id}`**（下記参照） |

### 複数形にはしない

**ADR-0006 で複数形を一度却下している。**

```
docs/adr/0006-rest-api.md:86
  「URLを /students/{id} と複数形にする」— 却下。講座の表記が /student/{id}。
  REST的には複数形が一般的だが、講座との差分を増やさない判断
```

**この判断を維持する。** 一般的なRESTの慣習では `/students` が多数派だが、
講座の提出物として差分を増やす理由がない。

### `PUT` ではなく `PATCH` にする

A7では `PUT /student/{id}` として保留していたが、**`PATCH` に変える。**

理由は ADR-0009 の案C（`COALESCE` で省略時は現在値を維持）を採ったことである。

```
PUT   送られたもので全体を置き換える。省略された項目は消える
PATCH 送られた項目だけを変更する。省略された項目はそのまま
```

案Cは後者の挙動そのものなので、`PUT` と名乗ると**挙動と意味がずれる。**
ADR-0009 の注意点にも「意味がPATCH寄りに変わる。整合させるなら `PATCH /student/{id}` にするべき」と記録してある。

#### ただしコース側は `PUT` 的である（未解決）

ADR-0020 Q9・Q11 で `studentCourses` に `@NotEmpty` を付ける決定をしたため、
**コースの一覧は常に全件を送る必要がある。**

```
スカラー項目（name, area, age など）  省略できる → PATCH 的
studentCourses                        省略できない → PUT 的
```

**1つのエンドポイントで意味が混ざっている。** これをどう扱うかは未決定で、
選択肢は次の3つ。実施時に決める。

| 案 | 内容 |
|---|---|
| A | `PATCH /student/{id}` のまま。コースだけ必須という例外を文書化する |
| B | コースを別エンドポイントに分ける（`PUT /student/{id}/course`） |
| C | コースも省略可にする（ADR-0020 Q9 の決定を変更する） |

### 論理削除の分離は本ADRに含めない

ADR-0015 のE項目（`DELETE` エンドポイントの分離、キャンセルフラグの `PATCH` 化）は
関連するが**別の決定**として扱う。本ADRはURLの形だけを対象とする。

ADR-0020 Q18・Q19 で「復活なし・削除済みの更新は404」と決めたため、
`DELETE /student/{id}` を作る場合は「削除は一方向」という性質を反映する必要があり、
検討する内容が別になる。

## 理由

- **コードの形がURLの形に引きずられている。** 段階2の非対称はその実例
- **3つの課題の根が同じ。** ADR-0013・ADR-0020 Q6・ADR-0021 がいずれも
  「`id` がボディにある」ことから生じている
- **操作名がURLに入っていると、操作が増えるたびにパスが増える。**
  リソースベースなら同じパスにメソッドを足すだけで済む

## 影響

### 変更が必要なファイル

| 対象 | 内容 |
|---|---|
| `StudentController` | 4つのマッピングのうち3つ |
| `StudentService` | `updateStudent` の引数に `id` を追加 |
| **`docs/postman/StudentManagement.postman_collection.json`** | 3リクエストのURLとメソッド |
| `src/main/resources/templates/studentList.html` | リンク先 |
| `src/main/resources/templates/registerStudent.html` | フォームの送信先とリンク |
| `src/main/resources/templates/updateStudent.html` | フォームの送信先とリンク |
| `GlobalExceptionHandler` | **404の文言からIDのエコーを削る**（下記） |
| ADR-0006 | エンドポイントの表。ステータスを一部置換に |

**Postmanコレクションは同じコミットで更新する。** 別にすると、
コレクションが動かない期間が生まれて検証手段を失う。

### 404の文言からIDのエコーを削る

段階6（ADR-0020 Q1）で、404の文言に受講生IDを含めるようにした。

```java
MESSAGE_STUDENT_NOT_FOUND_WITH_ID = "指定されたIDの受講生が見つかりません: %s";
```

**GETではこれが `ProblemDetail.instance` と重複している。**

```json
{
  "detail":   "指定されたIDの受講生が見つかりません: 00000000-...",
  "instance": "/student/00000000-..."
}
```

残っている唯一の有効な経路が、本ADRの対象そのものである。

```
POST /updateStudent   instance は "/updateStudent"。IDはボディ内なので見えない
      ↓
本ADRで PATCH /student/{id} にする
      ↓
instance にIDが入る。エコーの存在理由が消える
```

よって本ADRの実装時に、次の3つを削る。

| 対象 | 操作 |
|---|---|
| `MESSAGE_STUDENT_NOT_FOUND_WITH_ID` | 削除 |
| `studentNotFoundMessage(String)` | 削除 |
| `handleStudentNotFound` の文言 | `MESSAGE_STUDENT_NOT_FOUND` の1本に戻す |

**`StudentNotFoundException.getStudentId()` は残す。** ログには出し続ける。

### 画面側が `PATCH` を送れない

HTMLの `<form>` は `GET` と `POST` しか送れない。
Thymeleafの3画面は `POST /updateStudent` にフォーム送信しているため、
**`PATCH` にすると画面から更新できなくなる。**

| 案 | 内容 |
|---|---|
| A | ADR-0007 の段階2（テンプレートをHTML+JSに移行）と同時に行う。`fetch` なら `PATCH` を送れる |
| B | 一時的に画面が壊れることを許容する（テンプレートは段階2で削除予定のため） |

**ADR-0007 の段階2が未着手**なので、実施時期はそちらと調整する必要がある。

### 旧URLの扱い

ADR-0006 に記録があるとおり、パスが残っていると紛らわしい挙動になる。

```
docs/adr/0006-rest-api.md:60
  GET /updateStudent?id=xxx は 404 ではなく 405 Method Not Allowed を返す。
  /updateStudent というパス自体はPOST用に残っているため
```

**旧URLは残さず削除する。** 外部クライアントが存在しないため、
後方互換性を保つ理由がない（ADR-0020 Q7 と同じ判断）。

## 時期

**ADR-0020 の実装（段階0〜7）が終わってから着手する。**

```
① 4xxの実装（ADR-0020）              ← 現在ここ
② リクエストクラスの分割（ADR-0021）
③ URLのREST化（本ADR）
```

②と③は順序を入れ替えてもよい。③を先にやると `id` がパスに移るため、
②で分割すべき対象が減る。ただし③は画面側の作り直し（ADR-0007 段階2）と
絡むため、②を先に済ませる方が1件あたりの変更が小さくなる。

**ADR-0020 の決定で本ADRによって変わるものは Q6 だけ**である
（更新時のIDの省略が404 → 400）。これは ADR-0021 と同じ項目なので、
どちらが先でも結果は同じになる。

## 未承認である理由

- `PATCH` と `PUT` の使い分け（コース側の扱い）が未決定
- 画面側が `PATCH` を送れないため、ADR-0007 段階2 との実施順序が未決定
- ADR-0020 の実装が先であり、着手時期が来ていない
