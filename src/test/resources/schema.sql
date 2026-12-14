-- ============================================================
-- テスト用スキーマ（H2 インメモリDB）
--
-- 本番は Flyway の db/migration が作る。こちらはその最終形を手で写したもの。
-- 本番のSQLをそのままコピーできない理由は次の4点。
--
--   1. IF(cond, a, b) は MySQL 固有の関数。H2 には無いので CASE WHEN に置き換える
--   2. CREATE TABLE 内の COMMENT 句、インラインの KEY 句は H2 が解釈しない
--   3. STORED / VIRTUAL の指定が H2 に無い
--   4. V5 の CHECK 制約（status を4値に縛る）は H2 に写せない。
--      course_statuses に同じ CHECK を足すと、H2 2.4.240 は '受講中' のような
--      正しい値の INSERT まで拒否する（2026-12-15 実測）。原因は特定できていない。
--      テストコードから同じ ALTER TABLE を実行した場合は正しく動くため、
--      このファイル経由で足したときだけ起きる。
--      そのため、CHECK 制約の効き目は MySQL で直接確かめている。
--
-- 【注意】db/migration を変更したらこのファイルも手で合わせること。
--         ずれても例外は出ず、テストだけが通る状態になる。
-- ============================================================

DROP TABLE IF EXISTS course_statuses;
DROP TABLE IF EXISTS students_courses;
DROP TABLE IF EXISTS students;

CREATE TABLE students (
  id         VARCHAR(36)  NOT NULL,
  name       VARCHAR(100) NOT NULL,
  kana_name  VARCHAR(100) NOT NULL,
  nickname   VARCHAR(50)  NULL,
  email      VARCHAR(255) NOT NULL,
  area       VARCHAR(100) NULL,
  age        INT          NULL,
  gender     VARCHAR(10)  NULL,
  remark     VARCHAR(255) NULL,
  is_deleted BOOLEAN      NOT NULL DEFAULT FALSE,

  -- 本番は IF(is_deleted, CONCAT(id,'@',email), email)。意味は同じ。
  -- 生きている行は email そのもの、削除済みはIDが混ざるので素のアドレスと一致しない。
  --
  -- 型が VARCHAR_IGNORECASE なのは H2 固有の事情。本番は照合順序
  -- utf8mb4_0900_ai_ci が大文字小文字を無視するが、H2 の既定は区別する。
  -- 型で合わせないと「MySQLでは重複、H2では別物」と判定が食い違う。
  email_key  VARCHAR_IGNORECASE(300) GENERATED ALWAYS AS
               (CASE WHEN is_deleted THEN CONCAT(id, '@', email) ELSE email END),

  PRIMARY KEY (id),
  CONSTRAINT uk_students_email_live UNIQUE (email_key)
);

CREATE TABLE students_courses (
  id          VARCHAR(36)  NOT NULL,
  student_id  VARCHAR(36)  NOT NULL,
  course_name VARCHAR(100) NOT NULL,
  start_date  DATE         NOT NULL,
  end_date    DATE         NOT NULL,

  PRIMARY KEY (id),
  CONSTRAINT fk_students_courses_student_id
    FOREIGN KEY (student_id) REFERENCES students (id)
    ON UPDATE RESTRICT
    ON DELETE RESTRICT
);

CREATE INDEX idx_students_courses_student_id ON students_courses (student_id);

CREATE TABLE course_statuses (
  id         VARCHAR(36) NOT NULL,
  course_id  VARCHAR(36) NOT NULL,
  status     VARCHAR(20) NOT NULL,
  updated_at TIMESTAMP   NOT NULL,

  PRIMARY KEY (id),
  CONSTRAINT uk_course_statuses_course_id UNIQUE (course_id),
  CONSTRAINT fk_course_statuses_course_id
    FOREIGN KEY (course_id) REFERENCES students_courses (id)
    ON UPDATE RESTRICT
    ON DELETE RESTRICT
);
