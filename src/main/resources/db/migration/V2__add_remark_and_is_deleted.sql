-- 備考欄と削除フラグを追加する。
-- 削除フラグは論理削除用。レコードを物理削除せず、フラグを立てて検索対象から外す。
ALTER TABLE students
  ADD COLUMN remark     VARCHAR(255)                  COMMENT '備考',
  ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT false COMMENT '削除フラグ（論理削除）';
