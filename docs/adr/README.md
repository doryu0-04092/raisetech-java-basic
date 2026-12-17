# ADR（Architecture Decision Record）

このディレクトリは、このプロジェクトで下した設計判断とその理由を記録する。

## なぜ残すか

学習が進むにつれて方針は変わる。変わったとき「なぜ前はこうしていたのか」が残っていないと、
同じ検討をやり直すか、理由を忘れたまま壊すかのどちらかになる。
コードは「現在どうなっているか」しか語らないため、「なぜそうしたか」はここに置く。

## 運用ルール

1. **採用済みのADRは書き換えない。**
   方針が変わったら**新しい番号で**ADRを追加し、古い方のステータスを
   `置換（ADR-XXXX により）` に変える。本文は残す。
   「前はこうだった」が読めなくなった時点でADRの価値が消える。
   ただし**事実誤認だった場合は別扱いにする。** 判断の変更なら原文を残すのが正しいが、
   誤った事実をそのまま残すと誤った知識が流通し続ける。
   原文は消さず、該当箇所の直下に訂正への参照を差し込む（例: ADR-0016 の原因チェーンの記述）。
2. 番号は連番。欠番は作らない。却下した案も `破棄` として番号を残す。
3. ファイル名は `NNNN-英語のケバブケース.md`。タイトルは日本語で本文に書く。
4. 1ファイル1決定。複数の判断を1つに詰めない。
5. 追加・更新したら下記の一覧表も直す。
6. 検討中で未確定のものは `提案` のまま置く。確定した時点で `承認` に変える。

## テンプレート

`template.md` をコピーして使う。

## 一覧

