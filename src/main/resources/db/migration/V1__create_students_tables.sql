-- ============================================================
-- 受講生管理システム 初期テーブル定義
--
--   students         : 受講生情報
--   students_courses : 受講生のコース受講情報（students に対して 1:N）
-- ============================================================

CREATE TABLE students (
  id        VARCHAR(36)  NOT NULL COMMENT 'ID（UUID）',
  name      VARCHAR(100) NOT NULL COMMENT '名前（フルネーム）',
  kana_name VARCHAR(100) NOT NULL COMMENT 'フリガナ',
  nickname  VARCHAR(50)  NULL     COMMENT 'ニックネーム',
  email     VARCHAR(255) NOT NULL COMMENT 'メールアドレス',
  area      VARCHAR(100) NULL     COMMENT '住んでいる地域（市区町村）',
  age       INT          NULL     COMMENT '年齢',
  gender    VARCHAR(10)  NULL     COMMENT '性別',
  PRIMARY KEY (id)
) COMMENT = '受講生情報';

CREATE TABLE students_courses (
  id          VARCHAR(36)  NOT NULL COMMENT 'ID（UUID）',
  student_id  VARCHAR(36)  NOT NULL COMMENT '受講生情報のID',
  course_name VARCHAR(100) NOT NULL COMMENT 'コース名',
  start_date  DATETIME     NULL     COMMENT '受講開始日',
  end_date    DATETIME     NULL     COMMENT '受講修了予定日',
  PRIMARY KEY (id),
  KEY idx_students_courses_student_id (student_id),
  CONSTRAINT fk_students_courses_student_id
    FOREIGN KEY (student_id) REFERENCES students (id)
    ON UPDATE RESTRICT
    ON DELETE RESTRICT
) COMMENT = '受講生コース情報';
