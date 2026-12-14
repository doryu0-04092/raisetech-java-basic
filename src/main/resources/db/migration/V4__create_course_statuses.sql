-- ============================================================
-- コースごとの受講状態を記録する（ADR-0035）
--
--   course_statuses : students_courses に対して 1:1
-- ============================================================

-- ------------------------------------------------------------
-- 1. テーブルを作る
--
--   なぜ students_courses に列を足さないか。
--     状態は業務の進行に合わせて変わるもので、コース名や受講期間とは
--     変更の頻度も理由も違う。将来「いつ変わったか」の履歴が必要になったとき、
--     別テーブルなら行を増やす形に拡張できる（動画44の構成に合わせる）。
--
--   course_id を UNIQUE にする理由。
--     「1コースにつき現在の状態を1行だけ持つ」と決めた（ADR-0035）。
--     アプリ側のチェックだけに頼ると、2行目が入った時点で
--     「どちらが現在の状態か」を決められなくなる。DBで保証する。
--
--   status を ENUM にしない理由。
--     MySQL の ENUM は値を足すたびに ALTER TABLE が要る。
--     状態が5つ目に増えるとテーブル定義の変更になり、
--     Java 側の enum と二重管理になる。
--     値の正しさは Java の CourseStatus enum で担保する（ADR-0035）。
--
--   updated_at を持つ理由。
--     「いつこの状態になったか」は履歴を持たなくても1点だけなら残せる。
--     調査で「いつから受講中なのか」を聞かれたときに答えられる。
--     履歴そのものが要るようになったら、そのとき別テーブルを足す。
-- ------------------------------------------------------------
CREATE TABLE course_statuses (
  id         VARCHAR(36) NOT NULL COMMENT 'ID（UUID）',
  course_id  VARCHAR(36) NOT NULL COMMENT '受講生コース情報のID',
  status     VARCHAR(20) NOT NULL COMMENT '受講状態（仮登録・本登録・受講中・受講終了）',
  updated_at DATETIME    NOT NULL COMMENT 'この状態になった日時',
  PRIMARY KEY (id),
  CONSTRAINT uk_course_statuses_course_id UNIQUE (course_id),
  CONSTRAINT fk_course_statuses_course_id
    FOREIGN KEY (course_id) REFERENCES students_courses (id)
    ON UPDATE RESTRICT
    ON DELETE RESTRICT
) COMMENT = 'コースごとの受講状態';

-- ------------------------------------------------------------
-- 2. 既存のコースに「仮登録」を入れる
--
--   既存の行に状態が無いままだと、取得時に「コースはあるが状態が無い」
--   という、アプリが想定しない組み合わせが残る。
--   状態を持たない行を作らないと決めた以上、ここで埋める。
--
--   なぜ「仮登録」か。
--     既存データが実際にどの段階かは分からない。
--     推測で「受講中」を入れると、誤った事実を記録することになる。
--     「仮登録」は開始地点であり、そこから自由に動かせる（ADR-0035）。
--
--   UUID() は行ごとに評価されるため、1行ずつ異なるIDになる。
-- ------------------------------------------------------------
INSERT INTO course_statuses (id, course_id, status, updated_at)
SELECT UUID(), id, '仮登録', NOW()
FROM students_courses;
