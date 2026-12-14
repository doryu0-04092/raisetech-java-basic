# 受講生管理システム ER図

RaiseTech Javaコース 動画21「実際に構築するWebアプリの解説とテーブル設計」

**対応マイグレーション: V5 まで適用した状態**（`src/main/resources/db/migration/`）
更新ルールは末尾の「このER図の更新ルール」を参照。

## 目的・要件

- **目的**: 受講生の個人情報や、何のコースを受けたかを管理したい
- **要件**:
  - 受講生情報を検索・登録・更新・削除できること
  - 受講生のコース情報を検索・登録・更新・削除できること
- **技術要件**: Java / Spring Boot / MyBatis / MySQL

## ER図

**記法の約束: 列コメントの先頭の `*` は `NOT NULL` を表す。** `*` が付いていない列は NULL を許容する。
ER図の記法に NULL 可否を表す書き方が無いためこの印で代用している。
**省略した場合の挙動がこれで変わる**（`NOT NULL` の列を省略すると500、NULL許容の列は静かに NULL が入る。ADR-0009）。

```mermaid
erDiagram
    students ||--o{ students_courses : "1人が複数コースを受講できる"
    students_courses ||--|| course_statuses : "1コースにつき状態1件"

    students {
        VARCHAR(36)  id        PK "* ID"
        VARCHAR(100) name         "* 名前（フルネーム）"
        VARCHAR(100) kana_name    "* フリガナ"
        VARCHAR(50)  nickname     "ニックネーム"
        VARCHAR(255) email        "* メールアドレス"
        VARCHAR(100) area         "住んでる地域（市区町村）"
        INT          age          "年齢"
        VARCHAR(10)  gender       "性別"
        VARCHAR(255) remark       "備考"
        BOOLEAN      is_deleted   "* 削除フラグ（論理削除）。既定値 false"
        VARCHAR(300) email_key UK "一意判定用の生成列。削除済みはIDを混ぜる"
    }

    students_courses {
        VARCHAR(36)  id          PK "* ID"
        VARCHAR(36)  student_id  FK "* 受講生情報のID"
        VARCHAR(100) course_name    "* コース名"
        DATE         start_date     "* 受講開始日"
        DATE         end_date       "* 受講修了予定日"
    }

    course_statuses {
        VARCHAR(36) id         PK    "* ID"
        VARCHAR(36) course_id  FK,UK "* 受講生コース情報のID"
        VARCHAR(20) status           "* 受講状態（仮登録・本登録・受講中・受講終了）"
        DATETIME    updated_at       "* この状態になった日時"
    }
```

### カーディナリティは「DBが許す形」であって「業務ルール」ではない

`||--o{` は **0件以上**を表す。これは**DBの実態としては正しい**。
MySQL に「子の行が1件以上あること」を強制する手段が無いためである。

一方で**アプリはコース0件を許していない。**

```
DB          コース0件の受講生を作れる（制約が無い）
API         コース0件のリクエストは400で弾かれる（StudentDetail の @NotEmpty）
```

この差はアプリ側でしか埋められない（ADR-0020 Q9・Q11、ADR-0003）。
**この図だけを読んで「コース0件が正常系」と判断してはいけない。**

### `course_statuses` を1対1にした理由

`||--||` は 1コースにつき状態がちょうど1件であることを表す。
`course_id` の UNIQUE 制約で保証している（ADR-0035）。

**履歴は残さない。** 状態が変わったら行を上書きする。
履歴が要るようになったら、この UNIQUE 制約を外して行を増やす形に拡張する。

**ただし、ここも「DBが許す形」と「アプリの保証」がずれうる。**
コースを作ったら同じトランザクションで状態も作るため、API経由では状態の無いコースは
できない。しかしSQLを直接叩けば作れる。その場合、取得時に
そのコースの状態だけがレスポンスから欠ける（コースは返る）。

### 図に書けていない制約

記法上表現できないものをここに挙げる。実物の正は `SHOW CREATE TABLE`。

| 制約 | 実物 |
|---|---|
| 外部キーの参照動作 | `ON DELETE RESTRICT` / `ON UPDATE RESTRICT`（親を消せない・IDを変えられない） |
| 索引 | `KEY idx_students_courses_student_id (student_id)` |
| 生成列 | `email_key`（後述。`INSERT` / `UPDATE` に書くとエラー） |
| 一意制約 | `uk_course_statuses_course_id UNIQUE (course_id)`（1コース1行） |
| 値の制約 | `ck_course_statuses_status CHECK (status IN (...))`（4つの状態のみ。V5） |

## 1対多にした理由

受講生は複数のコースを受講しうる（Javaコース受講後にデザインコースを追加するなど）。

