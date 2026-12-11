--liquibase formatted sql

--changeset luudong:318-dieu-chinh-chuan-theo-truong
--comment NH-X01: chỉ mục "một điều chỉnh còn hiệu lực" tính theo từng trường. Bản 279 thiếu school_id nên hai trường không có điểm trường không cùng điều chỉnh được một dòng danh mục trong một năm học.
-- Phòng hờ dữ liệu trùng theo khoá mới (cùng trường, năm, điểm trường, dòng danh mục, còn hiệu lực): giữ dòng mới nhất,
-- cho các dòng cũ hơn hết hiệu lực kèm lý do — không xoá, để còn vết.
UPDATE school_norm_adjustments a
SET status = 'EXPIRED', expired_reason = 'Trùng điều chỉnh của cùng trường — giữ bản mới nhất (sửa NH-X01)', expired_at = now()
WHERE a.status <> 'EXPIRED'
  AND EXISTS (SELECT 1 FROM school_norm_adjustments b
              WHERE b.status <> 'EXPIRED' AND b.school_id = a.school_id AND b.school_year_id = a.school_year_id
                AND COALESCE(b.campus_id, 0) = COALESCE(a.campus_id, 0) AND b.norm_id = a.norm_id
                AND (COALESCE(b.updated_at, b.created_at), b.id) > (COALESCE(a.updated_at, a.created_at), a.id));
DROP INDEX IF EXISTS uq_school_norm_adjustments_live;
CREATE UNIQUE INDEX uq_school_norm_adjustments_live
    ON school_norm_adjustments (school_id, school_year_id, COALESCE(campus_id, 0), norm_id)
    WHERE status <> 'EXPIRED';
--rollback DROP INDEX IF EXISTS uq_school_norm_adjustments_live;
--rollback CREATE UNIQUE INDEX uq_school_norm_adjustments_live ON school_norm_adjustments (school_year_id, COALESCE(campus_id, 0), norm_id) WHERE status <> 'EXPIRED';
