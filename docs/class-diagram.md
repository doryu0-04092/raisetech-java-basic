# 受講生管理システム クラス図

RaiseTech Javaコース 動画37「開発の流れと手法」

**対応コミット時点のクラス数: 14**（`src/main/java/com/raisetech/studentmanagement/`）
更新ルールは末尾を参照。

## この図で分かること・分からないこと

| 知りたいこと | この図で分かるか |
|---|---|
| 変更をどの層に入れるか | **分かる**（ただしパッケージ名からも分かる） |
| どのクラスがどのクラスを呼ぶか | **分かる** |
| `StudentDetailConverter` がクラスごと非公開であること | **分かる**（`<<package-private>>` と書いてある） |
| どの例外が何番のステータスになるか | **分からない** → `exception-mapping.md` |
| 失敗したときに何がどこまで巻き戻るか | **分からない** → `sequence-update-student.md` |

**この図の情報量はパッケージ構成とほぼ等しい。** 層が一直線で分岐が無いためである。
それでも置いているのは、逆流が発生したときに一目で分かる基準として使うため。

## 全体図

**記法の約束**

| 記法 | 名前 | 見た目 | 意味 |
|---|---|---|---|
| `..>` | 依存 | 点線＋矢印 | **使うだけ。** 引数・戻り値・ローカル変数 |
| `-->` | 関連 | 実線＋矢印 | **フィールドで保持している協力相手。** 仕事を頼む |
| `o--` | 集約 | 実線＋白い菱形 | **フィールドで保持している中身。** 仕事は頼まない。**中身は単体でも存在できる** |
| `<\|--` | 継承 | 実線＋白い三角 | `extends`。「例外クラスの階層」で使用 |

**`-->` と `o--` はどちらも「フィールドで保持」だが、役割が違うため分けている。**

```
StudentService --> StudentRepository    仕事を頼む相手
StudentDetail  o-- Student              ただの入れ物。仕事を頼んでいない
```

`o--`（白い菱形）を使い、`*--`（黒い菱形＝コンポジション）は**使わない。**
コンポジションは「中身は入れ物が無いと存在できず、入れ物と一緒に消える」を主張するが、
このコードでは成立しない。

```java
// ① 中身が入れ物より先に生まれている（StudentDetailConverter）
StudentDetail studentDetail = new StudentDetail();
studentDetail.setStudent(student);        // student は先に存在している

// ② 中身が入れ物の外に出ていく（StudentService.registerStudent）
Student student = studentDetail.getStudent();
repository.registerStudent(student);      // 同じインスタンスを外に渡している

// ③ 中身が単体で返ってくる経路がある（StudentRepository）
Student searchStudent(String id);         // StudentDetail を経由しない
```