| # | タイトル | ステータス | 日付 |
|---|---|---|---|
| [0001](0001-record-architecture-decisions.md) | ADRで設計判断を記録する | 承認 | 2026-11-15 |
| [0002](0002-technology-stack.md) | 技術スタックの選定 | 承認 | 2026-11-15 |
| [0003](0003-split-students-and-courses.md) | 受講生情報とコース情報を1:Nの別テーブルに分割する | 一部置換（ADR-0020） | 2026-11-15 |
| [0004](0004-manage-schema-with-flyway.md) | DBスキーマをFlywayで管理する | 承認 | 2026-11-15 |
| [0005](0005-logical-delete.md) | 削除は論理削除で行う | 一部置換（ADR-0020） | 2026-11-15 |
| [0006](0006-rest-api.md) | コントローラーをREST API化する | 一部置換（ADR-0022） | 2026-11-15 |
| [0007](0007-frontend-migration-three-stages.md) | フロントエンドを3段階で移行する | 承認 | 2026-11-15 |
| [0008](0008-handwritten-er-diagram.md) | ER図は手書きで維持し、スキーマ生成ツールを導入しない | 承認 | 2026-11-15 |
| [0009](0009-partial-update-handling.md) | 全置換更新に部分JSONが届く問題への対応方針 | 承認 | 2026-11-15 |
| [0010](0010-git-workflow-for-study-repo.md) | 学習用リポジトリのGit運用 | 一部置換（ADR-0031） | 2026-11-15 |
| [0011](0011-converter-placement-and-naming.md) | コンバーターをサービスパッケージに置き、package-private にする | 承認 | 2026-11-15 |
| [0012](0012-sql-in-mapper-xml.md) | SQLをアノテーションではなくMapper XMLに書く | 承認 | 2026-11-17 |
| [0013](0013-request-validation-policy.md) | リクエスト検証はBean Validationで行い、必須化は項目ごとに判断する | 一部置換（ADR-0020） | 2026-11-17 |
| [0014](0014-uuid-pattern-as-constant.md) | UUIDの正規表現は定数に切り出し、カスタムアノテーションは作らない | 承認 | 2026-11-19 |
| [0015](0015-defer-sequential-id-for-courses.md) | students_courses の主キーを連番にする案は、認証認可の実装後まで保留する | 承認 | 2026-11-19 |
| [0016](0016-global-exception-handler-5xx.md) | 例外処理を @RestControllerAdvice に集約し、まず5xxのみを実装する | 一部置換（ADR-0018, 0019, 0030） | 2026-11-19 |
| [0017](0017-validation-message-single-in-body.md) | 検証違反はメッセージ1件のみをレスポンスに入れ、全件はログに残す | 承認 | 2026-11-19 |
| [0018](0018-remove-catch-all-exception-handler.md) | 想定外の例外を拾う catch-all ハンドラを削除し、503の振り分けだけを残す | 承認 | 2026-11-20 |
| [0019](0019-exception-handler-matches-nested-causes.md) | @ExceptionHandler の型一致は原因チェーンにも及ぶ。ADR-0016 の理由記述を訂正する | 承認 | 2026-11-21 |
| [0020](0020-business-rule-decisions-for-4xx.md) | 4xxの振る舞いを決める。削除済みは存在しない扱いにし、余計な入力は無視する | 一部置換（ADR-0030, ADR-0022, ADR-0033） | 2026-11-22 |
| [0021](0021-split-request-classes-by-purpose.md) | リクエスト用のクラスを登録用・更新用に分割する | 一部置換（ADR-0022） | 2026-11-22 |
| [0022](0022-restful-urls.md) | URLを操作名ベースからリソースベースに変える。複数形にし、コースは1件ずつ `PATCH` する | 承認 | 2026-12-14 |
| [0023](0023-check-preconditions-before-building.md) | 仕組みを作る前に、その仕組みが目的を果たす前提が揃っているかを問う | 承認 | 2026-11-23 |
| [0024](0024-walk-cause-chain-for-409.md) | 原因チェーンの走査を409にも適用する | 承認 | 2026-11-23 |
| [0025](0025-guarantee-coverage-with-types-and-tests.md) | 網羅の保証は判断基準に置かず、型・DB制約・テストに移していく | 承認 | 2026-11-23 |
| [0026](0026-duplicate-check-uses-email-key-index.md) | メールアドレスの重複チェックを `email_key` で引き、既存の一意索引を使う | 承認 | 2026-11-24 |
| [0027](0027-log-level-criteria.md) | ログレベルは「そのログを見た人が何をするか」で決める | 承認 | 2026-11-24 |
| [0028](0028-unchecked-exceptions-for-business-rules.md) | ビジネスルール違反には非検査例外を使う。ADR-0025の順序に反する選択なので理由を記録する | 承認 | 2026-11-24 |
| [0029](0029-validate-request-only-checks-before-state-checks.md) | リクエスト単体で判断できる検証（400）を、DBの状態が必要な検証（409）より先に行う | 承認 | 2026-12-10 |
| [0030](0030-request-id-and-access-log.md) | リクエストIDをMDCで通し、入口・出口のアクセスログを追加する | 承認 | 2026-12-12 |
| [0031](0031-switch-to-pull-request-workflow.md) | Git運用をPRベースに切り替える。`main` 直コミットを禁止し Issue → ブランチ → PR → squash とする | 承認 | 2026-12-14 |
| [0032](0032-h2-for-repository-tests.md) | リポジトリ層のテストにH2を使い、スキーマを手写しで持つ。ADR-0002 のH2却下を上書きする | 承認 | 2026-12-14 |
| [0033](0033-student-search-conditions.md) | 受講生の検索は `GET /students` のクエリパラメータで受け、文字列は部分一致・年齢は範囲で絞る | 承認 | 2026-12-14 |
| [0034](0034-split-update-requests-by-resource.md) | 受講生とコースの更新は必ず別のリクエストに分ける。まとめて受けるエンドポイントは作らない | 承認 | 2026-12-14 |
| [0035](0035-course-status.md) | コースの受講状態を別テーブルで持ち、現在の状態だけを記録する。遷移は制限しない | 承認 | 2026-12-14 |
| [0036](0036-course-endpoints-and-status-search.md) | コースの追加と受講状態の変更は、それぞれ専用のURLで受ける。検索条件に `status` を足す | 承認（決定4のみ ADR-0037 で置換） | 2026-12-15 |
| [0037](0037-created-status-and-location-header.md) | 2つの `POST` は 201 を返し、`Location` に受講生詳細のURLを入れる | 承認 | 2026-12-15 |
| [0038](0038-datasource-from-environment.md) | DB接続先は `DB_URL` で差し替え、認証情報にフォールバックを置かない | 承認（接続先URLのみ ADR-0039 で置換） | 2026-12-17 |
| [0039](0039-require-db-url.md) | 接続先URLにもフォールバックを置かない。`DB_URL` を必須にする | 承認 | 2026-12-18 |
| [0040](0040-managed-master-password.md) | RDSのパスワードは誰も扱わない。Secrets Managerに預けてEC2のIAMロールで読む | 承認 | 2026-12-18 |
| [0041](0041-containerize-the-app.md) | アプリをコンテナ化する。実行段はJREのみ、DB接続は環境変数のまま | 承認 | 2026-12-18 |

**0002〜0009 は過去に下した判断を 2026-11-15 に遡って記録したもの。** 日付は記録日であり決定日ではない。
