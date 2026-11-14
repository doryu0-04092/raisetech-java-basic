# ADR-0005: 削除は論理削除で行う

- **ステータス**: 承認
- **日付**: 2026-11-15
- **関連**: ADR-0003, ADR-0009

## 文脈

要件に「受講生情報を削除できること」がある。
一方、受講生はコース情報を持ち、`students_courses` から外部キーで参照されている。
外部キーは `ON DELETE RESTRICT` なので、コースを持つ受講生は `DELETE` できない。

また、受講をキャンセルした受講生の記録を消すと、
過去に誰が何を受講したかという情報自体が失われる。

## 決定

物理削除（`DELETE`）を行わず、`students.is_deleted` に `true` を立てて
検索対象から外す**論理削除**とする。

```sql
is_deleted BOOLEAN NOT NULL DEFAULT false COMMENT '削除フラグ（論理削除）'
```

Java側は **`Boolean`（ラッパー型）** で受ける。

## 理由

- 外部キー制約と衝突しない
- 受講履歴が残る。「キャンセルした受講生」という状態を表現できる
- 誤操作からの復旧が `is_deleted = false` に戻すだけで済む

### `Boolean`（ラッパー型）にした理由

`boolean`（プリミティブ型）にすると Lombok が生成するゲッターが `isDeleted()` になり、
JavaBeanの規約上のプロパティ名が **`deleted`** に変わる。その結果:

| | 探す名前 |
|---|---|
| MyBatis（`map-underscore-to-camel-case`） | `isDeleted` |
| Jackson（JSONのキー） | `deleted` ← ずれる |
| Thymeleaf（`${...isDeleted}`） | `isDeleted` |

**3者で名前が食い違い、どれもエラーを出さずに値が欠落する。**
`Boolean` にすると `getIsDeleted()` が生成され、3者すべてが `isDeleted` で一致する。
この制約は `model/Student.java` のコメントにも書いてある。

## 影響

- **すべての検索クエリに `WHERE is_deleted = false` が必要になる。**
  書き忘れると削除済みの受講生が一覧に出る
- `is_deleted` が `NOT NULL` なので、**更新APIにこの列を含まないJSONを送ると500になる。**
  これが ADR-0009 で扱う問題の発端
- MySQLに `BOOLEAN` 型は存在せず `TINYINT(1)` の別名として扱われる。
  `SHOW CREATE TABLE` では `tinyint(1)` と表示される
- 本当に消したいデータ（個人情報の削除要求など）には対応できない。
  将来的に物理削除のバッチが別途必要になる可能性がある

## 検討した代替案

- **物理削除（`DELETE`）** — 却下。外部キー制約と衝突し、受講履歴も消える
- **`ON DELETE CASCADE` にして物理削除** — 却下。受講生を消すとコース履歴も連鎖で消える
- **削除済みレコードを別テーブルに移す** — 却下。学習段階では複雑すぎる
- **`deleted_at DATETIME`（削除日時をNULL許容で持つ）** — 検討の価値あり。
  削除フラグに加えて「いつ削除したか」が残る。
  また **NULL許容なので省略しても500にならず**、ADR-0009 の問題が軽くなる。
  現時点では講座の構成に合わせて `is_deleted` を採用している
