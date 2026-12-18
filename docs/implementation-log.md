# 実装ログ

動画の課題ごとに「何を作ったか・どこを触ったか」だけを記録する。
設計の理由や文法の解説は各ファイルのコメントに書く。

**このファイルの中心は下の対応表である。** ADRは37本あって番号順に並んでいるが、
どれがどの動画の課題で生まれたのかは番号からは辿れない。対応表はそこだけを埋める。

**対応表は後から git の履歴とADRの日付で組み直したものである**（2026-12-15）。
当時書いた節は動画29の1本だけで、それだけが下に残っている。
**動画の該当時刻は動画29の節にしか無い。** 他は視聴しながらでないと取れないため作らない。

**動画の境目が履歴から戻せない範囲は、まとめて1行にしてある。** 無理に割らない。

---

## 動画ごとの対応表

| 動画 | 課題・やったこと | 主な変更 | ADR | PR・コミット |
|---|---|---|---|---|
| 〜34 | 初期コミット時点（REST化完了） | Docker上のMySQL、Flyway、MyBatis、3層構造、Converter、REST API、Thymeleaf画面3枚、ER図 | 0001〜0010 | `93979a9` |
| （課題外） | 初期コミット後の整理 | Converter を `service` 配下へ移し package-private にする。一覧検索の組み立てをサービスへ移動。Postmanコレクションを現状に同期 | 0011 | `73b12ca` `d61be15` `7f46f15` |
| 35 | 更新処理のリファクタリング・MapperXML導入・入力チェック | SQLをアノテーションから Mapper XML へ移行。Bean Validation を追加。登録時の初期設定をメソッド抽出。UUIDの正規表現を定数化 | 0012・0013・0014・0015 | `d2da173` `393a635` `543129b` `195ebb4` |
| 36 | SpringBootでの例外処理 | `@RestControllerAdvice` に集約し ProblemDetail で返す。catch-all を削除し503の振り分けだけ残す。**ADR-0020 の23項目を段階0〜7で実装**（受講期間を日付型に、メール一意、404の統一、削除済みを存在しない扱い、他人のコースの404、コース必須・409、部分更新で値が消えるのを止める、パス変数のUUID検証）。段階7（未知項目の記録）は入れてから取り消した | 0016〜0025 | `f2409d6` `3fde791` `00708e4`〜`b0ac289` `0722113` `f66c2ca` |
| 37〜39 | 開発の流れと手法 / ドキュメント / テストとテスト手法 | クラス図・例外の対応表・シーケンス図を作成し、ER図を補う。重複チェックを `email_key` で引くよう変更。ログレベルの基準を決める。Javadocとコメントを実務水準に統一（全22ファイル）。**動画39の課題（三角形判定アプリのテストケース設計）はこのリポジトリの外で実施** | 0026・0027・0028 | `6f2d5fc` `e72374c` `9181bf6` |
| 40 | JUnit・Assertion・Mockito・Serviceのテスト | テスト依存を `spring-boot-starter-test` に統合。`StudentService` の全分岐を検証するテストを追加。検証の順序（400を409より先に）を決める | 0029 | `d83238a` `92ca752` `c77514e` |
| （課題外） | リクエストクラスの分割（ADR-0021 の実装） | 登録用・更新用のリクエストクラスに分け、発火しなくなったモデル側の制約を外す。JSON変換のテストを追加 | 0021（承認） | `d692b63` `bb3f632` `e6389f5` `cfa9000` |
| 41・42 | Controllerのテストと入力チェックのテスト / JUnitの機能 | コントローラーのテストを実装（Issue #2）。並列なアサーションを `assertAll` で束ねる。応答JSONの項目数を固定。**重複していた8件を削り、抜けていた1件を足す**（Issue #11）。壊れたJSONの400に `errorId` を付ける（Issue #3）。リクエストIDをMDCで通しアクセスログを出す（Issue #4）。存在しないURLの404を他の4xxと同じ形にする（Issue #5） | 0030 | `e3e4610` `61e60f2` PR #8・#10・#12 |
| 43 | RepositoryとConverterのテスト | リポジトリ層のSQLを33件のテストで固定（Issue #1）。テスト用DBに **H2** を使い、スキーマを手写しで持つ。**Converter のテストはこれより前に入っている**（テスト候補を洗い出したとき、依存の追加なしで書ける2件として実装） | 0032 | PR #7、`9efc260` |
| （課題外） | Git運用をPRベースに切り替える | `main` 直コミットを禁止し、Issue → ブランチ → PR → squash にする。以降のコミットはすべてPR経由 | 0031 | PR #6 |
| 44 | 検索条件の追加と申込み状況機能の追加 | **URLをリソースベースに変える**（ADR-0022 を実装。Issue #13）。**受講生を条件で絞り込む**（Issue #15）。**受講状態を別テーブルで記録**（Issue #17）。**コースの追加・状態の変更・状態での絞り込み**（Issue #18・#19・#20）。**2つの `POST` を 201 + `Location` に**。本番移行前チェックリストを作成（Issue #21） | 0022（実装）・0033〜0037 | PR #14・#16・#22・#23・#24 |
| 45〜48 | クラウドとは・AWSアカウント作成 / EC2の構築 / RDSの構築 / AWS上での動作確認 | **AWS上に EC2 と RDS を構築し、アプリを動かした。** EC2がプライベートサブネットにありInstance Connectが失敗（IGWの経路が無いと診断）、セキュリティグループのルールをインバウンドとアウトバウンド逆に設定、ポート番号を3606と打ち間違え、といった失敗も実地で経験 | — | — |
| 49 | ELBの構築 | **ALB → EC2 → RDS の3層構成を完成させた。** ALBのURLでAPIが200を返し、POST 201 + `Location`、日本語の往復、Flyway v1〜v5 のRDSへの適用まで確認 | — | — |
| 50 | 複雑なWebアプリケーション開発 | 視聴のみ。構成の種類を知る回で、実装を伴わない | — | — |
| 51 | Dockerの解説とハンズオン | **アプリをコンテナ化した**（Issue #39）。ビルド段と実行段の2段構成にし、実行段はJREのみ。完成イメージにソースもGradleもJDKを入れない。実測514MB。`docs/docker.md` に起動手順とよくある失敗を実測で残した | 0041 | PR #40 |
| 52 | デプロイの解説・注意点 | **EC2へ実際にデプロイした**（Issue #37）。RDSをマネージドマスターパスワードに切り替え、Secrets Manager の値を EC2 の IAM ロール経由で取得する形にして、パスワードを人が扱わない構成にした。あわせてDB接続のフォールバックを全て外した | 0038・0039・0040 | PR #38 |
| 53 | CI/CDの解説・GitHub Actionsの設定 | **プルリクエストでテストを自動実行する**（Issue #43）。あわせて `gradlew` の実行権限をGit側で直し、Dockerfileの `chmod` を削除。**`main` を保護し、テストが落ちたPRはマージできなくした**（Issue #45）。`docs/ci.md` に結果の見方と切り分けを残した | 0043・0044 | PR #44・#46・#48 |
| 54 | CDの解説と設定 | **視聴のみ。実装していない。** 自動デプロイにはEC2の常時稼働が要ること、就職に必須の技術ではないことから、概要の理解までとした。要点は、CDはお客さんの環境に配る行為なので許可が要ること、SSHでアプリを直接起動するとジョブが固まるため systemd 化が要ること | — | — |
| （課題外） | リポジトリの公開 | **private から public に変更した**（Issue #41）。認証が未実装であることと、所有者を検証していない更新処理が残っていることをREADMEに明記したうえで公開。機密情報がGit履歴に無いことを走査して確認済み | 0042 | PR #42 |
| （課題外） | 学習の区切りとドキュメント整理 | 未対応事項の一覧を再開可能な状態に整備（Issue #49）。**AWS環境を全て削除して課金を停止**し、ドキュメント全体の齟齬を解消（Issue #51） | — | PR #50・#52 |

