# ADR-0014: UUIDの正規表現は定数に切り出し、カスタムアノテーションは作らない

- **ステータス**: 承認
- **日付**: 2026-11-19
- **関連**: ADR-0013

## 文脈

ADR-0013でリクエスト検証を追加した結果、同一のUUID正規表現が3箇所に重複した。

| ファイル | 項目 | メッセージ |
|---|---|---|
| `model/Student.java` | `id` | IDはUUID形式で指定してください |
| `model/StudentCourse.java` | `id` | コースIDはUUID形式で指定してください |
| `model/StudentCourse.java` | `studentId` | 受講生IDはUUID形式で指定してください |

正規表現は完全に同一で、`message` だけが異なる。
将来UUIDの形式を変える場合（v7対応など）、3箇所を直す必要がある。

ADR-0013には重複の事実は書いたが、**許容するか解消するかの判断は書いていなかった。**
コードからは「意図的に許容した」のか「気づいていない」のか区別できない状態だった。

## 決定

**`validation/ValidationPattern` に定数として切り出す。カスタムアノテーションは作らない。**

```java
public final class ValidationPattern {

  public static final String UUID =
      "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";

  private ValidationPattern() {
  }
}
```

```java
@Pattern(regexp = ValidationPattern.UUID, message = "IDはUUID形式で指定してください")
private String id;
```

### 成立条件

アノテーションの引数は**コンパイル時定数**でなければならない。
`static final` へのリテラル代入のみが該当し、メソッドの戻り値や非finalフィールドは使えない。

### 振る舞いは変わらない

コンパイル時に定数が展開されるため、クラスファイルには変更前と同一のリテラルが入る。
`javap -v` で確認済み。通る値・弾かれる値・エラーコード（`Pattern.*`）すべて変更前と同一。

## 却下した案

### 案B: カスタムアノテーション `@Uuid` を作る

```java
@Pattern(regexp = "^[0-9a-fA-F]{8}-...$")
@ReportAsSingleViolation
@Constraint(validatedBy = {})
public @interface Uuid { ... }
```

技術的にはこちらが上。`message` のデフォルトを持てるうえ、
`@Uuid` という名前が「UUIDである」という意図を直接表す（`@Pattern` は「何かの形」しか言わない）。

**それでも採らなかった理由は3つある。**

1. **読む側に前提知識を要求する。**
   `@Uuid` はBean Validationの標準語彙に存在しない。読んだ人は
   「標準か、自作か、どう動くか」を調べる必要がある。`@Constraint(validatedBy = {})`
   による合成制約の仕組みを知らないと理解できない。
   一方 `@Pattern(regexp = ValidationPattern.UUID)` は `@Pattern` を知っていれば全員読める。

2. **以後の判断の前例になる。**
   `@Uuid` を作ると、電話番号・郵便番号なども同じ流儀で作るのが自然になり、
   独自語彙が増え続ける。定数なら増えても1ファイルに並ぶだけで、語彙は増えない。

3. **エラーコードが変わり、外部契約に露出する。**
   `@ReportAsSingleViolation` を付けると違反コードが `Pattern.student.id` から
   `Uuid.student.id` に変わる。現在は400レスポンスにコードが含まれていないため影響はないが、
   動画36で `@ControllerAdvice` を入れてコードを返し始めると**API仕様の一部になる。**
   その後に案Bをやめるとクライアントが壊れる。

**この3つはいずれも「チーム開発なら案A」という結論に向かう。**
本プロジェクトは読み手が1人なので案Bも成立するが、
現場での妥当性を優先して案Aを採った。

### 案C: 専用型（`record StudentId(String value)`）

不正な値を持つインスタンスが存在できなくなり、引数順の誤りもコンパイルエラーになる。
重複解消としては最も強い。

採らない理由:

- MyBatisの `TypeHandler` とJacksonの変換器を両方書く必要がある
- 全層のメソッドシグネチャに波及する（個人で決める範囲を超える）
- 動画のカリキュラムに存在しない

**「知っているが今はやらない」として記録する。**

### 案D: 重複を許容する

3箇所ならコストに見合わないという判断はあり得る。
ただし「決めていない」状態を残すことになるため、記録のうえで解消を選んだ。

## 影響

- 新規: `src/main/java/com/raisetech/studentmanagement/validation/ValidationPattern.java`
- 変更: `model/Student.java`、`model/StudentCourse.java`（import 1行追加、`@Pattern` 3箇所）
- `message` の重複は残る（案Aの既知の限界。項目ごとに文言を変えているため意図的）
- `validation` パッケージが新設された。今後バリデーション関連の部品はここに置く

## 残る課題

- ~~`GET /student/{id}` の `@PathVariable` には検証を付けていない。
  パス変数の違反時のステータスが未確認で、500に悪化する可能性があるため動画36で扱う。
  付ける場合は `@Pattern(regexp = ValidationPattern.UUID)` がそのまま使える。~~
  — **2026-11-22 に対応済み**（ADR-0020 Q1・段階6）。
  予想どおり `ValidationPattern.UUID` をそのまま使えた。
  ステータスは**400**（500には悪化しなかった）。`HandlerMethodValidationException` が飛び、
  親クラスの `handleHandlerMethodValidationException` を上書きして文言とログを足した
