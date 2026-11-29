--liquibase formatted sql

--changeset luudong:311b-quy-tac-ma-to-chuyen-mon-khi-cai-moi
--preconditions onFail:MARK_RAN onError:HALT
--precondition-sql-check expectedResult:1 SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'subject_groups'
--comment Cài mới trên CSDL trống: dữ liệu gốc (282) không có quy tắc sinh mã của Tổ chuyên môn nên 312 dừng ở bước đánh lại mã subject_groups. Thêm quy tắc đó trước 312 (313 sẽ gỡ cả bảng lẫn quy tắc). CSDL đã chạy 313 thì bảng không còn, changeset được đánh dấu đã chạy, không làm gì.
INSERT INTO code_rules (code, name, sort_order, active, target, prefix, number_length, current_number, created_at)
SELECT 'to_chuyen_mon', 'Tổ Chuyên Môn', 21, TRUE, 'subject_groups', 'TCM', 3, 0, now()
WHERE NOT EXISTS (SELECT 1 FROM code_rules WHERE target = 'subject_groups');
--rollback DELETE FROM code_rules WHERE target = 'subject_groups' AND code = 'to_chuyen_mon';
