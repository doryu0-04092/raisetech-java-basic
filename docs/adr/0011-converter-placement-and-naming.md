# ADR-0011: コンバーターをサービスパッケージに置き、package-private にする

- **ステータス**: 承認
- **日付**: 2026-11-15
- **関連**: ADR-0006

## 文脈

受講生一覧検索（`GET /studentList`）のリファクタリングで、
「受講生とコース情報をそれぞれ取得して突き合わせる」手順を
`StudentController` から `StudentService` へ移した。

その結果、サービスがコントローラー配下のクラスを参照する形になった。

```java
// StudentService.java
import com.raisetech.studentmanagement.controller.converter.StudentConverter;
//                                   ^^^^^^^^^^ 下位の層が上位の層を参照している
```

層の依存は controller → service → repository の一方向であるべきだが、
service → controller という逆流が生まれていた。

また、`StudentConverter` という名前が、実際に組み立てている `StudentDetail` を指していない。

講師は動画34の32:28で次のように述べている。

> サービスから取得したオブジェクトをコントローラーの中で必要な形にするコンバーターですって
> 言ってるけど、果たして正しいのか。（中略）こいつ、どこで使われてもいいってもんじゃない
> んですよね。別にコントローラーに限定しないので。
> 受講生詳細情報を組み立てるコンバーターみたいな言い方ができるわけですね。

ただし**講師は実際には移動していない**。動画34の最後（39:30）のツリーでも
`controller/converter/StudentConverter` のままである。

## 決定

| 項目 | 変更前 | 変更後 |
|---|---|---|
| パス | `controller/converter/StudentConverter.java` | `service/StudentDetailConverter.java` |
| クラス名 | `StudentConverter` | `StudentDetailConverter` |
| 可視性 | `public class` | `class`（package-private） |
| メソッド名 | `convertStudentDetails` | 変更なし |

## 理由

### サービスパッケージに置く理由

- 利用者が `StudentService` だけであり、利用者と同じ場所に置くのが実態に合う
- パッケージをまたがなくなるため、依存の逆流が消える
- 同一パッケージになるので可視性を絞れる

### package-private にする理由

`public` を外すと、`service` パッケージの外からは参照できなくなる。
「これはサービス層の内部実装である」という意思表示がコンパイラレベルで効き、
他の層から誤って使われる余地が消える。

Spring のコンポーネントスキャンは package-private のクラスも対象にするため、
`@Component` は従来どおり機能する。起動して確認済み。

必要が出た時点で `public` に戻す。

### 名前を `StudentDetailConverter` にした理由

変換しているのは `Student` ではなく、`Student` と `StudentCourse` から
`StudentDetail` を組み立てている。作っているものを名前に出した。

`StudentDetailAssembler`（アセンブラー）も候補に挙がったが、
講座の用語（コンバーター）から離れすぎると動画を見ながらの読み替えが増えるため、
`Converter` を残す形にした。

## 影響

- **講座のコードとパスもクラス名も食い違う。** 動画35以降で講師が
  `StudentConverter` を参照する場面では読み替えが必要になる
- `controller/converter/` ディレクトリが空になったので削除した
- `README.md` と `docs/stream-api-notes.md` の記述を更新した
- 他の層（例：バッチ処理、別のサービス）から使いたくなった場合は
  `public` に戻すか、層に属さないパッケージへ再度移す必要がある

## 検証

挙動が変わっていないことを確認した。
ポート8081で起動し、ユーザーが8080で動かしている変更前のアプリと
`GET /studentList` のレスポンスを比較した結果、**バイト単位で同一**だった。

## 検討した代替案

| 案 | パス | 判定 |
|---|---|---|
| 現状維持 | `controller/converter/` | 却下。依存の逆流が残る |
| トップレベル | `converter/` | 却下。利用者が1つしかないのに汎用の置き場を先回りで用意することになる。2つ目の利用者が現れた時点で移せばよい |
| ドメイン配下 | `domain/` | 却下。`domain` はデータの形を定義する場所で、組み立てロジックの置き場ではない |

命名の代替案。

| 名前 | 判定 |
|---|---|
| `StudentDetailAssembler` | 役割としては最も正確だが、講座の用語から離れるため見送り |
| `StudentDetailMapper` | 却下。MyBatis の `@Mapper` と衝突し、リポジトリと紛らわしい |
| `StudentDetailBuilder` | 却下。GoF の Builder は段階的に構築する別パターン |
| `StudentDetailFactory` | 却下。Factory は「生成方法を隠す」意味が強く、今回の「結合」とずれる |
