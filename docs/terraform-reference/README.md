# Terraform 対応コード（読み物。実行しない）

**このディレクトリのコードは `terraform apply` してはいけない。**

2026-12-17 に AWS のコンソールで手作業で作った構成を、Terraform で書くとどうなるかを
並べて読むために置いてある。実行すると、

- 既存のリソースと**同じものをもう一組**作る（課金が二重になる）
- `terraform import` を誤ると、**既存のリソースを削除する**

Terraform は state（実物の記録）を持たないリソースを「存在しないもの」として扱うため、
コンソールで作った実物をこのコードは一切認識しない。

安全装置として `db_password` に既定値を置いていないため、
`terraform plan` は入力を求めて止まる。意図せず走ることはない。

## 対応表

コンソールの入力欄と引数名の対応は
[../terraform-console-mapping.md](../terraform-console-mapping.md) にある。

## 置き場所について

実務では `terraform/` か `infra/` をリポジトリ直下に置く。
ここが `docs/` の下にあるのは、**読み物であって運用対象ではない**ためである。

## ファイル構成

| ファイル | 内容 |
| --- | --- |
| `provider.tf` | プロバイダとバージョン固定 |
| `variables.tf` | 入力変数 |
| `network.tf` | VPC・サブネット・ルートテーブル・IGW |
| `security_groups.tf` | SG 3つとルール |
| `compute.tf` | EC2 |
| `database.tf` | RDS・DBサブネットグループ |
| `loadbalancer.tf` | ALB・リスナー・ターゲットグループ |

実務でもこの程度の粒度で分ける。1ファイルに全部書くと読めなくなるため。
