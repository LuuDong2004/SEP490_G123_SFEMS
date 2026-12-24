--liquibase formatted sql

--changeset luudong:324-ly-do-huy-phieu-ghi-tang-500
--comment Lý do huỷ phiếu ghi tăng dài tới 500 ký tự như form, entity và các bảng phiếu khác (bản 037 để 255).
ALTER TABLE equipment_intakes ALTER COLUMN cancel_reason TYPE VARCHAR(500);
--rollback ALTER TABLE equipment_intakes ALTER COLUMN cancel_reason TYPE VARCHAR(255);
