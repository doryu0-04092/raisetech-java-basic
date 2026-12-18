# ADR-0044: main への直接の変更を仕組みで止める

- **ステータス**: 承認
- **日付**: 2026-12-18
- **関連**: ADR-0031, ADR-0043, ADR-0042

## 文脈

ADR-0031 は `main` への直コミットを禁止し、Issue → ブランチ → PR → squash merge と決めた。
しかし**守っていたのは運用上の心がけだけで、GitHub側は何も止めていなかった。**
`git push origin main` は通り、テストが落ちているPRもマージできる状態だった。

ADR-0043 でCIを入れたが、**ワークフローを置いただけではチェックが表示されるだけで何も阻止しない。**
動画53は「これデフォルトで入るようになっていて」と説明しているが、これは誤りである。
設定前の時点で、このリポジトリのルールセットは空（`[]`）だった。

ADR-0031 は「CIがレビュアーの役割の一部を担える」ことを切り替えの理由に挙げていた。
チェックを必須にして初めてその想定が成立する。

## 決定

**リポジトリのルールセットを1つ作り、`main` を保護する。**

| 項目 | 値 |
|---|---|
| 名前 | `main を保護する` |
| 対象 | 既定ブランチ（`~DEFAULT_BRANCH`） |
| 状態 | `active` |
| 迂回できる人 | **なし**（`bypass_actors` は空） |

### ルール4件

| ルール | 止めるもの |
|---|---|
| `required_status_checks`（`test`） | `test` が通っていない変更のマージ |
| `pull_request` | **`main` への直接の push** |
| `deletion` | `main` ブランチそのものの削除 |
| `non_fast_forward` | 強制プッシュによる履歴の書き換え |

### 細かい設定値

| 設定 | 値 | 理由 |
|---|---|---|
| `required_approving_review_count` | **0** | 1人で作業しており、**自分のPRは自分で承認できない。** 1以上にすると全PRが詰まる |
| `allowed_merge_methods` | **`squash` のみ** | ADR-0031 の決定を設定側でも強制する |
| `strict_required_status_checks_policy` | **false** | `true` にすると `main` が進むたびにPRの取り込み直しが要る。1人運用では手間だけが増える |
| `require_extra_approval_for_unattributed_changes` | **false** | 既定は `true`。GitHubアカウントに紐づかない作者のコミットに追加承認を要求する設定で、`Co-Authored-By` の行が該当しうる。**承認者が自分しかいないため、有効のままだと締め出される** |

## 理由

- **決めたルールを人間の記憶に頼らせないため。** ADR-0031 の内容を設定に落としただけで、
  新しい方針を足したわけではない
- **ADR-0043 のCIを機能させるため。** チェックが必須でなければ、落ちていても素通りできる
- **公開リポジトリになったため（ADR-0042）。** 履歴の書き換えやブランチの削除は、
  非公開だった頃より影響が読みにくい

## 影響

- **`main` に直接 push できなくなる。** 自分自身も含む
- **`test` が落ちているPRはマージできなくなる。** マージボタンが押せなくなる
- マージ方法が squash に固定される。merge commit と rebase は選べなくなる
- `main` の削除と強制プッシュができなくなる

## 緊急時に外す手順

**管理者も迂回できない設定にしてあるため、外すにはルールセット自体を触る。**

画面から行う場合は Settings → Rules → Rulesets → `main を保護する` を開き、
Enforcement status を `Disabled` に変える。作業後に `Active` へ戻す。

コマンドから行う場合は次のとおり。

```bash
# 一時的に無効化する
gh api --method PUT repos/<owner>/<repo>/rulesets/<id> \
  --raw-field enforcement=disabled

# 戻す
gh api --method PUT repos/<owner>/<repo>/rulesets/<id> \
  --raw-field enforcement=active
```

ルールセットのIDは `gh api repos/<owner>/<repo>/rulesets` で確認できる。

**削除ではなく無効化を使う。** 削除すると設定内容が消え、戻すときに作り直しになる。

## 検討した代替案

- **従来のブランチ保護ルール（Branch protection rules）を使う** — 却下。
  GitHubが後継として案内しているのはルールセットであり、
  設定の履歴が残る・複数ブランチへの適用を条件で書けるなどの差がある。
  新規に作るなら後者で揃える
- **管理者を迂回対象に入れる** — 却下。**1人しかいないため、入れた時点で全部素通りになる。**
  止めたいのは「うっかり `main` に push する」ことで、それは自分がやる
- **`required_approving_review_count` を 1 にする** — 却下。
  GitHubでは自分のPRを自分で承認できないため、全PRが永久にマージできなくなる
- **`strict_required_status_checks_policy` を有効にする** — 却下。
  `main` が進むたびにPRへの取り込みとCIの再実行が要る。
  並行して複数のPRを出す運用になったら改めて検討する
- **CODEOWNERS を置く** — 却下。所有者が1人しかいないため意味を持たない

## この決定を見直す条件

- 複数人で触るようになった場合。承認の必要数とCODEOWNERSを入れ直す
- 動画54でCDを入れ、デプロイを伴うワークフローが増えた場合。
  必須にするチェックの一覧を見直す