### この表に無いもの

- **動画45〜54は完了している**（2026-12-18）。実装を伴うものは上の表に行がある。50と54は視聴のみ。
- `docs/pre-production-checklist.md` に、本番前に決めること・直すことを14件まとめてある。
  この表は「やったこと」だけを持つ。やっていないことはそちらを見る。

---

## 動画29の課題：受講生情報の更新処理

**課題の指示（動画29 45:02〜46:55）**

- registerStudent.html をほぼコピペして受講生更新画面を作る
- 一覧の名前を `<a>` タグにして、IDに基づいた更新画面を開けるようにする
- GETでパラメータのIDを受け取り、1件だけ検索するリポジトリを作る
- 取得したデータを更新画面に表示する（新規登録のような空の器ではない）
- POSTで更新する。INSERTがUPDATEになるだけ

> **この節は動画29の当時のままである。** 以降の変更は反映していない。
> URLは ADR-0022 でリソースベースに変わり（`/updateStudent` → `PATCH /students/{id}`）、
> 画面は ADR-0007 段階1で呼ばれなくなっている。現在の形は上の対応表とADRを見る。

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

---

## このファイルの保ち方

- **動画の課題をやったら、対応表に1行足す。** 節は作らない
- ADRを追加したら、その動画の行のADR列に番号を足す
- PRを出したら、その動画の行にPR番号を足す
- 過去の行は書き換えない。当時どうだったかが読めなくなる
