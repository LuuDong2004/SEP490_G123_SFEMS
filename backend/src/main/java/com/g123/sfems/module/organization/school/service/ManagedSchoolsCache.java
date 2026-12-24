package com.g123.sfems.module.organization.school.service;

import com.g123.sfems.shared.messaging.PostgresEventBus;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Cache trong bộ nhớ: cơ quan quản lý → các trường nó quản lý, kèm loại của từng cơ quan. Phải cache vì khoá
 * {@code user.managedSchoolIds} được tính ở mọi danh sách.
 * Làm mới khi transaction đổi cơ quan đã commit, khi node khác báo qua {@link PostgresEventBus}, và sau 60 giây để
 * bắt được trường hợp sửa thẳng trong database.
 */
@Component
public class ManagedSchoolsCache {

    private static final Duration TTL = Duration.ofSeconds(60);

    /** Loại tin của cache này trên {@link PostgresEventBus}. */
    static final String KIND = "managed-schools";

    private record Snapshot(Map<Long, Set<Long>> byBody, Map<Long, Long> bodyBySchool, Set<Long> cityBodies,
                            Instant loadedAt) {
        boolean isExpired() {
            return loadedAt.plus(TTL).isBefore(Instant.now());
        }
    }

    private final JdbcTemplate jdbc;
    private final PostgresEventBus bus;
    private volatile Snapshot snapshot;

    public ManagedSchoolsCache(JdbcTemplate jdbc, PostgresEventBus bus) {
        this.jdbc = jdbc;
        this.bus = bus;
    }

    /** Các trường do cơ quan này quản lý, rỗng khi {@code managingBodyId} trống. */
    public Set<Long> schoolsOf(Long managingBodyId) {
        if (managingBodyId == null) {
            return Set.of();
        }
        return current().byBody().getOrDefault(managingBodyId, Set.of());
    }

    /** Cơ quan quản lý của một trường, {@code null} nếu chưa gán. */
    public Long bodyOf(Long schoolId) {
        return schoolId == null ? null : current().bodyBySchool().get(schoolId);
    }

    /** Cơ quan này có phải Sở không. Sở thấy mọi trường. */
    public boolean isCityBody(Long bodyId) {
        return bodyId != null && current().cityBodies().contains(bodyId);
    }

    /**
     * Xoá cache sau khi transaction hiện tại commit và báo các node khác. Xoá trước commit thì sẽ nạp lại dữ liệu cũ.
     */
    public void invalidateAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidateAndBroadcast();
                }
            });
        } else {
            invalidateAndBroadcast();
        }
    }

    private void invalidateAndBroadcast() {
        snapshot = null;
        bus.publish(KIND, "all");
    }

    /** Node khác vừa đổi dữ liệu thì xoá cache, lần đọc sau nạp lại. */
    @EventListener
    public void onRemote(PostgresEventBus.RemoteEvent remote) {
        if (KIND.equals(remote.kind())) {
            snapshot = null;
        }
    }

    private Snapshot current() {
        Snapshot now = snapshot;
        if (now == null || now.isExpired()) {
            now = reloadIfStale();
        }
        return now;
    }

    private synchronized Snapshot reloadIfStale() {
        Snapshot now = snapshot;
        if (now == null || now.isExpired()) {
            now = load();
            snapshot = now;
        }
        return now;
    }

    private Snapshot load() {
        Map<Long, Set<Long>> byBody = new HashMap<>();
        Map<Long, Long> bodyBySchool = new HashMap<>();
        jdbc.query("SELECT department_of_education_id, id FROM schools WHERE department_of_education_id IS NOT NULL",
                rs -> {
                    byBody.computeIfAbsent(rs.getLong(1), key -> new HashSet<>()).add(rs.getLong(2));
                    bodyBySchool.put(rs.getLong(2), rs.getLong(1));
                });
        Set<Long> cityBodies = new HashSet<>(
                jdbc.queryForList("SELECT id FROM departments_of_education WHERE type = 'SO'", Long.class));
        Map<Long, Set<Long>> frozen = new HashMap<>();
        byBody.forEach((body, schools) -> frozen.put(body, Set.copyOf(schools)));
        return new Snapshot(Map.copyOf(frozen), Map.copyOf(bodyBySchool), Set.copyOf(cityBodies), Instant.now());
    }
}
