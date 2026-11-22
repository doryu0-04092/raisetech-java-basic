-- ============================================================
-- 受講期間を日付型にし、メールアドレスを一意にする（ADR-0020 Q15・Q23・Q13）
-- ============================================================

-- ------------------------------------------------------------
-- 1. 受講開始日・修了予定日を DATE NOT NULL にする
--
--   DATETIME → DATE
--     受講期間は年月日で管理する。時刻を持つ必要がない。
--     既存データは時刻が 00:00:00 で揃っているため、切り捨てで失われる値はない。
--
--   NULL → NOT NULL
--     サーバーが登録日を基準に必ず両方を設定するため（ADR-0020 Q15）、
--     API経由では NULL のコースを作れない。
--     DBが許したままにすると、到達不能な状態に備えた NULL チェックを
--     書き続けることになり、書き忘れると既存データで NPE になる。
--
--   【注意】NULL の行が残っているとこの ALTER は失敗する。
--     db/testdata.sql を先に投入して NULL を埋めておく必要がある。
-- ------------------------------------------------------------
ALTER TABLE students_courses
  MODIFY COLUMN start_date DATE NOT NULL COMMENT '受講開始日',
  MODIFY COLUMN end_date   DATE NOT NULL COMMENT '受講修了予定日';

-- ------------------------------------------------------------
-- 2. メールアドレスを「生きている行だけ」一意にする
--
--   なぜ単純な UNIQUE (email) にしないか。
--     論理削除は行を消さないため、削除済みの行が email の枠を占有し続ける。
--     「復活はさせず、再登録は新規登録で行う」と決めた（ADR-0020 Q18）ので、
--     退会した受講生が同じメールアドレスで再入会できなくなってしまう。
--
--   MySQL 8 には条件付きの一意制約（部分インデックス）が無い。
--     UNIQUE (email) WHERE is_deleted = false  ← こう書ける構文が存在しない
--
--   そこで条件を値そのものに埋め込む。
--     生きている行  email_key = "tanaka@example.com"
--                                ↑ ここ同士でだけ衝突する
--     削除済みの行  email_key = "<uuid>@tanaka@example.com"
--                                ↑ id が入るので他と絶対に一致しない
--
--   email_key は生成列。他の列から自動計算される読み取り専用の列であり、
--   INSERT / UPDATE 文に書くとエラーになる。アプリは一切触らない。
--   STORED は書き込み時に計算して実体として保存する指定。
--   VIRTUAL でもインデックスは張れるが、値が実在する方が挙動を追いやすい。
--
--   副産物として、DBが復活を拒否する保険にもなる。
--     削除（false → true）: email_key に id が混ざり、枠が解放される
--     復活（true → false）: email_key が素の email に戻るため、
--                            同じ email の生きている行があれば DB がエラーを返す
--
--   桁数は id(36) + '@'(1) + email(255) = 292 なので 300 で足りる。
--
--   照合順序が utf8mb4_0900_ai_ci なので、大文字小文字を区別しない一意性になる。
--   Yamada@example.com と yamada@example.com は重複として扱われる。
--   メールアドレスの一意判定としては望ましい挙動。
-- ------------------------------------------------------------
ALTER TABLE students
  ADD COLUMN email_key VARCHAR(300)
    GENERATED ALWAYS AS (IF(is_deleted, CONCAT(id, '@', email), email)) STORED
    COMMENT '一意判定用。削除済みはIDを混ぜて衝突させない';

ALTER TABLE students
  ADD CONSTRAINT uk_students_email_live UNIQUE (email_key);
