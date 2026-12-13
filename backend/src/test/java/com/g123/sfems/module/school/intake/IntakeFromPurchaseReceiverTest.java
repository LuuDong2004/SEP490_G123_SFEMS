package com.g123.sfems.module.school.intake;

import static com.g123.sfems.module.school.intake.IntakeFixture.OFFICER;
import static com.g123.sfems.module.school.intake.IntakeFixture.OFFICER_ID;
import static com.g123.sfems.module.school.intake.IntakeFixture.PROJECTOR;
import static com.g123.sfems.module.school.intake.IntakeFixture.PROJECTOR_NAME;
import static com.g123.sfems.module.school.intake.IntakeFixture.SCHOOL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.enums.FundingSource;
import com.g123.sfems.domain.catalog.enums.StaffPosition;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.module.school.intake.EquipmentIntakeService.PurchasedItem;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * D-006 (NC-07, PN-01 bước 6): phiếu ghi tăng nháp lập từ đề xuất / kế hoạch mua sắm phải điền sẵn Người nhận là cán bộ
 * đang lập, như phiếu lập tay — không để trống.
 */
class IntakeFromPurchaseReceiverTest {

    IntakeFixture f;
    TypedQuery<Staff> staffQuery;
    TypedQuery<String> accountQuery;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        f = new IntakeFixture();
        f.officerOfSchool1();
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject(String.valueOf(OFFICER_ID))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        staffQuery = mock(TypedQuery.class, RETURNS_SELF);
        accountQuery = mock(TypedQuery.class, RETURNS_SELF);
        when(f.entityManager.createQuery(contains("from Staff"), eq(Staff.class))).thenReturn(staffQuery);
        when(f.entityManager.createQuery(contains("from User"), eq(String.class))).thenReturn(accountQuery);
        when(f.forms.header(anyString(), any(), any(), any())).thenReturn("{}");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void receiverIsStaffProfileOfCurrentUser() {
        Staff me = new Staff();
        me.setName(OFFICER);
        me.setPosition(StaffPosition.CAN_BO_THIET_BI);
        when(staffQuery.getResultList()).thenReturn(List.of(me));

        Map<String, Object> details = create();
        assertThat(details).containsEntry("receiverName", OFFICER).containsEntry("receiverPosition", "Cán bộ thiết bị");
    }

    @Test
    void noStaffProfileFallsBackToAccountName() {
        when(staffQuery.getResultList()).thenReturn(List.of());
        when(accountQuery.getResultList()).thenReturn(List.of("Trần Thị Nhận"));

        Map<String, Object> details = create();
        assertThat(details).containsEntry("receiverName", "Trần Thị Nhận").containsEntry("receiverPosition", "Chưa xác định");
    }

    /** Tên tài khoản không qua luật họ tên (có chữ số) thì để trống, như form — không điền thứ mà chính form chặn. */
    @Test
    void accountNameFailingPersonRuleIsLeftEmpty() {
        when(staffQuery.getResultList()).thenReturn(List.of());
        when(accountQuery.getResultList()).thenReturn(List.of("Lưu Văn Test 2"));

        Map<String, Object> details = create();
        assertThat(details).doesNotContainKeys("receiverName", "receiverPosition");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> create() {
        f.service.createFromPurchase(SCHOOL, FundingSource.STATE_BUDGET,
                List.of(new PurchasedItem(PROJECTOR, PROJECTOR_NAME, 2, BigDecimal.TEN)),
                "Nhập hàng mua theo đề xuất MS-79000786-26-0001", 425L, "MS-79000786-26-0001", "Sở GD&ĐT");
        ArgumentCaptor<Map<String, Object>> details = ArgumentCaptor.forClass(Map.class);
        verify(f.forms).header(eq("equipment_intakes"), details.capture(), any(), eq(SCHOOL));
        return details.getValue();
    }
}
