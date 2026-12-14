--liquibase formatted sql

--changeset luudong:322-quyen-phieu-ghi-tang
-- Tên và mô tả quyền hiện ở màn Vai trò còn ghi "phiếu nhập", chứng từ này tên là "phiếu ghi tăng".
UPDATE permissions
   SET name = REPLACE(name, 'phiếu nhập', 'phiếu ghi tăng'),
       description = REPLACE(description, 'phiếu nhập', 'phiếu ghi tăng')
 WHERE code LIKE 'equipment_intakes:%';
--rollback UPDATE permissions SET name = REPLACE(name, 'phiếu ghi tăng', 'phiếu nhập'), description = REPLACE(description, 'phiếu ghi tăng', 'phiếu nhập') WHERE code LIKE 'equipment_intakes:%';
