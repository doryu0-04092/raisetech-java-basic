# 受講生管理システム（学習用）

RaiseTech Javaコースの課題として作っている受講生管理システム。
Spring Boot + MyBatis + MySQL の REST API。

**このリポジトリは学習用で、手戻り時の確認資料として置いている。** 公開前提ではない（ADR-0010）。

## 構成

```
src/main/java/com/raisetech/studentmanagement/
├── Application.java              エントリポイント
├── controller/StudentController.java  REST API（@RestController）
├── domain/StudentDetail.java     受講生 + そのコース一覧をまとめたレスポンス用クラス
├── model/
│   ├── Student.java              students テーブル
│   └── StudentCourse.java        students_courses テーブル
├── repository/StudentRepository.java  MyBatis の Mapper
└── service/
    ├── StudentService.java
    └── StudentDetailConverter.java 受講生とコースを突き合わせて StudentDetail を組む（package-private）

src/main/resources/
├── application.properties
├── db/migration/                 Flyway のマイグレーション
├── db/testdata.sql               開発用テストデータ（手で流す）
├── static/                       （未作成。ADR-0007 の段階2で使う）
└── templates/                    Thymeleaf テンプレート（現在は未使用。翻訳の元ネタとして保持）

archive/                          過去の動画で作った練習用コードの退避先
docs/                             設計資料
```

## 起動

```bash
docker compose up -d --wait        # MySQL
./gradlew bootRun                  # アプリ（localhost:8080）
```

初回はテストデータの投入が必要。手順は [docs/database-setup.md](docs/database-setup.md)。

## API

| メソッド | パス | 内容 |
|---|---|---|
| GET | `/studentList` | 受講生一覧（コース情報付き） |
| GET | `/student/{id}` | 受講生単体 |
| POST | `/registerStudent` | 登録。採番されたIDを含む結果が返る |
| POST | `/updateStudent` | 更新 |

リクエスト・レスポンスはすべてJSON。
Postmanコレクション: [docs/postman/StudentManagement.postman_collection.json](docs/postman/StudentManagement.postman_collection.json)

## ドキュメント

| ファイル | 内容 |
|---|---|
| **[docs/adr/](docs/adr/)** | **設計判断の記録。なぜそうしたかはここを見る** |
| [docs/er-diagram.md](docs/er-diagram.md) | ER図とテーブル設計の理由 |
| [docs/database-setup.md](docs/database-setup.md) | ローカルDB環境の構築手順とFlywayの運用ルール |
| [docs/implementation-log.md](docs/implementation-log.md) | 動画の課題とADR・PRの対応表。どの課題でどのADRが生まれたかはここを見る |
| [docs/stream-api-notes.md](docs/stream-api-notes.md) | Stream APIの学習メモ |

## 既知の未対応事項

- 例外ハンドラが無く、存在しないIDの取得や必須項目の欠落が **500** になる（[ADR-0009](docs/adr/0009-partial-update-handling.md)）
- 更新APIが部分JSONを受け付け、NULL許容列の値が静かに消える（同上）
- 認証・認可が未実装
- `email` に UNIQUE 制約が無い
