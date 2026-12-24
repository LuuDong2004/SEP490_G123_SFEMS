package com.g123.sfems.module.system.datachange;

import com.g123.sfems.domain.system.datachange.DataChange;
import com.g123.sfems.shared.security.ActorNames;
import com.g123.sfems.shared.security.CurrentUser;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lịch sử thay đổi của một bản ghi, cho tab "Lịch sử" trong hồ sơ. Không tự kiểm quyền, nơi gọi phải kiểm người dùng xem được
 * bản ghi trước.
 */
@Service
public class DataChangeService {

    /** Số dòng tối đa trả về cho một hồ sơ. */
    private static final int LIMIT = 200;

    private static final int MAX = 1000;

    private final DataChangeRepository repository;
    private final JdbcTemplate jdbc;
    private final ActorNames actors;

    public DataChangeService(DataChangeRepository repository, JdbcTemplate jdbc, ActorNames actors) {
        this.repository = repository;
        this.jdbc = jdbc;
        this.actors = actors;
    }

    /**
     * Ghi tay một dòng cho thay đổi mà {@code DataChangeRecorder} không thấy, ví dụ danh sách thiết bị dùng chung của danh mục tối
     * thiểu. Giá trị không đổi thì không ghi.
     */
    @Transactional
    public void record(String resource, Long recordId, String recordLabel, String field, String oldValue,
            String newValue) {
        if (Objects.equals(oldValue, newValue)) {
            return;
        }
        Long actorId = CurrentUser.id().orElse(null);
        jdbc.update("INSERT INTO data_changes (created_at, actor_id, actor_name, resource, record_id, record_label,"
                        + " field, old_value, new_value) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                Timestamp.from(Instant.now()), actorId, cut(actorId == null ? "Hệ thống" : actors.current(), 150),
                resource, recordId, cut(recordLabel, 255), field, cut(oldValue, MAX), cut(newValue, MAX));
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    @Transactional(readOnly = true)
    public List<DataChangeResponse> ofRecord(String resource, Long recordId) {
        Specification<DataChange> spec = (root, q, cb) -> cb.and(
                cb.equal(root.get("resource"), resource), cb.equal(root.get("recordId"), recordId));
        return repository.findAll(spec, PageRequest.of(0, LIMIT,
                        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))))
                .getContent().stream().map(DataChangeResponse::from).toList();
    }
}
