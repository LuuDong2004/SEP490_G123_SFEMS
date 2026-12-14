package com.g123.sfems.module.school.staff;

import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.module.catalog.base.CatalogController;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.module.system.datachange.DataChangeResponse;
import com.g123.sfems.module.system.datachange.DataChangeService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API cán bộ, giáo viên {@code /api/staff}. */
@RestController
@RequestMapping("/api/staff")
public class StaffController extends CatalogController<Staff, StaffRequest, StaffPatchRequest> {

    private final StaffService staff;
    private final DataChangeService changes;

    public StaffController(StaffService service, RowLevelSecurity rowLevel, DataChangeService changes) {
        super(service, rowLevel);
        this.staff = service;
        this.changes = changes;
    }

    /** Lịch sử sửa hồ sơ của một cán bộ, mới nhất trước. Ngoài phạm vi đọc thì báo 404. */
    @GetMapping("/{id}/history")
    @PreAuthorize("hasAuthority('staff:read')")
    public List<DataChangeResponse> history(@PathVariable Long id) {
        staff.get(id);
        return changes.ofRecord("staff", id);
    }

    @Override
    protected String resource() {
        return "staff";
    }

    @Override
    protected Object respond(Staff item, RowLevelSecurity rowLevel) {
        return StaffResponse.from(item, rowLevel);
    }
}
