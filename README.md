# 受講生管理システム（学習用）

RaiseTech Javaコースの課題として作っている受講生管理システム。
Spring Boot + MyBatis + MySQL の REST API。

**このリポジトリは学習用で、ポートフォリオとして公開している（ADR-0042）。**
認証・認可は未実装で、所有者を検証していない更新処理（IDOR相当）が残っている。
**実運用には使えない。** 解消していない理由は ADR-0042 に書いた。

## 技術スタック

| | |
|---|---|
| Java | 21（Temurin） |
| Spring Boot | 4.1.2 |
| DB | MySQL 8.4（Docker） |
| SQL | MyBatis 4.1.0。SQLは Mapper XML に書く（ADR-0012） |
| マイグレーション | Flyway（V1〜V5） |
| テスト | JUnit 5 / Mockito / AssertJ。リポジトリ層は H2 で実行（ADR-0032） |
| 画面 | Thymeleaf（現在どこからも呼ばれていない。ADR-0007 段階1） |

選定の理由は [ADR-0002](docs/adr/0002-technology-stack.md)。

## 構成

```
src/main/java/com/raisetech/studentmanagement/
├── Application.java                    エントリポイント
├── controller/
│   ├── StudentController.java          REST API（@RestController）
│   └── request/                        リクエスト専用クラス（登録用・更新用に分割。ADR-0021）
├── domain/
│   ├── StudentDetail.java              受講生 + コース + 受講状態をまとめたレスポンス用クラス
│   └── StudentSearchCriteria.java      検索条件（正規化後。ADR-0033）
├── exception/
│   ├── GlobalExceptionHandler.java     例外 → HTTPステータスの変換（ADR-0016）
│   └── （自作例外3種）                 StudentNotFound / StudentCourseNotFound / DuplicateEmail
├── model/
│   ├── Student.java                    students テーブル
│   ├── StudentCourse.java              students_courses テーブル
│   ├── CourseStatus.java               course_statuses テーブル（ADR-0035）
│   └── CourseStatusValue.java          受講状態の4値（仮登録・本登録・受講中・受講終了）
├── repository/StudentRepository.java   MyBatis の Mapper
├── service/
│   ├── StudentService.java
│   └── StudentDetailConverter.java     受講生・コース・状態を突き合わせる（package-private）
├── validation/ValidationPattern.java   UUIDなどの正規表現（ADR-0014）
└── web/RequestIdFilter.java            リクエストIDをMDCに通す（ADR-0030）

src/main/resources/
├── application.properties
├── mapper/StudentRepository.xml        SQL
├── db/migration/                       Flyway のマイグレーション（V1〜V5）
├── db/testdata.sql                     開発用テストデータ（手で流す）
└── templates/                          Thymeleaf テンプレート（現在は未使用。ADR-0007 段階1）

archive/                                過去の動画で作った練習用コードの退避先
docs/                                   設計資料
```

## 起動

```bash
cp .env.example .env               # DB接続の設定（初回のみ。3つとも必須）
docker compose up -d --wait mysql  # MySQLだけ起動（--wait はヘルスチェック通過まで待つ）
./gradlew bootRun                  # アプリ（localhost:8080）
```

**コンテナだけで動かすこともできる**（JDKの用意が要らない）。詳細は [docs/docker.md](docs/docker.md)。

```bash
docker compose up -d --build       # DBとアプリをまとめて起動
docker compose logs -f app         # ログを追う
```

**接続先と認証情報は環境変数から渡す。** `.env` に書いた値が読まれる（ADR-0038・0039）。
`application.properties` に既定値は置いていないため、**3つとも渡さないと起動時に落ちる。**
接続先を変えるときは `DB_URL` を差し替える。ファイルの変更は要らない。

```bash
DB_URL="jdbc:mysql://<エンドポイント>:3306/raisetech?characterEncoding=UTF-8" \
DB_USERNAME=admin DB_PASSWORD=*** ./gradlew bootRun
```

**テーブルは起動時に Flyway が自動で作る。** 手でDDLを流す必要はない。

**テストデータだけは手で投入する**（マイグレーションに入れると本番にも流れ込むため）。

```bash
docker exec -i mysql-study mysql -uroot -proot --default-character-set=utf8mb4 raisetech \
  < src/main/resources/db/testdata.sql
```

詳しい手順と接続情報は [docs/database-setup.md](docs/database-setup.md)。

## テスト

```bash
./gradlew test
```

**274件。** DBは不要（コントローラーは `@WebMvcTest`、リポジトリは H2）。

`main` への push と `main` 宛のプルリクエストでは、GitHub Actions が同じテストを自動で実行する。
設定は [.github/workflows/test.yml](.github/workflows/test.yml)（ADR-0043）。
結果の見方と失敗したときの切り分けは [docs/ci.md](docs/ci.md)。

## API

URLはリソースを指し、操作はHTTPメソッドで表す（ADR-0022）。

