# 読み物。apply しない（README.md を参照）。
#
# コンソールの「VPCなど」ウィザードが一度に作ったものを、1つずつ書き下したもの。
# ウィザードは 1画面で VPC・サブネット4つ・ルートテーブル・IGW をまとめて作る。

resource "aws_vpc" "main" {
  cidr_block           = "10.0.0.0/16"
  enable_dns_hostnames = true
  enable_dns_support   = true

  tags = { Name = "${var.project}-vpc" }
}

resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id

  tags = { Name = "${var.project}-igw" }
}

# ===== サブネット =====
#
# 「役割 × AZ」のマス目になっている。
#   縦（役割）  : パブリック / プライベート（アプリ） / プライベート（DB）
#   横（AZ）    : 1a / 1c / 1d
#
# サブネットはAZをまたげないため、AZの数だけ作る必要がある。

resource "aws_subnet" "public" {
  for_each = {
    "ap-northeast-1a" = "10.0.0.0/20"
    "ap-northeast-1c" = "10.0.16.0/20"
  }

  vpc_id            = aws_vpc.main.id
  availability_zone = each.key
  cidr_block        = each.value

  # コンソールの「パブリックIPの自動割り当て」に相当する。
  # false のままだと、起動したEC2にパブリックIPが付かない。
  # 既存インスタンスには後から適用できず、作り直しになる。
  map_public_ip_on_launch = false

  tags = { Name = "${var.project}-subnet-public-${each.key}" }
}

resource "aws_subnet" "private_app" {
  for_each = {
    "ap-northeast-1a" = "10.0.128.0/20"
    "ap-northeast-1c" = "10.0.144.0/20"
  }

  vpc_id            = aws_vpc.main.id
  availability_zone = each.key
  cidr_block        = each.value

  tags = { Name = "${var.project}-subnet-private-${each.key}" }
}

# DB用だけ /25（123アドレス）と小さい。
# RDSは1インスタンスにつきIPが1つで、水平にスケールさせないため。
resource "aws_subnet" "private_db" {
  for_each = {
    "ap-northeast-1a" = "10.0.33.0/25"
    "ap-northeast-1c" = "10.0.32.0/25"
    "ap-northeast-1d" = "10.0.32.128/25"
  }

  vpc_id            = aws_vpc.main.id
  availability_zone = each.key
  cidr_block        = each.value

  tags = { Name = "RDS-Pvt-subnet-${each.key}" }
}

# ===== ルートテーブル =====
#
# 「パブリックサブネット」という設定項目は存在しない。
# 0.0.0.0/0 の宛先が IGW になっているルートテーブルが紐づいているかどうか、
# それだけがパブリックとプライベートの違いである。

resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id

  route {
    cidr_block = "0.0.0.0/0"
    gateway_id = aws_internet_gateway.main.id
  }

  tags = { Name = "${var.project}-rtb-public" }
}

# プライベート用はルートを1つも書かない。
# VPC内（10.0.0.0/16）を指す local ルートは、書かなくても必ず存在する。
# EC2からRDSへ届くのはこの local ルートのためで、IGWは関係しない。
resource "aws_route_table" "private" {
  vpc_id = aws_vpc.main.id

  tags = { Name = "${var.project}-rtb-private" }
}

resource "aws_route_table_association" "public" {
  for_each = aws_subnet.public

  subnet_id      = each.value.id
  route_table_id = aws_route_table.public.id
}

resource "aws_route_table_association" "private_app" {
  for_each = aws_subnet.private_app

  subnet_id      = each.value.id
  route_table_id = aws_route_table.private.id
}

resource "aws_route_table_association" "private_db" {
  for_each = aws_subnet.private_db

  subnet_id      = each.value.id
  route_table_id = aws_route_table.private.id
}
