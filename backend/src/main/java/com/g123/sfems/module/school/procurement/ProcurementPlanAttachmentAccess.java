package com.g123.sfems.module.school.procurement;

import com.g123.sfems.shared.data.RecordAccess;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Quyền đọc, ghi tệp đính kèm của kế hoạch mua sắm. Tài khoản trường không xem được, kế hoạch đã trình thì không sửa
 * tệp.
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
