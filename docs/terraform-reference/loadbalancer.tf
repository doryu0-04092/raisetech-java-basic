# 読み物。apply しない（README.md を参照）。

resource "aws_lb" "main" {
  name               = "${var.project}ALB"
  load_balancer_type = "application"
  internal           = false
  security_groups    = [aws_security_group.alb.id]

  # **2つ以上のAZのサブネットが必須**。1台のALBが複数AZに足を置く仕組みで、
  # AZごとにALBを立てるのではない。ウィザードがパブリックサブネットを
  # 2つ作っていたのは、この要求を満たすため。
  subnets = [for s in aws_subnet.public : s.id]

  tags = { Name = "${var.project}ALB" }
}

resource "aws_lb_target_group" "app" {
  name     = "${var.project}TG"
  port     = 80
  protocol = "HTTP"
  vpc_id   = aws_vpc.main.id

  # インスタンスを直接指す方式。ほかに ip / lambda がある。
  target_type = "instance"

  health_check {
    enabled  = true
    protocol = "HTTP"
    # `/` はこのアプリでは404になる。ヘルスチェックが通らず503になるため
    # 実在するパスを指す必要がある。
    path = "/students"
    # 「トラフィックポート」。登録時に指定した 8080 が使われる。
    port                = "traffic-port"
    interval            = 30
    timeout             = 5
    healthy_threshold   = 5
    unhealthy_threshold = 2
    # 実物は "200,400,404" になっている。404を正常とみなす設定で、
    # URLを打ち間違えても healthy になってしまう。200 だけにすべき。
    matcher = "200"
  }

  tags = { Name = "${var.project}TG" }
}

# ターゲットグループへの登録。
# **ポートの指定を忘れると80で登録され**、8080で待つアプリに届かない。
resource "aws_lb_target_group_attachment" "app" {
  target_group_arn = aws_lb_target_group.app.arn
  target_id        = aws_instance.app.id
  port             = 8080
}

# リスナーが無いと、ターゲットは "unused" のままで通信が流れない。
# ALBが外から受ける番号（80）と、EC2へ送る番号（8080）は別々に決まる。
resource "aws_lb_listener" "http" {
  load_balancer_arn = aws_lb.main.arn
  port              = 80
  protocol          = "HTTP"

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.app.arn
  }
}

# HTTPSにするには証明書が要る。
# ACMの正規発行には**自分が所有するドメイン**が必要で、
# ALBの *.elb.amazonaws.com はAWSの所有なので検証できない。
# SGで443を開けるだけではHTTPSは動かない。
#
# resource "aws_lb_listener" "https" {
#   load_balancer_arn = aws_lb.main.arn
#   port              = 443
#   protocol          = "HTTPS"
#   certificate_arn   = aws_acm_certificate.main.arn
#   ...
# }

output "alb_dns_name" {
  description = "ブラウザで開くURL"
  value       = aws_lb.main.dns_name
}
