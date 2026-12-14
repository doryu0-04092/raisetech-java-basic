# シーケンス図: 受講生の更新（`POST /updateStudent`）

RaiseTech Javaコース 動画37「開発の流れと手法」

**4つの操作のうち、この1つだけを図にしている。** 理由は、
**ソースコードを読んでも分からない情報が2つあるため。**

| 分からない情報 | どこに書いてあるか |
|---|---|
| **失敗したとき何がどこまで巻き戻るか** | **どのファイルにも書いていない**（`@Transactional` の挙動） |
| **なぜこの検証順なのか** | **どのファイルにも書いていない**（ADR-0020 Q8 の判断） |

他の3操作（`getStudentList` / `getStudent` / `registerStudent`）は
ソースを上から読めば分かるため図にしていない。

実装は `StudentService.updateStudent`（180行目〜）。

## 正常系

```mermaid
sequenceDiagram
    autonumber
    actor C as クライアント
    participant Ctl as StudentController
    participant Svc as StudentService
    participant Repo as StudentRepository
    participant DB as MySQL

    C->>Ctl: POST /updateStudent (StudentDetail)
    Note over Ctl: @Valid でボディを検証<br/>違反があればここで400
    Ctl->>Svc: updateStudent(studentDetail)

    rect rgb(240, 248, 255)
        Note over Svc,DB: @Transactional の範囲<br/>この中で例外が出ると全部巻き戻る
        Note over Svc: ① verifyCoursesBelongTo<br/>DBを見ずに分かる矛盾だけ見る
        Note over Svc: ② verifyEmailIsNotTaken
        Svc->>Repo: countLivingStudentsByEmail(email, 自分のID)
        Repo->>DB: SELECT COUNT(*) (削除済みは除く)
        DB-->>Repo: 0
        Repo-->>Svc: 0

        Svc->>Repo: updateStudent(student)
        Repo->>DB: UPDATE students SET ... WHERE id = ? AND is_deleted = false
        DB-->>Repo: 1 件
        Repo-->>Svc: 1

        loop コース1件ごと
            Note over Svc: studentId を親のIDで上書き
            Svc->>Repo: updateStudentCourse(studentCourse)
            Repo->>DB: UPDATE students_courses ... WHERE id = ? AND student_id = ?
            DB-->>Repo: 1 件
            Repo-->>Svc: 1
        end
        Note over Svc,DB: 例外が出ずに抜ける → ここでコミット
    end

    Svc-->>Ctl: void
    Ctl-->>C: 200 OK ("更新処理が成功しました。")
```

## 検証の順番と、その順番にした理由

```
① verifyCoursesBelongTo      → 400   リクエスト内の矛盾
② verifyEmailIsNotTaken      → 409   他人とメールアドレスが重複
③ updateStudent が0件        → 404   受講生が存在しない／削除済み／IDが無い
④ updateStudentCourse が0件  → 404   他人のコース／存在しないコース
```

**コードは4行並んでいるだけで、順番の意図が書かれていない。**

```java
verifyCoursesBelongTo(studentCourses, student.getId());    // ①
verifyEmailIsNotTaken(student.getEmail(), student.getId()); // ②
if (repository.updateStudent(student) == 0) { ... }         // ③
for (StudentCourse studentCourse : studentCourses) { ... }  // ④
```

### 意図: 「DBを見ずに分かる誤り」を先に返す

```
400（リクエストだけで判定できる矛盾）  ← 必ず先
404（DBに問い合わせないと分からない）  ← 後
```

**この順番を逆にすると、同じリクエストでもDBの状態によって返るステータスが変わる。**
クライアントから見て「何を直せばいいか」が安定しない。

ADR-0020 Q8 のコード案は別の順番だったが、**意図的に外している。**

### ①が検査を「しない」条件がある

```
親の student.id が null  → 検査せずに通す
```

検査すると、**コース側に `studentId` が入っていれば400、入っていなければ404**になる。

```
IDを省略したリクエストの応答が、無関係な項目（コース側の studentId）に左右される
```

ADR-0020 Q6 が「IDの省略は404」と決めているため、そちらに寄せている。
**本来400が正しい**点はQ6自身に記録済みで、ADR-0022（URLのREST化）で `id` をパス変数に移したときに400へ変わる。

