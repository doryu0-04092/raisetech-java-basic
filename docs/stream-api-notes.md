# 現在使っているメソッド一覧（動画25時点）

自作コード内で呼んでいるメソッドは全13種類。`grep` で抽出した実測値。

## A. Stream 系（4種）

ループの代わりに使う。**メソッド名が仕事を決め、ラムダはその仕事に必要な判断だけを渡す。**

### `.stream()` — 流れに載せる

```java
対象のリスト.stream()
```

引数なし。加工もしない。「ここから Stream の処理を始める」という宣言だけ。

```java
students.stream()          // List<Student> → Stream<Student>
```

### `.filter()` — 残すものを選ぶ（for + if に相当）

```java
.filter( 1件につける名前 -> 残す条件 )
//                          ↑ true なら残す / false なら捨てる
```

- 渡すもの：**判定式**（`boolean` を返すもの）
- 件数：**減る**（0件になることもある）
- 型：**変わらない**

```java
.filter(studentCourse -> student.getId().equals(studentCourse.getStudentId()))
// 「この受講生のIDと一致するコースだけ残す」
```

### `.map()` — 中身を別のものに置き換える（for + 詰め替えに相当）

```java
.map( 1件につける名前 -> 置き換えた後のもの )
```

- 渡すもの：**変換後の値**（何の型でもよい）
- 件数：**変わらない**（10件入れば10件出る）
- 型：**変わる**（ラムダが返した型になる）

```java
.map(student -> {
      StudentDetail studentDetail = new StudentDetail();
      studentDetail.setStudent(student);
      ...
      return studentDetail;     // ← ラムダの return。この型が後続の型になる
    })
// Stream<Student> → Stream<StudentDetail>
```

複数行やるときは `{ }` で囲み、`return` が必須になる。1つの式で済むなら両方省略できる。

**注意：** `Map<K, V>` 型とは無関係。キーも値もない。単に「1件を1件に置き換える」だけ。

### `.toList()` — 流れを List に戻す

```java
.toList()
```

引数なし。ラムダも取らない。Stream の処理を終わらせて `List` にする。

```java
.toList()                  // Stream<StudentDetail> → List<StudentDetail>
```

- Java 16 以降で使える。このプロジェクトは Java 21 なので可
- 古い書き方は `.collect(Collectors.toList())`（`import java.util.stream.Collectors;` が必要）
- **返るリストは変更不可。** あとから `.add()` すると `UnsupportedOperationException`

## B. 比較（1種）

### `.equals()` — 内容が同じか

```java
文字列A.equals(文字列B)
```

`String` の比較は必ずこれを使う。`==` は**参照の同一性**を見るため、DBから取得した別インスタンスの文字列は内容が同じでも `false` になる。

```java
student.getId().equals(studentCourse.getStudentId())
```

## C. Lombok が生成しているもの（4種）

ソースコードに定義は存在しない。`@Getter` / `@Setter` からコンパイル時に生成される。

### ゲッター

```java
オブジェクト.get + フィールド名の先頭大文字()
```

- 引数：**なし**
- 戻り値：そのフィールドの値

```java
student.getId()                  // private String id;        より
studentCourse.getStudentId()     // private String studentId; より
```

### セッター

```java
オブジェクト.set + フィールド名の先頭大文字( 入れたい値 )
```

- 引数：**フィールドと同じ型の値を1つ**
- 戻り値：なし（`void`）
- 中身は `this.フィールド = 引数;` の代入1行

```java
studentDetail.setStudent(student);
studentDetail.setStudentCourses(コース一覧);
```

**注意：** リストを渡しても**コピーは作られない**。参照の代入なので、渡した側と中身は同一オブジェクト。

## D. 自作メソッド（3種）

### `searchStudentList()` / `searchStudentCourseList()`

```java
service.searchStudentList()        // List<Student> が返る
service.searchStudentCourseList()  // List<StudentCourse> が返る
```

- 引数：**なし**（全件検索のため）
- 定義：`StudentRepository`（interface。実装は MyBatis が実行時に生成）
- `StudentService#searchStudentList` が呼ぶ（以前は `StudentController` が呼んでいた）

### `convertStudentDetails()`

```java
converter.convertStudentDetails( 受講生の一覧, コース情報の一覧 )
```

- 引数：**2つ**（`List<Student>` と `List<StudentCourse>`）
- 戻り値：`List<StudentDetail>`
- 定義：`StudentDetailConverter`（`@Component`。`service` パッケージの package-private クラス）

## E. Spring（1種）

### `SpringApplication.run()`

```java
SpringApplication.run( 起動クラス.class, args )
```

- 引数：**2つ**（起動クラスの `.class` と、`main` が受け取った `args`）
- `Application.main` の中だけに書く。アプリ全体の起動処理

## F. インスタンス生成（1種）

### `new StudentDetail()`

```java
new StudentDetail()
```

引数なしのコンストラクタ。生成時点では両フィールドが `null` なので、
`setStudent` と `setStudentCourses` の**両方を呼ばないと JSON が片側 `null` になる**。

---

## ラムダの読み方（3行で）

> **`.メソッド名`** ── 仕事の種類を選ぶ。回し方（何回・どう溜める）は任せる
> **`->` の左** ── 流れてくる1件に付ける名前。値は向こうがくれる。自由に改名できる
> **`->` の右** ── そのメソッドが要求している答えを書く（下表）

| メソッド | 右に書くもの | 返す型 |
|---|---|---|
| `.filter(...)` | 残すかどうかの判定 | `boolean` |
| `.map(...)` | 置き換えた後のもの | 任意の型 |
| `.forEach(...)` | やること（返さない） | なし |
| `.toList()` | **ラムダを取らない** | — |

`filter` の右に値を書いたり、`map` の右に `true` を書いたりするとコンパイルエラーになる。
**「欲しいものを書いてメソッドを選ぶ」のではなく「メソッドを選ぶと右の形が決まる」。**

なお `->` があっても繰り返しとは限らない。繰り返すかどうかはメソッド名が決める。

```java
.orElseThrow(() -> new StudentNotFoundException(id));   // ラムダだが繰り返しは0回
```
