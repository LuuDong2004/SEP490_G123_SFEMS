package com.g123.sfems.module.organization.school.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.g123.sfems.domain.catalog.educationlevel.EducationLevel;
import com.g123.sfems.domain.organization.DepartmentOfEducation;
import com.g123.sfems.domain.organization.ManagingBodyType;
import com.g123.sfems.domain.organization.School;
import com.g123.sfems.module.catalog.educationlevel.service.EducationLevelService;
import com.g123.sfems.module.catalog.ward.WardService;
import com.g123.sfems.module.organization.departmentofeducation.service.DepartmentOfEducationService;
import com.g123.sfems.module.organization.school.api.dto.DepartmentOfEducationRef;
import com.g123.sfems.module.organization.school.api.dto.EducationLevelRef;
import com.g123.sfems.module.organization.school.api.dto.SchoolPatchRequest;
import com.g123.sfems.module.organization.school.api.dto.SchoolRequest;
import com.g123.sfems.module.organization.school.repo.SchoolRepository;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.rowlevel.Action;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;

/** Thêm, sửa trường không được bỏ trống cấp học và cơ quan quản lý, hai ô bắt buộc của màn Trường học. */
class SchoolUpdateTest {

    private final SchoolRepository repository = mock(SchoolRepository.class);
    private final DepartmentOfEducationService departments = mock(DepartmentOfEducationService.class);
    private final EducationLevelService levels = mock(EducationLevelService.class);
    private final RowLevelSecurity rowLevel = mock(RowLevelSecurity.class, RETURNS_MOCKS);
    private final SchoolService service = new SchoolService(repository, departments, levels, mock(WardService.class),
            rowLevel, mock(ManagedSchoolsCache.class), mock(org.springframework.context.ApplicationEventPublisher.class));

    private final DepartmentOfEducation so = new DepartmentOfEducation("SGD", "Sở GD&ĐT", ManagingBodyType.SO);
    private final EducationLevel thpt = new EducationLevel("THPT", "Trung học phổ thông");
    private final School school = new School(so, "TR0001", "THPT An Nghĩa");

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @BeforeEach
    void setUp() {
        service.setJdbc(jdbc);
        school.setEducationLevel(thpt);
        school.setShortCode("A1");
        when(rowLevel.byId(eq(School.class), any(Action.class), anyLong())).thenReturn(Specification.unrestricted());
        when(repository.findOne(Mockito.<Specification<School>>any())).thenReturn(Optional.of(school));
        when(repository.persist(any())).thenAnswer(inv -> inv.getArgument(0));
        when(departments.get(null)).thenThrow(new ResourceNotFoundException("DepartmentOfEducation", null));
    }

    @Test
    void educationLevelCannotBeCleared() {
        assertThatThrownBy(() -> service.update(1L, patch(null, new EducationLevelRef(null))))
                .isInstanceOf(FieldValidationException.class).hasMessage("Vui lòng chọn cấp học");
        assertThat(school.getEducationLevel()).isSameAs(thpt);
    }

    @Test
    void managingBodyCannotBeCleared() {
        assertThatThrownBy(() -> service.update(1L, patch(new DepartmentOfEducationRef(null), null)))
                .isInstanceOf(FieldValidationException.class).hasMessage("Vui lòng chọn cơ quan quản lý");
        assertThat(school.getDepartmentOfEducation()).isSameAs(so);
    }

    @Test
    void fieldsNotSentStayAsTheyAre() {
        School saved = service.update(1L, patch(null, null));
        assertThat(saved.getEducationLevel()).isSameAs(thpt);
        assertThat(saved.getDepartmentOfEducation()).isSameAs(so);
    }

    @Test
    void createRequiresManagingBody() {
        SchoolRequest request = new SchoolRequest("TR0099", "THPT Thử", null, new EducationLevelRef(1L), null, null, null,
                null, null, null, null, null);
        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(FieldValidationException.class).hasMessage("Vui lòng chọn cơ quan quản lý");
    }

    private void schoolHasEquipment(boolean has) {
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class))).thenReturn(has);
    }

    @Test
    void shortCodeLockedOnceSchoolHasEquipment() {
        schoolHasEquipment(true);
        assertThatThrownBy(() -> service.update(1L, shortCode("B2")))
                .isInstanceOf(FieldValidationException.class).hasMessage(SchoolService.SHORT_CODE_LOCKED);
        assertThat(school.getShortCode()).isEqualTo("A1");
    }

    @Test
    void sameShortCodeStillSavesWhenSchoolHasEquipment() {
        schoolHasEquipment(true);
        assertThat(service.update(1L, shortCode("a1")).getShortCode()).isEqualTo("A1");
    }

    @Test
    void shortCodeChangesWhileSchoolHasNoEquipment() {
        schoolHasEquipment(false);
        assertThat(service.update(1L, shortCode("B2")).getShortCode()).isEqualTo("B2");
    }

    private static SchoolPatchRequest patch(DepartmentOfEducationRef department, EducationLevelRef level) {
        return new SchoolPatchRequest(null, null, department, level, null, null, null, null, null, null, null, null);
    }

    private static SchoolPatchRequest shortCode(String code) {
        return new SchoolPatchRequest(null, null, null, null, code, null, null, null, null, null, null, null);
    }
}
