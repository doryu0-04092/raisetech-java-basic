# ADR-0015: students_courses の主キーを連番にする案は、認証認可の実装後まで保留する

- **ステータス**: 承認
- **日付**: 2026-11-19
- **関連**: ADR-0003, ADR-0010, ADR-0013, ADR-0014

## 文脈

`students_courses.id` は `VARCHAR(36)` でUUIDを保持している（ADR-0003）。
これを `INT AUTO_INCREMENT` の連番に変える案を検討した。

案の根拠は「コース情報のIDは内部でJOINするためのものであり、
外部に出ないのだからUUIDは過剰」というものだった。

### 前提の検証結果

**挙げられた2つの前提は、いずれも現状では成立していない。**

1. **「外部に出ない」は成立しない。**
   `StudentCourse` に `@JsonIgnore` 等の指定はなく、`@Getter` が付いた通常のフィールドのため、
   Jacksonが `studentCourses[].id` をレスポンスに含めている。
   さらに `updateStudentCourse` は `WHERE id = #{id}` でクライアントの送った値を使うため、
   **IDはAPIの契約に組み込まれている**（出力されるだけでなく、送り返す必要がある）。

2. **「JOINの基準」も成立しない。**
   JOINに使うのは外部キーの `student_id` であり、`students_courses.id` ではない。
   このIDの役目は UPDATE / DELETE で1行を特定することだけ。

### 技術的な指摘は正しい

前提は成立しないが、**UUIDを `VARCHAR(36)` で主キーに持つコストの指摘自体は正当である。**

- `INT` 4バイトに対し `VARCHAR(36)` は36バイト＋可変長オーバーヘッド
- **InnoDBのセカンダリインデックスは内部に主キーの値を持つ。**
  既存の `idx_students_courses_student_id` の各エントリが36バイトの主キーを抱えている
- UUIDv4はランダムなため、クラスタインデックスの途中に挿入され**ページ分割が頻発する**。
  連番なら常に末尾追加で済む

規模が大きければ連番が正解になる。現在10行規模のため性能上の意味はない。

性能だけを目的とするなら、連番化より `BINARY(16)` 化（36→16バイト、`UUID_TO_BIN()` /
`BIN_TO_UUID()`）の方が効果が大きい。ただしSQLの出力が読めなくなり学習中の負担が大きい。

## 決定

**現時点では連番化しない。以下の順序で、前提を満たしてから実施を再検討する。**

```
① コースIDをコントローラーで外部に出さない形に変更する
     → 前提「外部に出ない」が成立する
     → クライアントが送り返せなくなるため、更新経路の変更も同時に必要
② 認証・認可を実装し、所有者チェックを入れる（ADR-0010 の保留事項）
     → 推測可能なIDでも安全になる
③ ①②の完了後に、連番化を再検討する
```

## 保留する理由

### 1. 認証が無い状態では、既存のIDOR相当の穴を実質的に拡大する

ADR-0010 に記録したとおり、`UPDATE ... WHERE id = #{id}` は所有者を検証しておらず、
**認証機構が存在しないため現時点では所有者チェックが実装できない。**

この状態でIDを連番にすると、`1, 2, 3, ...` を順に指定するだけで
全員のコース情報を書き換えられる。UUIDであれば推測は事実上不可能。

**つまり現状、UUIDの推測不能性が「認可の代用品」として働いている。**
これはセキュリティ・バイ・オブスキュリティであり、単独の防御として数えるべきものではない。
しかし取り除けば、保留中の穴が実際に広がる。

### 2. 連番は件数を漏らす

`id: 4821` が返れば、登録件数の概算が外部から分かる。

### 3. ID戦略が混在する

`students` はUUID、`students_courses` は連番となり、
テーブル追加のたびに「どちらにするか」の判断が発生する。
`ValidationPattern.UUID`（ADR-0014）の適用対象も不揃いになる。

### 4. 採番の責任が非対称になる

```java
student.setId(UUID.randomUUID().toString());   // 受講生はアプリが採番
// コースはDBが採番するため、ここには何も書かない   ← 非対称になり読みにくい
```

## 実施する場合に必要な作業

記録として残す。

1. Flyway `V3`: `ALTER TABLE students_courses MODIFY id INT NOT NULL AUTO_INCREMENT`
2. `StudentCourse.id` を `String` → `Integer`
3. `@Pattern` が使えなくなる（`CharSequence` 専用）。`ValidationPattern.UUID` の適用先が1つ減る
4. Mapper XML の `<insert>` に `useGeneratedKeys="true" keyProperty="id"` を追加
5. `StudentService#initStudentCourse` の `setId(UUID.randomUUID()...)` を削除
6. `docs/postman/StudentManagement.postman_collection.json` の更新
7. `docs/er-diagram.md` の更新

なお `students_courses.id` を参照している外部キーは存在しないため、
型変更そのものは当該列に閉じている（`student_id` が `students.id` を参照する向きは別の話）。

## 残る課題

- ①の「コースIDを外部に出さない」は、更新経路の設計変更を伴う。
  リクエストボディからIDを追い出す方向は、ADR-0013 の「更新時のid必須化が未解決」とも
  同じ系列の課題であり、まとめて設計するのが自然。
- ②は認証の導入時期に依存する。カリキュラム上は未定。
