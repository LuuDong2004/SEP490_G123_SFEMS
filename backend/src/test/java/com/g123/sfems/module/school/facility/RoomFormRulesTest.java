package com.g123.sfems.module.school.facility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.g123.sfems.module.catalog.roomtype.RoomTypeService;
import com.g123.sfems.module.catalog.subject.SubjectService;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.organization.school.service.VisibleSchools;
import com.g123.sfems.module.school.staff.StaffService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Mã phòng khoá sau khi tạo theo đặc tả màn phòng. */
class RoomFormRulesTest {

    private final RoomTypeService roomTypes = mock(RoomTypeService.class);
    private final BuildingService buildings = mock(BuildingService.class);
    private RoomService service;

    @BeforeEach
    void setUp() {
        service = new RoomService(mock(RoomRepository.class), mock(RowLevelSecurity.class), mock(SchoolService.class),
                mock(RowLevelPrincipalResolver.class), mock(CampusService.class), buildings, roomTypes,
                mock(StaffService.class), mock(SubjectService.class), mock(VisibleSchools.class),
                mock(FacilityTodoService.class));
    }

    @Test
    void codeIsLockedAfterCreate() {
        assertThat(service.codeLocked()).isTrue();
    }
}
