# 読み物。apply しない（README.md を参照）。

# DBサブネットグループは「既にあるサブネットの名簿」にすぎない。
# 実体を作るものではなく、どのサブネットに置いてよいかをRDSに教えるためのもの。
#
# **2つ以上のAZのサブネットが必要**。サブネットはAZをまたげないのに、
# RDSは複数AZへの配置を前提にしているため。
resource "aws_db_subnet_group" "main" {
  name       = "rds-ec2-db-subnet-group"
  subnet_ids = [for s in aws_subnet.private_db : s.id]

  tags = { Name = "${var.project}-db-subnet-group" }
}

resource "aws_db_instance" "main" {
  identifier     = "studentmanagementdb"
  engine         = "mysql"
  engine_version = "8.4"
  instance_class = "db.t4g.micro"

  allocated_storage = 20
  storage_type      = "gp2"
  storage_encrypted = true

  # ここを空にすると、MySQLサーバーだけができてデータベースが1つも無い状態になる。
  # Flyway が作るのはテーブルから下だけなので、後から CREATE DATABASE が要る。
  # **作成済みのRDSには後から設定できない**項目。
  db_name = "raisetech"

  username = "admin"
  password = var.db_password

  db_subnet_group_name   = aws_db_subnet_group.main.name
  vpc_security_group_ids = [aws_security_group.rds.id]

  # **ここが true だとDBがインターネットに露出する。**
  # plan のレビューで真っ先に見る箇所。
  publicly_accessible = false

  multi_az                = false
  backup_retention_period = 1

  # 検証用。実務では true にし、削除時にスナップショットを残す。
  skip_final_snapshot = true

  tags = { Name = "${var.project}-db" }
}

output "db_endpoint" {
  description = "アプリの DB_URL に入れるホスト名"
  value       = aws_db_instance.main.address
}
