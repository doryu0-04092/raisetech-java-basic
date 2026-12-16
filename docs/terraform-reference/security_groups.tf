# 読み物。apply しない（README.md を参照）。
#
# SGは「入館証の種類」に近い。先に種類を定義し、後からリソースに配る。
# 1つのSGを複数のリソースに付けられるし、1つのリソースに複数のSGを付けられる。
#
# **SGはステートフル**。インバウンドで許可した通信の戻りは、
# アウトバウンドに書かなくても通る。だから絞るのはインバウンドだけでよい。
# 例外は、自分から相手に接続しにいく向き（ALB → EC2 など）。

# ===== ALB用 =====

resource "aws_security_group" "alb" {
  name        = "${var.project}ALB_SG"
  description = "ALB. Accepts HTTP from the internet"
  vpc_id      = aws_vpc.main.id

  tags = { Name = "${var.project}ALB_SG" }
}

# ルールは aws_security_group のブロックではなく、別リソースで書く。
# ブロックで書くと、コンソールで足した1行を Terraform が「余計なもの」として
# 消してしまう。別リソースなら、管理していない行に手を出さない。
resource "aws_vpc_security_group_ingress_rule" "alb_http" {
  security_group_id = aws_security_group.alb.id

  # ここが 0.0.0.0/0 で正しい唯一の場所。
  # 外に開く穴はALBの80番だけに集約する。
  cidr_ipv4   = "0.0.0.0/0"
  ip_protocol = "tcp"
  from_port   = 80
  to_port     = 80
  description = "HTTP from anywhere"
}

# ALB → EC2 はALBが自分から始める通信なので、アウトバウンドが要る。
# 新規SGの既定は「全許可」だが、絞るならこう書く。
resource "aws_vpc_security_group_egress_rule" "alb_to_ec2" {
  security_group_id = aws_security_group.alb.id

  # IPではなくSGを指す。EC2が増減しても書き換えずに済む。
  referenced_security_group_id = aws_security_group.ec2.id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
  description                  = "Forward to app port"
}

# ===== EC2用 =====

resource "aws_security_group" "ec2" {
  name        = "ec2-rds-1"
  description = "EC2. Accepts traffic from the ALB only"
  vpc_id      = aws_vpc.main.id

  tags = { Name = "ec2-rds-1" }
}

resource "aws_vpc_security_group_ingress_rule" "ec2_from_alb" {
  security_group_id = aws_security_group.ec2.id

  referenced_security_group_id = aws_security_group.alb.id
  ip_protocol                  = "tcp"
  from_port                    = 8080
  to_port                      = 8080
  description                  = "App port from ALB"
}

# コンソールの「マイIP」に相当する。
# /32 で1台に絞る。ここを 0.0.0.0/0 にすると、総当たり攻撃の入口になる。
resource "aws_vpc_security_group_ingress_rule" "ec2_ssh" {
  security_group_id = aws_security_group.ec2.id

  cidr_ipv4   = var.my_ip_cidr
  ip_protocol = "tcp"
  from_port   = 22
  to_port     = 22
  description = "SSH from my IP only"
}

# JDKのインストールなどで外に出る必要があるため、外向きは全許可。
# 相手も番号も事前に特定できない通信（DNS・NTP・パッケージミラー）が多く、
# 絞る手間のわりに効果が薄い。
resource "aws_vpc_security_group_egress_rule" "ec2_all" {
  security_group_id = aws_security_group.ec2.id

  cidr_ipv4   = "0.0.0.0/0"
  ip_protocol = "-1"
  description = "All outbound"
}

# ===== RDS用 =====

resource "aws_security_group" "rds" {
  name        = "rds-ec2-1"
  description = "RDS. Accepts MySQL from the EC2 security group only"
  vpc_id      = aws_vpc.main.id

  tags = { Name = "rds-ec2-1" }
}

resource "aws_vpc_security_group_ingress_rule" "rds_from_ec2" {
  security_group_id = aws_security_group.rds.id

  referenced_security_group_id = aws_security_group.ec2.id
  ip_protocol                  = "tcp"
  from_port                    = 3306
  to_port                      = 3306
  description                  = "MySQL from EC2"
}

# RDS側のアウトバウンドは書かない。
# ステートフルなので、クエリ結果の返送はインバウンドの許可だけで通る。
