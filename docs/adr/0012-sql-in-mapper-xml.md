# ADR-0012: SQLをアノテーションではなくMapper XMLに書く

- **ステータス**: 承認
- **日付**: 2026-11-17
- **関連**: ADR-0002, ADR-0009

## 文脈

MyBatisでSQLを書く場所は2通りある。

1. **アノテーション** — `@Select("SELECT * FROM students")` をインターフェースのメソッドに付ける
2. **Mapper XML** — `resources/mapper/` のXMLにSQLを書き、メソッド名で紐づける

これまで1を使っていた。動画35で2への移行が課題として提示された。

移行前の `updateStudent` は、Javaの文字列連結でSQLを組み立てていた。

```java
  @Update("UPDATE students SET"
      + " name = #{name}, kana_name = #{kanaName}, nickname = #{nickname},"
      + " email = #{email}, area = #{area}, age = #{age}, gender = #{gender},"
      + " remark = #{remark}, is_deleted = #{isDeleted}"
      + " WHERE id = #{id}")
```

## 決定

**SQLは `src/main/resources/mapper/StudentRepository.xml` に書く。**
`StudentRepository` インターフェースはメソッドシグネチャとJavadocのみを持つ。

`application.properties` に XML の置き場所を宣言する。

```properties
mybatis.mapper-locations=classpath:/mapper/*.xml
```

## 理由

- **SQLがSQLとして書ける。** 文字列連結の `+ " "` と、行をまたぐときの
  スペースの付け忘れが消える。IDEのSQL構文ハイライトも効く
- **ADR-0009の案C（`COALESCE`）が現実的になる。** 全カラムに
  `col = COALESCE(#{col}, col)` を入れる変更を文字列連結の中で行うと、
  カッコの対応が目で追えない
- **動画36以降がXML前提で進む。** 先に移行しておかないと内容が噛み合わない
- **分岐のあるSQLを書くときXMLが必須になる。** `<if>` `<where>` `<foreach>` といった
  動的SQLはXMLでしか書けない（アノテーションでは `<script>` で囲う回避策になり読めない）

## 影響

- `StudentRepository.java` から `@Select` / `@Insert` / `@Update` と
  対応するimportを削除。`@Mapper` は残す
- **SQLとメソッド宣言が別ファイルに分かれる。** 片方だけ直す事故が起きうるので、
  メソッドを増減したらXMLも同じコミットで直す
- **紐づけはファイル名ではなく `namespace` と `id` で行う。** XMLのファイル名は
  `mapper-locations` のパターンに合っていれば何でもよい

## 注意点（移行時に踏みうる罠）

| 症状 | 原因 |
|---|---|
| `Invalid bound statement (not found)` | `mybatis.mapper-locations` を書いていない／`namespace` がインターフェースの完全修飾名になっていない／`id` がメソッド名と違う |
| `ClassNotFoundException` | `resultType` を完全修飾名で書いていない |
| 起動時にエラー | 同じメソッドにアノテーションとXMLの両方が残っている |

`map-underscore-to-camel-case` はXMLでもそのまま効くため、`resultMap` は不要。

## 検討した代替案

| 案 | 内容 | 判定 |
|---|---|---|
| アノテーションのまま | 現状維持 | **却下**。動画36が噛み合わず、ADR-0009の案Cが書けない |
| `type-aliases-package` で `resultType` を短縮 | `resultType="Student"` と書けるようにする | **保留**。完全修飾名の方が参照先が明示的。SQLが増えたら再検討 |
