# 本番移行前チェックリスト

本番環境に出す前に、決めること・直すことを1枚にまとめた索引。

**今は同じ性質の項目が各所に散っており、本番移行のときに全部を思い出せる保証がない。**
このファイルは、それらを横断して見られるようにするためのもの。
元の文書は書き換えない。経緯と理由は各 ADR に残し、ここには「どこを見るか」と
「いつ判断するか」だけを持つ。

## 一覧

| # | 項目 | 本番を止めるか | 判断の時期 |
| --- | --- | --- | --- |
| 1 | DBの接続情報のフォールバックを外す | 止める | 動画47以降（AWSに移すとき） |
| 2 | 認証認可を実装する | 止める | 動画46〜49 |
| 3 | 削除済みの個人情報が誰でも一覧できる状態を見直す | 止める | 動画46〜49（2と同時） |
| 4 | 到達経路の無い例外ハンドラをどうするか決める | 決める | 本番移行前 |
| 5 | リポジトリを公開してよいか | 止める | 2が終わってから |
| 6 | SQLのデバッグログを本番で止める | 止める | 動画47以降（1と同時） |

「そのほかの未対応」は本番を止めるものではないが、同じ場所に並べてある。

## 1. DBの接続情報のフォールバックを外す

**どこを見るか**

- `src/main/resources/application.properties` の 4〜5 行目（`spring.datasource.username` / `spring.datasource.password`）
- `compose.yaml` の 19 行目と 38 行目（`${DB_PASSWORD:-root}`）
- `docs/database-setup.md` の「接続情報」節
- 経緯: ADR-0002、ADR-0010、ADR-0031

**何を決める・直すか**

`${DB_USERNAME:root}` / `${DB_PASSWORD:root}` の `:root` を削り、環境変数を必須にする。
`compose.yaml` 側の `:-root` はローカルのDockerコンテナ用であり、本番のDBには使わない。
本番側でどう扱うかは未決定。

**決めないまま出すと何が起きるか**

AWS RDS に向けても、環境変数の設定を忘れたまま起動できてしまう。
その場合、接続先の認証情報が `root` / `root` で試される。
今はローカルのDockerコンテナ専用の値のため問題にならない（ADR-0010 で許容と記録済み）。

**いつ判断するか**

動画47以降。AWS RDS に接続する段階。

## 2. 認証認可を実装する

**どこを見るか**

- ADR-0010 の「既知の未対応事項（公開前に必ず解消が必要なもの）」
- 関連: ADR-0015（コースID採番の保留理由）、ADR-0020 Q8（親子の整合性だけ塞いだ）、ADR-0025、ADR-0029

**何を決める・直すか**

他人の受講生情報を、誰でも直せる状態を解消する。
`UPDATE ... WHERE id = #{id}` が所有者を検証していない（ADR-0010 に IDOR 相当と記録済み）。
認証機構が無いため、現時点では所有者チェックを実装できない。

ADR-0020 Q8 で塞いだのは、コースの親子の整合性だけである。
任意の `student.id` を名乗れば、その受講生のコースは誰からでも更新できる。

**決めないまま出すと何が起きるか**

全エンドポイントが無制限にアクセスできる。他人の受講生情報を書き換えられる。

**いつ判断するか**

動画46〜49。

## 3. 削除済みの個人情報が誰でも一覧できる状態を見直す

**どこを見るか**

- ADR-0033 の「`isDeleted=true` は、論理削除を隠す方針と衝突する」と「見直す引き金」
- ADR-0020 Q2（削除済みの単体取得は 404）
- `src/main/resources/mapper/StudentRepository.xml` の `searchStudents`（`isDeleted` の分岐）と `searchStudentCoursesByStudentIds`

**何を決める・直すか**

2 と同じ原因（認証認可が無い）なので、2 と同時に見直す。ADR-0033 が挙げる決めること。

- `isDeleted=true` を叩けるのは誰か（管理者だけか）
- 削除済みの一覧に、どの項目まで含めてよいか
- `id` と `isDeleted=true` の併用を許すか

**決めないまま出すと何が起きるか**

- `GET /students?isDeleted=true` が、削除済み全員の氏名・フリガナ・メールアドレス・地域・備考とコースを返す
- `GET /students?id=<UUID>&isDeleted=true` が 200、`GET /students/<UUID>` が 404 になるため、
  「そのIDは存在したが削除された」という事実が外から分かる（ADR-0020 Q2 と衝突）
- 認証を入れたあとも、ここだけが例外的に緩い場所として残る

**いつ判断するか**

動画46〜49。2 と同時。

## 4. 到達経路の無い例外ハンドラをどうするか決める

**どこを見るか**

- `src/main/java/com/raisetech/studentmanagement/exception/GlobalExceptionHandler.java` の `handleTypeMismatch`（230 行目）
- `docs/exception-mapping.md` の対応表（`TypeMismatchException` の行に「現時点では到達経路なし」）
- ADR-0033 の「型変換エラーで、送った値がそのまま応答とログに出ていた」

