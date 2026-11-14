# 実装ログ

動画の課題ごとに「何を作ったか・どこを触ったか」だけを記録する。
設計の理由や文法の解説は各ファイルのコメントに書く。

---

## 動画29の課題：受講生情報の更新処理

**課題の指示（動画29 45:02〜46:55）**

- registerStudent.html をほぼコピペして受講生更新画面を作る
- 一覧の名前を `<a>` タグにして、IDに基づいた更新画面を開けるようにする
- GETでパラメータのIDを受け取り、1件だけ検索するリポジトリを作る
- 取得したデータを更新画面に表示する（新規登録のような空の器ではない）
- POSTで更新する。INSERTがUPDATEになるだけ

### 新規作成

| ファイル | 内容 |
|---|---|
| `src/main/resources/templates/updateStudent.html` | 受講生更新画面。registerStudent.html のコピーに hidden のID追加 |

### 変更

| ファイル | 追加・変更したもの |
|---|---|
| `repository/StudentRepository.java` | `searchStudent(String)` / `searchStudentCourses(String)` / `updateStudent(Student)` / `updateStudentCourse(StudentCourse)` の4メソッド。`@Update` のimport追加 |
| `service/StudentService.java` | `searchStudent(String)` / `updateStudent(StudentDetail)` の2メソッド |
| `controller/StudentController.java` | `@GetMapping("/updateStudent")` / `@PostMapping("/updateStudent")` の2メソッド。`@RequestParam` のimport追加 |
| `templates/studentList.html` | 名前の `<td>` をリンクに変更。`@{/updateStudent(id=${...})}` |

### 画面の流れ

```
/studentList  名前をクリック
     │
     ▼  GET /updateStudent?id=xxx
@RequestParam で id を受け取る
     │
     ▼  service.searchStudent(id)
students を1件 + students_courses を該当分だけ検索
     │
     ▼  model.addAttribute("studentDetail", ...)
updateStudent.html に既存の値が入った状態で表示
     │
     ▼  POST /updateStudent
@ModelAttribute で StudentDetail に詰め直す
     │
     ▼  service.updateStudent(studentDetail)
UPDATE students      WHERE id = #{id}
UPDATE students_courses WHERE id = #{id}   ← コース件数分ループ
     │
     ▼  redirect:/studentList
```

### 登録処理との違い

| | 登録（registerStudent） | 更新（updateStudent） |
|---|---|---|
| ID | Serviceで `UUID.randomUUID()` を採番 | **採番しない。** hiddenで送られてきたIDを使う |
| SQL | `INSERT INTO` | `UPDATE ... WHERE id = #{id}` |
| 画面の初期値 | 空（`new Student()`） | DBから取得した既存の値 |
| コース情報 | 1件だけ新規作成 | **持っている件数だけ**入力欄が出る |
| 日付 | Serviceで now / +1年 を設定 | **触らない**（UPDATE対象外） |
| is_deleted | SQLに `false` を直書き | **触らない**（UPDATE対象外。動画31で扱う） |

### 意図的に入れていないもの

- バリデーション（動画35）
- 論理削除の操作（動画31）
- コース情報の追加・削除（更新のみ。既存行のコース名だけ変更できる）
- 受講開始日・修了予定日の編集（UPDATE文に含めていないため既存値が保持される）
