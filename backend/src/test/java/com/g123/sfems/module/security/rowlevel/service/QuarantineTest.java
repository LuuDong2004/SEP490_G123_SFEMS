package com.g123.sfems.module.security.rowlevel.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.g123.sfems.domain.security.role.Role;
import com.g123.sfems.domain.security.rowlevel.PolicyKind;
import com.g123.sfems.domain.security.rowlevel.RowLevelPolicy;
import com.g123.sfems.module.security.rowlevel.repo.RowLevelPolicyRepository;
import com.g123.sfems.shared.security.rowlevel.Action;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Chính sách không còn biên dịch được thì bị cách ly. Test không dùng {@code @Transactional} vì lượt nạp ghi trong giao
 * dịch {@code REQUIRES_NEW}, test rollback sẽ không thấy phần ghi đó. Dữ liệu thử được xoá bằng tay.
 */
@SpringBootTest
class QuarantineTest {

    @Autowired
    private RowLevelPolicyRepository repository;

    @Autowired
    private RowLevelPolicyCache cache;

    @Autowired
    private EntityManager entityManager;

    private Long policyId;

    @AfterEach
    void tidyUp() {
        if (policyId != null) {
            repository.deleteById(policyId);
            policyId = null;
        }
        cache.reload();
    }

    @Test
    @DisplayName("T15: a broken SCOPE is disabled with a reason, and does not stop the node")
    void aBrokenScopeIsQuarantined() {
        policyId = save(PolicyKind.SCOPE, Action.READ, """
                {"field": "nosuchfield", "op": "eq", "value": {"lit": 1}}""");

        // Node khởi động cũng gọi reload, gặp chính sách hỏng không được ném lỗi.
        cache.reload();

        RowLevelPolicy reloaded = repository.findById(policyId).orElseThrow();
        assertFalse(reloaded.isEnabled(), "a policy that will not compile must be switched off");
        assertNotNull(reloaded.getInvalidReason(), "and the reason has to be written down");
        assertTrue(reloaded.getInvalidReason().contains("nosuchfield"),
                "the reason must name what is wrong: " + reloaded.getInvalidReason());

        assertTrue(isQuarantined(policyId), "and it has to be reported as quarantined");
        // Chính sách SCOPE hỏng chỉ bị tắt, không chặn cả tài nguyên. Với DefaultScope.FULL thì tắt đi là rộng ra, lưới
        // độ phủ tô màu các ô đó để cảnh báo.
        assertFalse(cache.isBlocked("schools", Action.READ),
                "a SCOPE must not close the pair -- only a FILTER does that");
    }

    @Test
    @DisplayName("T14: a broken FILTER additionally closes its whole (resource, action)")
    void aBrokenFilterBlocksEverything() {
        policyId = save(PolicyKind.FILTER, Action.READ, """
                {"field": "nosuchfield", "op": "eq", "value": {"lit": 1}}""");

        cache.reload();

        // Chính sách FILTER là lệnh cấm, mất hiệu lực âm thầm là lộ dữ liệu nên phải chặn luôn tài nguyên.
        assertTrue(cache.isBlocked("schools", Action.READ),
                "a quarantined FILTER must close the pair it was protecting");
        assertFalse(cache.isBlocked("schools", Action.WRITE),
                "and only that pair -- it says nothing about the others");
    }

    @Test
    @DisplayName("A quarantine survives the next load, so the alert does not vanish on restart")
    void quarantineIsStillReportedAfterAReload() {
        policyId = save(PolicyKind.FILTER, Action.READ, """
                {"field": "nosuchfield", "op": "eq", "value": {"lit": 1}}""");

        cache.reload();
        assertTrue(isQuarantined(policyId));

        // Lần nạp thứ hai gặp dòng đã tắt. Bỏ qua thì cảnh báo mất đi trong khi chính sách vẫn chưa áp dụng.
        cache.reload();
        assertTrue(isQuarantined(policyId), "the quarantine must still be reported");
        assertTrue(cache.isBlocked("schools", Action.READ), "and the block must still be in force");
    }

    @Test
    @DisplayName("A policy for a resource this node does not manage is skipped, never disabled")
    void anUnknownResourceIsNotQuarantined() {
        // Khi nâng cấp lần lượt từng node, node cũ gặp chính sách của tài nguyên mà nó chưa biết.
        policyId = save(PolicyKind.SCOPE, Action.READ, """
                {"field": "id", "op": "eq", "value": {"lit": 1}}""", "not_a_managed_resource");

        cache.reload();

        RowLevelPolicy reloaded = repository.findById(policyId).orElseThrow();
        // Không được tắt dòng này, vì tắt ở đây là tắt với mọi node, kể cả node hiểu được nó.
        assertTrue(reloaded.isEnabled(), "an unknown resource must not disable the policy");
        assertNull(reloaded.getInvalidReason(), "and must not be recorded as broken");
        assertFalse(isQuarantined(policyId), "nor reported as quarantined");
    }

    /** Chỉ xét đúng chính sách này, không đếm tổng, vì CSDL dùng chung có thể còn chính sách khác bị cách ly. */
    private boolean isQuarantined(Long id) {
        return cache.quarantined().stream()
                .anyMatch(policy -> policy.policyId().equals(id));
    }

    private Long save(PolicyKind kind, Action action, String scope) {
        return save(kind, action, scope, "schools");
    }

    private Long save(PolicyKind kind, Action action, String scope, String resource) {
        Role admin = entityManager
                .createQuery("select r from Role r where r.code = 'ADMIN'", Role.class)
                .getSingleResult();

        RowLevelPolicy policy = new RowLevelPolicy(
                kind,
                kind == PolicyKind.SCOPE ? admin : null,
                resource,
                action.code(),
                "Broken on purpose",
                scope);
        return repository.save(policy).getId();
    }
}