**何を決める・直すか**

`handleTypeMismatch` は現時点で到達経路が無い。
クエリパラメータの型変換失敗は `TypeMismatchException` ではなく、
`MethodArgumentNotValidException` の中の `FieldError` として届く（ADR-0033 で実測）。
親クラスの「クライアントが送った生の値をレスポンスに入れる」実装に蓋をするためだけに置いてあり、
`@Override` を付けて、署名がずれたらコンパイルで落ちるようにしてある。

どちらかにする。

- (a) 到達経路を作る。`@RequestParam int page` のような単独パラメータを足す。
  ページング導入（ADR-0033 の見直し引き金）で自然に満たされる可能性がある
- (b) 消す。親の実装が復活することを承知のうえで行う

**決めないまま出すと何が起きるか**

到達経路が無いため、テストが書けない。
「ハンドラがあるから安全」と読めてしまうが、実際には一度も動いていない。

**いつ判断するか**

本番移行前。ページング導入を先に行う場合は、そのときに (a) を満たせるか確認する。

## 5. リポジトリを公開してよいか

**どこを見るか**

- ADR-0010 の「検討した代替案」（パブリックリポジトリにする案を却下）と「既知の未対応事項」

**何を決める・直すか**

`doryu0-04092/raisetech-java-basic` は現在 private（確認日 2026-12-15）。
認証が未実装のうちは public にしない。

**決めないまま出すと何が起きるか**

認証が無く、既知のセキュリティ上の不備を含むコードが公開される。

**いつ判断するか**

2 が終わってから。

## 6. SQLのデバッグログを本番で止める

**どこを見るか**

- `src/main/resources/application.properties` の
  `logging.level.com.raisetech.studentmanagement.repository=debug`

**何を決める・直すか**

この設定があると、MyBatis が**SQLに束縛した値をそのままログに出す。**
受講生の氏名・フリガナ・メールアドレス・地域が平文でログに残る。

`GlobalExceptionHandler` が通す値は `forLog` で改行を落として200文字で切っているが、
**MyBatis のログはこの経路を通らない。** `courseName` は `@NotBlank` と
`@Size(max=100)` しか付いておらず改行を許すため、ログの行を偽造できる。

本番では次のどちらかにする。

- `info` に下げる
- ローカル開発用のプロファイル（`application-local.properties`）へ移す

**決めないまま出すと何が起きるか**

個人情報がログファイルに蓄積する。ログの保存先・保存期間・アクセス権の設計が
別途必要になる。改行を含む値でログの行を偽造され、調査が誤導される。

**いつ判断するか**

動画47以降（AWSに移すとき）。1 と同時に行うのが自然。

## そのほかの未対応（本番を止めるものではない）

| 項目 | 現状 | 見る場所 |
| --- | --- | --- |
| `spring.datasource.hikari.connection-timeout` が未調整 | 既定の 30000ms のため、DB停止時に 503 が返るまで約30秒かかる。この間スレッドが占有される | ADR-0016、ADR-0018、ADR-0019、ADR-0020 |
| `ProblemDetail.type` が `about:blank` のまま | 自前のURIを割り当てていない | ADR-0016、`docs/exception-mapping.md` の「レスポンスの形」 |
| `SELECT *` を明示的な列指定にしていない | `StudentRepository.xml` の 76・164・177・184 行目が `SELECT *`、37 行目が `SELECT DISTINCT s.*` | `src/main/resources/mapper/StudentRepository.xml` |
| テスト用スキーマが本番と1点ずれている | V5 の CHECK 制約（`course_statuses.status` を4値に縛る）を H2 に写せていない。同じ CHECK を足すと、H2 は正しい値の `INSERT` まで拒否する（原因未特定）。CHECK の効き目は MySQL で直接確認済み | `src/test/resources/schema.sql` の冒頭、ADR-0035 |
| `build.gradle` に `toolchain` の指定が無い | 実行時に PATH で見つかった JDK でビルドされる。現在は Temurin 21 のみ（ADR-0002 の記述） | ADR-0002 の「補足: Javaバージョンの固定について」 |
| 生存確認と書き込みが別トランザクションで動く | `searchStudent` で受講生の生存を確かめてから `INSERT` / `UPDATE` する。その間に別のリクエストが論理削除すると、削除済みの受講生にコースや状態が付く。MySQL の REPEATABLE READ では防げない。認証を入れるまでは、同じ受講生を同時に操作する相手がいない | `StudentService` の `addStudentCourse` / `updateCourseStatus` / `updateStudentCourse` |
| 1受講生あたりのコース数に上限が無い | `POST /students/{id}/courses` を繰り返せば行が無制限に増える。認証が無いため誰でも叩ける。同じコース名の重複も防いでいない（ADR-0020 Q12） | ADR-0036、ADR-0020 Q12 |

## このファイルの保ち方

- 項目を解消したら、この表からは消さず、解消した日と PR を追記する
- 新しく「本番前に決めること」が見つかったら、ADR に経緯を書いたうえで、ここに項目を足す
