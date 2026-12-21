--liquibase formatted sql

--changeset luudong:319-bo-co-dong-dot-kiem-ke
--comment Bỏ cờ "đợt đã đóng" của đợt kiểm kê (quyết định 13/12/2026, JOB-04): giao diện chưa từng có nút đóng / mở lại đợt, cờ chỉ đặt được qua API khi sửa đợt nháp. Hạn nộp là mốc mềm (GBR-12), đợt đã duyệt luôn nhận biên bản. Không còn code, truy vấn hay ràng buộc nào đọc cột này.
ALTER TABLE inventory_campaigns DROP COLUMN closed;
--rollback ALTER TABLE inventory_campaigns ADD COLUMN closed BOOLEAN NOT NULL DEFAULT FALSE;
