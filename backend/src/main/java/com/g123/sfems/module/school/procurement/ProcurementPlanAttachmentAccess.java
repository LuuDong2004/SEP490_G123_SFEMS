package com.g123.sfems.module.school.procurement;

import com.g123.sfems.shared.data.RecordAccess;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Tệp đính kèm của kế hoạch mua sắm ({@code resource = procurement_plans}) — tờ trình, dự toán, báo giá của Sở. Chỉ tài
 * khoản Sở xem; ai sửa được kế hoạch nháp thì thêm / xoá tệp được, đã trình thì khoá.
 */
@Component
public class ProcurementPlanAttachmentAccess implements RecordAccess {

    private final ProcurementPlanService service;

    public ProcurementPlanAttachmentAccess(ProcurementPlanService service) {
        this.service = service;
    }

    @Override
    public String resource() {
        return "procurement_plans";
    }

    @Override
    public Set<String> allowedExtensions() {
        return Set.of("pdf", "doc", "docx", "xls", "xlsx", "png", "jpg", "jpeg");
    }

    @Override
    public void checkReadable(Long id) {
        service.requireFilesReadable(id);
    }

    @Override
    public void checkWritable(Long id) {
        service.getWritable(id);
    }
}
