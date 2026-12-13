--liquibase formatted sql

--changeset luudong:318-thong-bao-bo-duong-dan-man-da-go
--comment Thông báo lập trước khi bỏ màn Tình trạng hệ thống (289) còn trỏ /system-status, bấm vào là trang 404 (HT-TC-18). Bỏ đường dẫn của mọi thông báo không trỏ tới màn còn dùng (danh sách khớp NotificationLinkTest). Cảnh báo vận hành, sao lưu thất bại mang đúng loại SYSTEM_ALERT thay cho ADMIN_MESSAGE.
UPDATE notifications SET link = NULL
WHERE link IS NOT NULL
  AND link !~ '^/(purchase-proposals|procurement-plans|equipment-intakes|inventory-sessions|inventory-campaigns|equipment-minimum|schools|school-year-profile|notification-settings)([/?]|$)';

UPDATE notifications SET type = 'SYSTEM_ALERT'
WHERE type = 'ADMIN_MESSAGE' AND title IN ('Cảnh báo vận hành', 'Sao lưu dữ liệu thất bại');
