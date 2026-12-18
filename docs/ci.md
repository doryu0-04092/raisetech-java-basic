# CI（GitHub Actions）

## 何が動くか

`main` への push と、`main` 宛のプルリクエストで、テストが自動で実行される。
設定は [.github/workflows/test.yml](../.github/workflows/test.yml)（ADR-0043）。

| 項目 | 内容 |
| --- | --- |
| 実行するコマンド | `./gradlew build --no-daemon` |
| 実行環境 | `ubuntu-latest` / JDK 21（Temurin） |
| DB | 使わない（リポジトリ層のテストはH2に差し替わる。ADR-0032） |
| 所要時間 | 50秒前後（キャッシュが効いているとき） |

`main` は保護してあるため、`test` が通っていないプルリクエストはマージボタンが押せない（ADR-0044）。

## 結果の見方

```bash
gh run list --limit 5                # 直近の実行と結果
gh run view <実行ID>                  # ステップごとの成否
gh run view <実行ID> --log-failed     # 失敗したステップのログだけ
gh run rerun <実行ID> --failed        # 失敗したジョブだけやり直す
```

ブラウザから見るときはリポジトリの Actions タブ。

## よくある失敗（実測）

### ① Maven Central が 429 を返す

2026-12-18、`main` への push で2回連続で落ちた（実行ID `50265781848` ほか）。
33秒で失敗していて、**テストは1件も実行されていない。**

```
FAILURE: Build failed with an exception.
> Could not resolve all artifacts for configuration 'classpath'.
   > Could not resolve org.springframework.boot:spring-boot-buildpack-platform:4.1.2.
         > Could not GET 'https://repo.maven.apache.org/maven2/.../spring-boot-buildpack-platform-4.1.2.pom'.
           Received status code 429 from server: Too Many Requests
```

`429 Too Many Requests` は「要求が多すぎる」という意味で、**Maven Central 側が一時的に断っている。**
GitHub Actions の実行環境は共有のIPから出ていくため、他の利用者の分も合算されてレート制限に当たることがある。

コード側の問題ではないので、やり直せば通る。

```bash
gh run rerun <実行ID> --failed
```

失敗した場所が `Could not resolve` や `Could not GET` の段階であれば、まずこれを疑う。
**テストが実行された形跡があるかどうか**（`> Task :test` が出ているか）で切り分けられる。

### ② 失敗した実行が空のキャッシュを残す

①をやり直しても、依存関係の取得が毎回やり直しになって状況が変わらなかった。
調べたところ、**失敗した実行が中身のないキャッシュを保存していた。**

仕組みはこうなっている。

- ジョブの最後に走る `Post` ステップは、**ジョブが失敗してもキャッシュを保存する**
- 429 で依存関係を1つも取得できていないので、保存されるのはほぼ空のもの
- キャッシュは**7日間アクセスがないと消える**。毎回読まれている以上、放っておいても消えない

実測した内容。

| 時刻 | 出来事 |
| --- | --- |
| 09:24:27 | 失敗した実行が `gradle-dependencies-v2-6103471bed…` を保存（4,073バイト） |
| 10:05 | やり直して成功。それでもキャッシュの作成時刻は 09:24:27 のまま |

成功した実行がなぜ保存し直さなかったのかは、**ログからは特定できていない。**
キーが一致したものとして扱われ、保存がスキップされたように見える。

対処は消すこと。

```bash
# 一覧（IDとサイズを見る）
gh api repos/:owner/:repo/actions/caches \
  -q '.actions_caches[] | "\(.id)  \(.size_in_bytes)  \(.key)"'

# 削除
gh api --method DELETE repos/:owner/:repo/actions/caches/<キャッシュID>
```

消したあとで再実行した結果。

| キー | サイズ |
| --- | --- |
| 削除前 `gradle-dependencies-v2-6103471bed…` | 4,073 バイト |
| 削除後 `gradle-dependencies-v2-9e487c1a88…` | 52,133,509 バイト |

**キーの末尾は中身から計算される**ため、空のものと実体が入ったもので別のキーになる。
あわせて `gradle-transforms-v2`（8.9MB）も新しくできた。失敗した実行ではそこまで到達していなかったため、存在していなかった。

キャッシュが正常に効いていれば依存関係を取り直さないので、**①の429に当たる経路そのものが減る。**

なお `gradle-wrapper-zips-v2`（140MB）はGradle本体で、取得先が `services.gradle.org` のため 429 とは無関係。

### ③ キャッシュが書かれるのは `main` の実行だけ

`gradle/actions/setup-gradle` は、**既定ブランチの実行でだけキャッシュを保存する。**
プルリクエストの実行は読み取り専用で、`main` が保存したものを読むだけ。

プルリクエストの実行だけが遅いときは、これが理由であることがある。

## 切り分けの入口

| 症状 | 最初に疑うこと |
| --- | --- |
| `429 Too Many Requests` | Maven Central の一時的な制限。やり直す |
| やり直しても毎回依存関係を取り直す | 空のキャッシュが残っていないか（サイズを見る） |
| 手元では通るのにCIだけ落ちる | JDKのバージョンが `build.gradle` と `test.yml` でずれていないか |
| `Permission denied: ./gradlew` | Gitに記録された実行権限（`git ls-files -s gradlew` が `100755` か） |
| ワークフロー自体が動かない | ファイルの置き場所（`.github/workflows/` 直下か）とYAMLのインデント |

`Gradle 9.6.0 is out of date` という注意書きが毎回出るが、**これは失敗ではない。** 新しい版があるという案内。
