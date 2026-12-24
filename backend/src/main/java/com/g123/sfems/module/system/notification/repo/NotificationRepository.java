package com.g123.sfems.module.system.notification.repo;

import com.g123.sfems.domain.system.notification.Notification;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy vấn thông báo của người dùng. */
public interface NotificationRepository
        extends JpaRepository<Notification, Long>, JpaSpecificationExecutor<Notification> {

    long countByRecipientIdAndReadAtIsNull(Long recipientId);

    /** Các thông báo mới nhất cho chuông. */
    List<Notification> findTop20ByRecipientIdOrderByCreatedAtDescIdDesc(Long recipientId);

    /**
     * Đánh dấu đã đọc mọi thông báo chưa đọc bằng một câu lệnh. Câu này không đi qua bộ đệm JPA, thực thể đã nạp trước đó trong cùng
     * giao dịch không còn đúng.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Notification n set n.readAt = :when where n.recipient.id = :recipientId and n.readAt is null")
    int markAllRead(@Param("recipientId") Long recipientId, @Param("when") Instant when);
}
