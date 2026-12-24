package com.g123.sfems.module.school.inventory;

import com.g123.sfems.shared.data.RecordAccess;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Quyền đọc, ghi tệp đính kèm của đợt kiểm kê. Trường thấy đợt thì tải được, chỉ cơ quan lập đợt thêm và xoá được. */
@Component
public class InventoryCampaignAttachmentAccess implements RecordAccess {

    private final InventoryCampaignService service;

    public InventoryCampaignAttachmentAccess(InventoryCampaignService service) {
        this.service = service;
    }

    @Override
    public String resource() {
        return "inventory_campaigns";
    }

    @Override
    public Set<String> allowedExtensions() {
        return Set.of("pdf", "doc", "docx", "xls", "xlsx", "png", "jpg", "jpeg");
    }

    @Override
    public void checkReadable(Long id) {
        service.get(id);
    }

    @Override
    public void checkWritable(Long id) {
        service.getWritable(id);
    }
}
