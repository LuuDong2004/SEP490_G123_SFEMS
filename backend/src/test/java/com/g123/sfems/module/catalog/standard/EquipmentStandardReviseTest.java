package com.g123.sfems.module.catalog.standard;

import static org.assertj.core.api.Assertions.assertThat;

import com.g123.sfems.domain.catalog.standard.EquipmentStandard;
import com.g123.sfems.domain.catalog.standard.RevisionKind;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

/** Lập bộ mới từ bộ đang áp dụng phải giữ đủ điều chỉnh cho phép và việc ngừng áp dụng của từng dòng. */
@SpringBootTest
@Transactional
class EquipmentStandardReviseTest {

    private static final String ADJUST = "SELECT adjust_kind, adjust_quantity, adjust_basis, adjust_basis_size,"
            + " adjust_condition, adjust_substitute_catalog_id, adjust_substitute_text, adjust_substitute_required,"
            + " adjust_group, adjust_group_pick, adjust_basis_text FROM equipment_norms WHERE id = ?";

    @Autowired
    EquipmentStandardService standards;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;

    long source;
    List<Long> norms;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("t", "t",
                "equipment_standards:read", "equipment_standards:write", "equipment_norms:read"));
        List<Long> active = jdbc.queryForList("SELECT id FROM equipment_standards s WHERE status = 'ACTIVE'"
                + " AND NOT EXISTS (SELECT 1 FROM equipment_standards d WHERE d.previous_standard_id = s.id"
                + " AND d.status = 'DRAFT') ORDER BY id LIMIT 1", Long.class);
        Assumptions.assumeTrue(!active.isEmpty(), "Thiếu bộ đang áp dụng chưa có bản nháp");
        source = active.get(0);
        norms = jdbc.queryForList("SELECT id FROM equipment_norms WHERE standard_id = ? AND effective_to IS NULL"
                + " ORDER BY id LIMIT 4", Long.class, source);
        Assumptions.assumeTrue(norms.size() == 4, "Bộ đang áp dụng có ít hơn bốn dòng");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void newSetKeepsTheAllowedAdjustmentOfEachRow() {
        Long other = jdbc.queryForObject("SELECT id FROM equipment_catalogs ORDER BY id LIMIT 1", Long.class);
        jdbc.update("UPDATE equipment_norms SET adjust_kind = 'REDUCE', adjust_quantity = 1, adjust_basis = 'PER_STUDENT',"
                + " adjust_basis_size = 2, adjust_condition = 'Nơi chưa có điều kiện', adjust_basis_text = 'Giảm'"
                + " WHERE id = ?", norms.get(0));
        jdbc.update("UPDATE equipment_norms SET adjust_kind = 'SUBSTITUTE', adjust_substitute_catalog_id = ?,"
                + " adjust_substitute_text = 'Phần mềm mô phỏng', adjust_substitute_required = TRUE,"
                + " adjust_basis_text = 'Thay' WHERE id = ?", other, norms.get(1));
        jdbc.update("UPDATE equipment_norms SET adjust_kind = 'CHOOSE_IN_GROUP', adjust_group = 'Nhóm thử',"
                + " adjust_group_pick = 1, adjust_basis_text = 'Chọn' WHERE id = ?", norms.get(2));
        jdbc.update("UPDATE equipment_norms SET adjust_kind = 'SHARED', adjust_basis_text = 'Dùng chung' WHERE id = ?",
                norms.get(3));
        jdbc.update("INSERT INTO equipment_norm_adjust_shared (norm_id, catalog_id) VALUES (?, ?)", norms.get(3), other);

        long draft = revise();

        for (Long id : norms) {
            assertThat(jdbc.queryForMap(ADJUST, copyOf(id, draft))).isEqualTo(jdbc.queryForMap(ADJUST, id));
        }
        assertThat(jdbc.queryForList("SELECT catalog_id FROM equipment_norm_adjust_shared WHERE norm_id = ?", Long.class,
                copyOf(norms.get(3), draft))).containsExactly(other);
    }

    @Test
    void rowAlreadyStoppedFromALaterYearStaysStoppedInTheNewSet() {
        LocalDate stop = LocalDate.now().plusMonths(6);
        Long document = jdbc.queryForObject("SELECT id FROM equipment_standard_documents WHERE standard_id = ?"
                + " AND document_no IS NOT NULL ORDER BY id LIMIT 1", Long.class, source);
        jdbc.update("UPDATE equipment_norms SET effective_to = ?, end_document_id = ? WHERE id = ?", stop, document,
                norms.get(0));

        long draft = revise();

        Map<String, Object> copy = jdbc.queryForMap("SELECT n.effective_to, d.standard_id, d.document_no"
                + " FROM equipment_norms n LEFT JOIN equipment_standard_documents d ON d.id = n.end_document_id"
                + " WHERE n.id = ?", copyOf(norms.get(0), draft));
        assertThat(copy.get("effective_to")).hasToString(stop.toString());
        // Văn bản căn cứ của lần ngừng trỏ sang bản chép trong bộ mới.
        assertThat(((Number) copy.get("standard_id")).longValue()).isEqualTo(draft);
        assertThat(copy.get("document_no")).isEqualTo(jdbc.queryForObject(
                "SELECT document_no FROM equipment_standard_documents WHERE id = ?", String.class, document));
        assertThat(jdbc.queryForObject("SELECT effective_to FROM equipment_norms WHERE id = ?", LocalDate.class,
                copyOf(norms.get(1), draft))).isNull();
    }

    private long revise() {
        EquipmentStandard draft = standards.revise(source, new StandardReviseRequest(null, RevisionKind.AMENDMENT,
                new StandardReviseRequest.Document("99/2026/TT-THU", "Văn bản thử", null, LocalDate.now().minusDays(2),
                        LocalDate.now().minusDays(1), null), null, null));
        em.flush();
        return draft.getId();
    }

    private long copyOf(long norm, long draft) {
        return jdbc.queryForObject("SELECT c.id FROM equipment_norms c JOIN equipment_norms n ON n.code = c.code"
                + " AND n.effective_from = c.effective_from WHERE n.id = ? AND c.standard_id = ?", Long.class, norm, draft);
    }
}
