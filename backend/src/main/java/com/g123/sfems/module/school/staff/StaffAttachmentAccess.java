package com.g123.sfems.module.school.staff;

import com.g123.sfems.shared.data.RecordAccess;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Quyền đọc, ghi ảnh đại diện của cán bộ, theo quyền trên hồ sơ cán bộ. Chỉ nhận ảnh JPG, PNG, WebP tối đa 2 MB. */
@Component
public class StaffAttachmentAccess implements RecordAccess {

    static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    static final long MAX_BYTES = 2L * 1024 * 1024;

    private final StaffService staff;

    public StaffAttachmentAccess(StaffService staff) {
        this.staff = staff;
    }

    @Override
    public String resource() {
        return "staff";
    }

    @Override
    public Set<String> allowedExtensions() {
        return IMAGE_EXTENSIONS;
    }

    @Override
    public long maxBytes() {
        return MAX_BYTES;
    }

    @Override
    public void checkReadable(Long id) {
        staff.get(id);
    }

    @Override
    public void checkWritable(Long id) {
        staff.getWritable(id);
    }
}
