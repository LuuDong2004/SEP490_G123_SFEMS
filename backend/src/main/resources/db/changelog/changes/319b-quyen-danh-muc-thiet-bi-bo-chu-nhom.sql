--liquibase formatted sql

--changeset luudong:319b-quyen-danh-muc-thiet-bi-bo-chu-nhom
--comment Tên và mô tả quyền danh mục thiết bị còn chữ "nhóm thiết bị" từ 031. Màn Quyền, ma trận quyền hiện chữ này. Đổi theo thuật ngữ Báo cáo 3 (Danh mục thiết bị, thiết bị trong danh mục). Chỉ đổi dòng còn nguyên chữ cũ.
UPDATE permissions SET name = 'Xem danh mục thiết bị'
 WHERE code = 'equipment_catalogs:read' AND name = 'Xem nhóm thiết bị';
UPDATE permissions SET description = 'Xem danh mục thiết bị dùng chung'
 WHERE code = 'equipment_catalogs:read' AND description = 'Xem cây nhóm thiết bị';
UPDATE permissions SET name = 'Sửa danh mục thiết bị'
 WHERE code = 'equipment_catalogs:write' AND name = 'Sửa nhóm thiết bị';
UPDATE permissions SET description = 'Thêm và sửa thiết bị trong danh mục'
 WHERE code = 'equipment_catalogs:write' AND description = 'Thêm và sửa nhóm thiết bị';
--rollback UPDATE permissions SET name = 'Xem nhóm thiết bị', description = 'Xem cây nhóm thiết bị' WHERE code = 'equipment_catalogs:read';
--rollback UPDATE permissions SET name = 'Sửa nhóm thiết bị', description = 'Thêm và sửa nhóm thiết bị' WHERE code = 'equipment_catalogs:write';