| メソッド | パス | 内容 | 成功時 |
|---|---|---|---|
| GET | `/students` | 検索。条件を指定しなければ全件（ADR-0033） | 200 |
| GET | `/students/{id}` | 1件取得 | 200 |
| POST | `/students` | 登録。受講生とコースを1回で作る | **201** + `Location` |
| PATCH | `/students/{id}` | 受講生自身の項目を更新 | 200 |
| POST | `/students/{id}/courses` | コースを1件追加（ADR-0036） | **201** + `Location` |
| PATCH | `/students/{id}/courses/{courseId}` | コース名を更新 | 200 |
| PATCH | `/students/{id}/courses/{courseId}/status` | 受講状態を更新（ADR-0036） | 200 |

`POST` は 201 を返し、`Location` に受講生詳細のURL（`/students/{id}`）が入る（ADR-0037）。

検索条件は名前・フリガナ・地域・コース名などが部分一致、年齢は範囲、性別と受講状態は完全一致。

```
GET /students?name=鈴木&ageFrom=20&ageTo=29
GET /students?status=受講中&area=大阪
```

リクエスト・レスポンスはすべてJSON。エラーは `ProblemDetail` 形式（ADR-0016）。

動作確認は Postman コレクションで行う（23項目）。
[docs/postman/StudentManagement.postman_collection.json](docs/postman/StudentManagement.postman_collection.json)

## AWS環境（削除済み）

学習の過程で **ALB → EC2 → RDS の3層構成をAWS上に構築し、デプロイして動作確認まで行った**
（動画46〜49・52）。ALBのURLでAPIが応答し、日本語の登録・取得と、Flywayのマイグレーション
v1〜v5 がRDSに適用されるところまで確認している。

**2026-12-18 に全て削除した。** 学習を一区切りとしたため、課金を停止している。

| 削除したもの |
| --- |
| ALB・ターゲットグループ・Elastic IP |
| EC2（t3.micro）・EBS 8GB |
| RDS（db.t4g.micro・MySQL 8.4）・自動スナップショット・Secrets Managerの秘密 |
| VPC・サブネット7・ルートテーブル4・インターネットゲートウェイ・セキュリティグループ3 |
| IAMロール `StudentManagementEC2Role`・インスタンスプロファイル |
| CloudWatchロググループ `RDSOSMetrics` |

**AWSに言及しているADR（0040 など）と `docs/terraform-reference/` は、
当時の構成を記録したものとして残してある。現在これらのリソースは存在しない。**
ステータスを「承認」のままにしてあるのは、採用済みのADRを書き換えない方針による（ADR-0001）。

再構築するときの資料は [docs/terraform-console-mapping.md](docs/terraform-console-mapping.md) と
`docs/terraform-reference/` にある（**読み物。`terraform apply` してはいけない**）。

## ドキュメント

| ファイル | 内容 |
|---|---|
| **[docs/adr/](docs/adr/)** | **設計判断の記録（0001〜0044）。なぜそうしたかはここを見る** |
| **[docs/pre-production-checklist.md](docs/pre-production-checklist.md)** | **本番前に決めること・直すことの索引。未対応事項はここに集約してある** |
| [docs/implementation-log.md](docs/implementation-log.md) | 動画の課題とADR・PRの対応表。どの課題でどのADRが生まれたかはここを見る |
| [docs/er-diagram.md](docs/er-diagram.md) | ER図とテーブル設計の理由 |
| [docs/class-diagram.md](docs/class-diagram.md) | クラス図と層の構成 |
| [docs/exception-mapping.md](docs/exception-mapping.md) | 例外 → HTTPステータスの対応表とログの出方 |
| [docs/database-setup.md](docs/database-setup.md) | ローカルDB環境の構築手順とFlywayの運用ルール |
| [docs/docker.md](docs/docker.md) | コンテナでの起動・ログの見方・よくある失敗（実測） |
| [docs/ci.md](docs/ci.md) | CIの結果の見方・よくある失敗（実測）・切り分けの入口 |
| [docs/terraform-console-mapping.md](docs/terraform-console-mapping.md) | AWSコンソールの入力欄とTerraformの引数の対応表（読み物。実行しない） |
| [docs/stream-api-notes.md](docs/stream-api-notes.md) | Stream APIの学習メモ（動画25時点） |

## 既知の未対応事項

**[docs/pre-production-checklist.md](docs/pre-production-checklist.md) に集約してある。**
本番前に判断する6件（うち2件は対応済み、3件が本番を止める、1件は決めるだけ）と、止めないもの8件。

同じ性質の項目が2か所に分かれると片方だけが古くなるため、ここには一覧を置かない。
特に大きいものだけ挙げると、

- **認証・認可が未実装。** 所有者チェックが実装できず、IDOR相当の穴が残っている（ADR-0010）
- **削除済みの受講生の個人情報を誰でも一覧できる**（`?isDeleted=true`）

## Git運用

`main` への直コミットは禁止。**Issue → ブランチ → PR → squash merge**（ADR-0031）。

**GitHub側の設定でも止めている**（ADR-0044）。`main` への直接の push はできず、
`test` が通っていないPRはマージボタンが押せない。マージ方法は squash のみ。