もし受講生テーブルの中にコース情報を持たせると、同じ人が受講コースの数だけ行として重複する。

| id | 名前 | 年齢 | 地域 | コース |
|---|---|---|---|---|
| 1 | 江並 公史 | 37 | 奈良県 | Javaコース |
| 2 | 江並 公史 | 37 | 奈良県 | デザインコース |

この持ち方には次の問題がある。

1. **更新漏れが起きる** — 名前や年齢を変えたとき、片方だけ更新すると情報が食い違う
2. **更新コストが上がる** — コース1件を変えたいだけなのに、全行の個人情報を更新する必要がある
3. **件数が正しく数えられない** — 「受講生は何人か」を数えると、複数コース受講者が重複して数えられる

そのため受講生とコースを別テーブルに分け、`students_courses` 側が `student_id` を持つ形にした。

## 外部キーをコース側に持たせた理由

`students` 側にコースのIDを持たせようとすると、コースは複数あるため1つのカラムに複数のIDを入れることになる（カンマ区切りなど）。これは結合が煩雑になる。

一方、コース側から見た受講生は必ず1人なので、`students_courses.student_id` に1つだけ持たせれば一意に紐づく。

受講生側からコース情報を取得したい場合は、`JOIN` で結合して取得する。

```sql
SELECT s.name, sc.course_name, sc.start_date, sc.end_date
FROM students s
JOIN students_courses sc ON s.id = sc.student_id;
```

## カラム追加の履歴

ER図は「現在の状態」だけを表すため、どのマイグレーションで入った列かはここに残す。

| マイグレーション | 内容 |
|---|---|
| `V1__create_students_tables.sql` | `students` / `students_courses` を新規作成 |
| `V2__add_remark_and_is_deleted.sql` | `students` に `remark` と `is_deleted` を追加 |
| `V3__change_date_type_and_add_email_unique.sql` | `students_courses` の `start_date` / `end_date` を `DATETIME` → `DATE NOT NULL` に変更。`students` に `email_key`（生成列）と UNIQUE 制約を追加 |
| `V4__create_course_statuses.sql` | `course_statuses` を新規作成。既存の全コースに「仮登録」を投入 |
| `V5__add_status_check_to_course_statuses.sql` | `course_statuses.status` を4つの状態に縛る CHECK 制約を追加 |

### `is_deleted` の実際の型

DDLには `BOOLEAN` と書いているが、MySQLに `BOOLEAN` 型は存在せず **`TINYINT(1)` の別名**として扱われる。
そのため `SHOW CREATE TABLE` では `tinyint(1)` と表示される。ER図上は意図が伝わる `BOOLEAN` 表記で揃えている。

Java側は `Boolean`（ラッパー型）で受ける。`boolean`（プリミティブ型）にすると
Lombokのゲッターが `isDeleted()` になり、JavaBeanのプロパティ名が `deleted` に変わって
MyBatis・Jackson・Thymeleafの3者で名前が食い違う（詳細は `model/Student.java` のコメント）。

### `email_key` は生成列

この列だけは**アプリが値を入れない。** `is_deleted` と `email` からDBが自動計算する。
`INSERT` / `UPDATE` 文に書くとエラーになる。

```
生きている行  email_key = email そのもの              ← ここ同士でだけ衝突する
削除済みの行  email_key = <id>@<email>                ← id が入るので絶対に衝突しない
```

**論理削除した受講生が同じメールアドレスで再登録できるようにするための仕掛け**である。
単純な `UNIQUE (email)` だと削除済みの行が枠を占有し、再登録が永久にできなくなる。

ER図の記法では「生成列であること」を表現できないため、ここに記す。
計算式と判断の経緯は `V3__change_date_type_and_add_email_unique.sql` のコメントにある。

## このER図の更新ルール

このファイルは**手書きで維持している**。生成ツールを入れていないため、放置すると実物とずれる。
実際に V2 で追加した `remark` / `is_deleted` が長期間この図に反映されておらず、
`is_deleted` の設計を検討する際に図を根拠にできない状態になっていた。

そのため以下をルールとする。

1. **`db/migration/` に `CREATE TABLE` または `ALTER TABLE` を含むファイルを追加したら、同じPR内でこのER図も更新する。**
   別PRに分けない。分けた時点でずれる。
2. 更新したら冒頭の「対応マイグレーション」の版数と「カラム追加の履歴」の表も直す。
3. 正しい現在の状態は常にDB本体から取る。記憶やこの図から書き起こさない。

   ```bash
   docker exec mysql-study mysql -uroot -proot --default-character-set=utf8mb4 \
     -e "SHOW CREATE TABLE raisetech.students\G"
   ```
4. このルールが守られない回数が増えたら、手書きをやめて生成ツール（`tbls` など）の導入を検討する。