```mermaid
classDiagram
    direction LR

    class StudentController {
        +getStudentList(StudentSearchCondition) List~StudentDetail~
        +getStudent(id) StudentDetail
        +registerStudent(StudentDetailCreateRequest) ResponseEntity
        +updateStudent(id, StudentUpdateRequest) ResponseEntity
        +addStudentCourse(id, StudentCourseCreateRequest) ResponseEntity
        +updateStudentCourse(id, courseId, StudentCourseUpdateRequest) ResponseEntity
        +updateCourseStatus(id, courseId, CourseStatusUpdateRequest) ResponseEntity
        -studentLocation(studentId) URI
    }

    class StudentService {
        +searchStudentList(StudentSearchCriteria) List~StudentDetail~
        +searchStudent(id) StudentDetail
        +registerStudent(StudentDetail) StudentDetail
        +updateStudent(Student) void
        +addStudentCourse(studentId, StudentCourse) StudentCourse
        +updateStudentCourse(StudentCourse) void
        +updateCourseStatus(studentId, courseId, CourseStatusValue) void
        -registerInitialCourseStatus(StudentCourse, updatedAt) CourseStatus
        -initStudentCourse(StudentCourse, Student, startDate)
        -searchCourseStatuses(List~StudentCourse~) List~CourseStatus~
        -verifyEmailIsNotTaken(email, excludeId)
    }

    class StudentDetailConverter {
        <<package-private>>
        +convertStudentDetails(students, courses, statuses) List~StudentDetail~
    }

    class StudentRepository {
        <<interface>>
        +searchStudents(StudentSearchCriteria) List~Student~
        +searchStudentCoursesByStudentIds(ids) List~StudentCourse~
        +searchStudent(id) Student
        +searchStudentCourses(studentId) List~StudentCourse~
        +countLivingStudentsByEmail(email, excludeId) int
        +registerStudent(Student) void
        +registerStudentCourse(StudentCourse) void
        +searchCourseStatusesByCourseIds(courseIds) List~CourseStatus~
        +registerCourseStatus(CourseStatus) void
        +updateStudent(Student) int
        +updateStudentCourse(StudentCourse) int
        +updateCourseStatus(courseId, studentId, status, updatedAt) int
    }

    class StudentDetail {
        +Student student
        +List~StudentCourse~ studentCourses
        +List~CourseStatus~ courseStatuses
    }

    class Student
    class StudentCourse
    class CourseStatus
    class CourseStatusValue {
        <<enumeration>>
        仮登録
        本登録
        受講中
        受講終了
    }
    class StudentDetailCreateRequest {
        +StudentCreateRequest student
        +List~StudentCourseCreateRequest~ studentCourses
        +toStudentDetail() StudentDetail
    }

    class StudentCreateRequest
    class StudentUpdateRequest
    class StudentCourseCreateRequest
    class StudentCourseUpdateRequest
    class CourseStatusUpdateRequest
    class StudentSearchCondition
    class StudentSearchCriteria
    class ValidationPattern

    StudentController --> StudentService
    StudentController ..> StudentDetailCreateRequest
    StudentController ..> StudentUpdateRequest
    StudentController ..> StudentCourseCreateRequest
    StudentController ..> StudentCourseUpdateRequest
    StudentController ..> CourseStatusUpdateRequest
    StudentController ..> StudentCourse
    StudentController ..> StudentSearchCondition
    StudentController ..> StudentDetail
    StudentController ..> ValidationPattern
    StudentService --> StudentRepository
    StudentService --> StudentDetailConverter
    StudentService ..> StudentDetail
    StudentService ..> Student
    StudentService ..> StudentCourse
    StudentService ..> CourseStatus
    StudentDetailConverter ..> StudentDetail
    StudentDetailConverter ..> CourseStatus
    StudentRepository ..> Student
    StudentRepository ..> StudentCourse
    StudentRepository ..> CourseStatus
    StudentDetail o-- Student
    StudentDetail o-- StudentCourse
    StudentDetail o-- CourseStatus
    StudentDetailCreateRequest o-- StudentCreateRequest
    StudentDetailCreateRequest o-- StudentCourseCreateRequest
    StudentDetailCreateRequest ..> StudentDetail
    StudentUpdateRequest ..> ValidationPattern
    StudentCourseUpdateRequest ..> ValidationPattern
    CourseStatus o-- CourseStatusValue
    StudentSearchCondition ..> StudentSearchCriteria
    StudentSearchCondition ..> CourseStatusValue
    StudentSearchCriteria ..> CourseStatusValue
    CourseStatusUpdateRequest ..> CourseStatusValue
```


**例外への依存はこの図に描いていない。** `StudentService` は 4 つの例外を投げるが、
矢印を足しても「どの条件で投げるか」が分からないため情報として役に立たない。
条件とステータスの対応は `exception-mapping.md`、投げる順番は `sequence-update-student.md` にある。

## 層の構成

