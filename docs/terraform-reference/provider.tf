# 読み物。apply しない（README.md を参照）。

terraform {
  # Terraform 本体のバージョン。実務では必ず固定する。
  # 固定しないと、各自の手元のバージョン差で plan の結果が変わる。
  required_version = "~> 1.15"

  required_providers {
    aws = {
      source = "hashicorp/aws"
      # 「6.x 系のうち最新」の意味。メジャーバージョンの変更は
      # 引数名の削除を伴うため、上げるときは意識して上げる。
      version = "~> 6.0"
    }
  }

  # 実務ではここに backend を書き、state を S3 などに置く。
  # 手元に state を置くと、複数人で触ったときに壊れる。
  #
  # backend "s3" {
  #   bucket = "..."
  #   key    = "student-management/terraform.tfstate"
  #   region = "ap-northeast-1"
  # }
}

provider "aws" {
  region = var.region
}