## 異常系: 2件目のコースが他人のものだった場合

**ここが図にする一番の理由。** 1件目は既に `UPDATE` が走っている。

```mermaid
sequenceDiagram
    autonumber
    actor C as クライアント
    participant Ctl as StudentController
    participant Svc as StudentService
    participant Repo as StudentRepository
    participant DB as MySQL
    participant GEH as GlobalExceptionHandler

    C->>Ctl: POST /updateStudent (コース2件。2件目は他人のもの)
    Ctl->>Svc: updateStudent(studentDetail)

    rect rgb(255, 245, 245)
        Note over Svc,DB: @Transactional の範囲
        Svc->>Repo: updateStudent(student)
        Repo->>DB: UPDATE students (名前を変更)
        DB-->>Svc: 1 件 ... 成功している

        Svc->>Repo: updateStudentCourse(1件目)
        Repo->>DB: UPDATE students_courses (コース名を変更)
        DB-->>Svc: 1 件 ... 成功している

        Svc->>Repo: updateStudentCourse(2件目)
        Repo->>DB: UPDATE ... WHERE id = ? AND student_id = ?
        Note over DB: student_id が一致しないので0件
        DB-->>Svc: 0 件
        Note over Svc: throw StudentCourseNotFoundException
    end

    Note over Svc,DB: RuntimeException なのでロールバック<br/>名前の変更も1件目のコース名も巻き戻る
    Svc-->>GEH: StudentCourseNotFoundException
    GEH->>GEH: ログに INFO で記録（requestId 付き）
    GEH-->>C: 404 + ProblemDetail
```

### 実測結果

```
送った内容   受講生の名前を変更 + コース2件（2件目は他人のもの）
            ↓
返った内容   404
DBの状態     名前も、1件目のコース名も、変更されていなかった
```

**「2件目で失敗したら1件目も巻き戻る」という事実は、ソースのどこにも書いていない。**
`@Transactional` という1行のアノテーションの意味であって、コードではない。

```java
@Transactional                                       // 180行目。これだけ
public void updateStudent(StudentDetail studentDetail) {
```

### なぜロールバックされるのか

**`@Transactional` の既定のロールバック対象は `RuntimeException` と `Error` だけ。**
自作の例外4つはすべて `RuntimeException` を継承しているので巻き戻る。

**検査例外にしていたら、既定の設定では例外が飛んでもコミットされていた**（実測で確認）。
これは最も危険な形で、**クライアントは500を受け取るのにDBは書き換わっている。**

ただし `@Transactional(rollbackFor = Exception.class)` を付ければ検査例外でも巻き戻る。
**ロールバックは非検査例外を選ぶ理由ではない。** 理由は ADR-0028 にある。

## 失敗の分岐の一覧

| どこで | 条件 | ステータス | 巻き戻るか |
|---|---|---|---|
| Controller | `@Valid` 違反 | 400 | **トランザクション未開始**（入る前） |
| ① | コースの `studentId` が親と食い違う | 400 | DBに触っていない |
| ② | 他の生きている受講生とメール重複 | 409 | DBに触っていない（`SELECT` のみ） |
| ③ | `UPDATE students` が0件 | 404 | 更新なし |
| ④ | `UPDATE students_courses` が0件 | 404 | **③と、それまでのループ分が巻き戻る** |
| DB | 一意制約違反（②をすり抜けた） | 409 | **巻き戻る** |
| DB | 接続不能・タイムアウト | 503 | **巻き戻る** |

**④ の行だけが特殊。** 他はDBを変更する前に止まるが、④は既に変更した後に止まる。

## この図の更新ルール

1. **`StudentService.updateStudent` の検証順を変えたら、同じPR内でこの図も更新する。**
   順番が意図を持っているため、**変えるときは理由をADRに書く。**
2. `@Transactional` を外す・付ける範囲を変えたら、**ロールバックの記述を直す。**
3. ADR-0021（リクエストクラスの分離）と ADR-0022（URLのREST化）を実装すると
   **①の分岐と ③の「IDが無い場合」が消える。** 実装時にこの図を作り直す。
