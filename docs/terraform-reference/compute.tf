# 読み物。apply しない（README.md を参照）。

# AMI IDはリージョンごとに違い、更新でも変わる。
# IDを直書きすると他リージョンで動かず、古いAMIに固定される。
data "aws_ami" "al2023" {
  most_recent = true
  owners      = ["amazon"]

  filter {
    name   = "name"
    values = ["al2023-ami-2023.*-kernel-6.1-x86_64"]
  }
}

resource "aws_instance" "app" {
  ami           = data.aws_ami.al2023.id
  instance_type = "t3.micro"
  key_name      = var.key_pair_name

  # EC2は1つのサブネットにしか置けず、**作成後に移動できない**。
  # ネットワーク設定を間違えたEC2は、直すのではなく作り直す。
  subnet_id              = aws_subnet.public["ap-northeast-1a"].id
  vpc_security_group_ids = [aws_security_group.ec2.id]

  # サブネット側の map_public_ip_on_launch を上書きする。
  # コンソールの起動ウィザードで「有効」を選ぶのと同じ。
  #
  # 2024年2月から、パブリックIPv4は付いている間ずっと課金される
  # （$0.005/時）。Elastic IP でも同額で、取得方法による差はない。
  associate_public_ip_address = true

  root_block_device {
    volume_size = 8
    volume_type = "gp3"
    encrypted   = true
  }

  # インスタンスメタデータの v2 を必須にする。
  # v1 が有効だと、SSRFでIAMロールの一時認証情報を抜かれる経路が残る。
  metadata_options {
    http_tokens = "required"
  }

  tags = { Name = "${var.project}-app" }
}

output "app_public_ip" {
  description = "SSH接続先。インスタンスを停止すると変わる"
  value       = aws_instance.app.public_ip
}
