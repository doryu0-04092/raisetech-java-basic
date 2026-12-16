# 読み物。apply しない（README.md を参照）。

variable "region" {
  description = "リソースを作るリージョン"
  type        = string
  default     = "ap-northeast-1"
}

variable "project" {
  description = "タグとリソース名の接頭辞に使う"
  type        = string
  default     = "StudentManagement"
}

variable "key_pair_name" {
  description = "EC2にSSHするためのキーペア名。Terraform では作らず、既にあるものを指す"
  type        = string
  default     = "Student Management"
}

variable "my_ip_cidr" {
  description = "SSHを許可する自宅のグローバルIP。/32 で1台だけに絞る"
  type        = string
  # 既定値を置かない。コンソールの「マイIP」に相当するが、
  # コードでは自動で埋まらないため、実行時に渡す必要がある。
  # 家庭用回線はIPが変動するので、変わったら渡し直す。
}

variable "db_password" {
  description = "RDSのマスターパスワード"
  type        = string
  sensitive   = true
  # 既定値を置かない。これが apply の安全装置も兼ねている。
  #
  # sensitive = true は plan の出力に値を出さないだけで、
  # **state ファイルには平文で入る**。state を S3 に置くなら暗号化が要る。
  # 実務では Secrets Manager から読むか、RDS の manage_master_user_password を使う。
}
