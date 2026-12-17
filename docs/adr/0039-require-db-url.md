# ADR-0039: 接続先URLにもフォールバックを置かない

- **日付**: 2026-12-18
- **ステータス**: 承認
- **関連**: ADR-0038（この決定を一部上書きする）, Issue #35

## 背景

ADR-0038 では、認証情報からはフォールバックを外した一方、接続先URLには既定値を残した。

```properties
spring.datasource.url=${DB_URL:jdbc:mysql://localhost:3306/raisetech?characterEncoding=UTF-8}
```

ADR-0038 が記録した理由は「URLは秘密情報ではなく、誤った既定値のまま動き続ける危険が無い」
「`localhost` を向いたまま別の環境で起動すれば、接続できずにその場で落ちる」の2点である。

その後2つの事実が出てきた。

**`.env` の仕組みを同時に入れていた。** `spring.config.import=optional:file:./.env[.properties]`
により、ローカル開発では `.env` に書いた値が読まれる。
**既定値が無くてもローカル開発の手間は増えない。** 既定値を外すコストが消えていた。

**動画52で、本番の作法は環境変数で渡すことだと確認した。** 講義では
`~/.bash_profile` に `SPRING_DATASOURCE_URL` を書く方法が示されている。
この方法を採る場合、`application.properties` 側の値は上書きされるだけなので害はない。
しかし **`.bash_profile` の記述を消したり `source` を忘れたりすると、
ファイルに書かれた `localhost` が既定値として生き返る。**

残した既定値は「秘密でないから安全」ではなく、
**渡し忘れを隠す仕掛け**として働く。接続先が間違っていれば即わかるという想定は、
`localhost` という実在しうる宛先が書かれている限り成立しない。
EC2上では存在しないMySQLを探して落ちるが、
開発者の手元やDockerが動いている機械では**繋がってしまう**。

## 決定

**接続先URLからもフォールバックを外し、`DB_URL` を必須にする。**

```properties
spring.datasource.url=${DB_URL}
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
```

`application.properties` から `localhost` という文字列が消える。
接続先は**必ず外から渡す**ことになり、渡し忘れたまま別のDBへ繋ぎにいく経路が無くなる。

**外した値は `.env.example` に移す。**

```
DB_URL=jdbc:mysql://localhost:3306/raisetech?characterEncoding=UTF-8
DB_USERNAME=root
DB_PASSWORD=root
```

`cp .env.example .env` は従来どおり初回に一度だけ実行する。
ローカル開発の手順は変わらない。

### 未設定時の挙動（実測）

`DB_URL` を渡さずに `./gradlew bootRun` を実行すると、Flywayが最初にDBへ接続するため
Tomcatが待ち受けを始める前に落ちる。

```
java.lang.RuntimeException: Driver com.mysql.cj.jdbc.Driver claims to not accept jdbcUrl, ${DB_URL}
```

**プレースホルダが解決されず、そのまま文字列として渡る**のは ADR-0038 に記録したとおりである。
ただし認証情報の場合（`Access denied for user '${DB_USERNAME}'`）と違い、
**メッセージに変数名がそのまま現れるため、原因が渡し忘れであると読み取れる。**

## 影響

- `.env` に `DB_URL` が無い既存の作業環境は、`cp .env.example .env` のやり直しが要る。
- テストへの影響は無い。`@MybatisTest` はH2に自動置換し、`@WebMvcTest` は `DataSource` を生成しないため、
  どちらも `spring.datasource.*` を参照しない。**`.env` を外した状態で274件すべて通ることを実測した。**
- `compose.yaml` の `${DB_PASSWORD:-root}` は従来どおり残す。
  ローカルのコンテナを起動するためだけの値であり、外部へ繋ぎにいく経路が無いため（ADR-0038 と同じ判断）。

## 却下した案

**起動時に検証するBeanを置く。** `DB_URL` が未設定なら専用のメッセージで落とす方法。
ADR-0038 でも却下しており、判断は変わらない。
フォールバックを外すだけで同じ結果が得られるうえ、実測したメッセージに変数名が出るため、
検証コードを足す利得が小さい。

**既定値を残したまま警告ログを出す。** 「既定値を使った」とWARNで記録する方法。
落ちないので、ログを見ない限り気づけない。渡し忘れを止めたいという目的に合わない。

**`SPRING_DATASOURCE_URL` に統一する。** 動画52の方法に合わせ、独自の `DB_URL` をやめる案。
Springの既定名は `application.properties` の記述なしで効くため、ファイルを触れない環境では利点がある。
しかしその方式では**ファイルに書いた値が常に既定値として残る**ため、
今回の目的を達成できない。なお両者は併用でき、`SPRING_DATASOURCE_URL` を渡せば
`${DB_URL}` は評価されないので、この決定が将来の選択肢を狭めることはない。

**無効な既定値を置く。** `${DB_URL:jdbc:mysql://DB_URL_NOT_SET:3306/}` のように、
必ず失敗する宛先を既定値にする案。落ちるという結果は同じだが、
「既定値がある」という記述が残るため、後から読んだ人が有効な値に戻す余地を残す。

## 見直す引き金

- デプロイ先が `.env` も環境変数も渡せない構成になった場合（この決定は成立しない）。
- `SPRING_DATASOURCE_*` へ統一する判断をした場合（`${DB_URL}` の記述が不要になる）。
- Secrets Manager など外部の秘密情報管理に移行した場合（渡し方の前提が変わる）。