```
controller/  StudentController          HTTPの入口。変換だけ
  request/   StudentDetailCreateRequest 登録の入り口。ここが検証する
             StudentCreateRequest
             StudentCourseCreateRequest
             StudentUpdateRequest       受講生の更新の入り口。ここが検証する
             StudentCourseUpdateRequest コースの更新の入り口
             StudentSearchCondition     検索条件の入り口
service/     StudentService             業務の判断。例外を投げる側
             StudentDetailConverter     3つのリストを突き合わせる（package-private）
repository/  StudentRepository          DBアクセス。MyBatisのインターフェース
domain/      StudentDetail              受講生 + コース + 状態のまとまり。制約なし
             StudentSearchCriteria      検証済みの検索条件。リポジトリまで運ぶ
model/       Student, StudentCourse     テーブル1行に対応。制約なし
             CourseStatus               同上。状態の値は CourseStatusValue
validation/  ValidationPattern          正規表現の定数置き場
exception/   例外4つ + GlobalExceptionHandler
```

### 依存は一直線で、逆流が1件も無い

```
Controller → Service → Repository
```

ADR-0011 で `StudentConverter` を `controller/converter/` から `service/` に移している。
移す前は **Service が Controller のパッケージを参照していた**（逆流）。

**この図の主な用途は、同じ逆流が再発したときに矢印の向きで気付くこと。**

### `StudentDetailConverter` が `public` でない理由

`StudentService` だけが使う。公開すると Controller から直接呼べてしまい、
Service を経由しない経路ができる（ADR-0011）。

## 例外クラスの階層

ステータスとの対応は `exception-mapping.md` にある。ここは継承関係だけを示す。

```mermaid
classDiagram
    direction TB

    class RuntimeException {
        <<java.lang>>
    }
    class ResponseEntityExceptionHandler {
        <<Spring>>
    }

    RuntimeException <|-- StudentNotFoundException
    RuntimeException <|-- StudentCourseNotFoundException
    RuntimeException <|-- DuplicateEmailException

    ResponseEntityExceptionHandler <|-- GlobalExceptionHandler
```

### `RuntimeException` を継承している理由

**ロールバックではない。** `@Transactional` の既定のロールバック対象が
`RuntimeException` と `Error` だけであることは事実だが、
`@Transactional(rollbackFor = Exception.class)` を付ければ検査例外でも巻き戻る。
**どちらも実測で確認した**（ADR-0028）。

**本当の理由は、呼び出し元に回復の分岐が無いこと。**

```
呼び出し元は、それを受け取って「別の正常な処理」に進めるか
    ↓
進めない  →  非検査例外（扱いを強制しても throws が増えるだけ）
```

4つとも「ステータスコードを返す」以外にやることが無い。
加えて、検査例外にすると `throws` が処理しない中間層にまで伝播し、
ラムダの中（`StudentDetailConverter` の `.stream().map(...)`）では投げられない。

**この選択は ADR-0025 の順序（型 > ドキュメント）に反している。**
型に置けたものをドキュメントに下げた形で、その穴はテストが入るまで埋まっていない。

### `ResponseEntityExceptionHandler` を継承している理由

**これを外すと既存の4xxが全部500になる。**

Springが標準で用意している例外（リクエストの形式不正、メソッド不許可など）の
変換処理を親クラスが持っている。継承しないとその処理が失われる（ADR-0016）。

`handleMethodArgumentNotValid` と `handleHandlerMethodValidationException` は
**この親クラスのメソッドを上書きしている**（`@Override`）。新しく足したハンドラではない。

## このクラス図の更新ルール

このファイルは**手書きで維持している。** ER図と同じ理由で放置するとずれる。

1. **クラスを追加・削除・移動したら、同じPR内でこの図も更新する。**
2. メソッドの追加・削除は、**public なものだけ**反映する。private は図に出さない。
3. 冒頭の「クラス数」も直す。現在の数は次で取れる。

   ```bash
   find src/main/java -name "*.java" | wc -l
   ```
4. **矢印が逆向き（Service → Controller など）になったら、図を直す前にコードを直す。**
