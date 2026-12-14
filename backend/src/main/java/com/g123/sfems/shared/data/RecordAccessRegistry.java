package com.g123.sfems.shared.data;

import com.g123.sfems.shared.exception.ResourceNotFoundException;
import com.g123.sfems.shared.security.CurrentUser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Tra {@link RecordAccess} theo tên resource và kiểm cả hai tầng: mã quyền {@code <resource>:read|write} rồi phạm vi
 * dữ liệu của bản ghi. Resource không có bean thì từ chối như không tồn tại.
 */
@Component
public class RecordAccessRegistry {

    private final Map<String, RecordAccess> byResource = new HashMap<>();

    public RecordAccessRegistry(List<RecordAccess> accesses) {
        for (RecordAccess access : accesses) {
            if (byResource.put(access.resource(), access) != null) {
                throw new IllegalStateException("Hai RecordAccess cho cùng tài nguyên " + access.resource());
            }
        }
    }

    public void checkReadable(String resource, Long id) {
        RecordAccess access = access(resource, id);
        requireAuthority(access.permission() + ":read");
        access.checkReadable(id);
    }

    public void checkWritable(String resource, Long id) {
        RecordAccess access = access(resource, id);
        requireAuthority(access.permission() + ":write");
        access.checkWritable(id);
    }

    /** Như {@link #checkWritable}, rồi kiểm bản ghi có cho thêm / xoá tệp không. */
    public void checkAttachmentsEditable(String resource, Long id) {
        RecordAccess access = access(resource, id);
        requireAuthority(access.permission() + ":write");
        access.checkAttachmentsEditable(id);
    }

    /** Quy định riêng về tệp của resource (đuôi, dung lượng). Gọi sau {@link #checkWritable}. */
    public RecordAccess rulesOf(String resource) {
        return access(resource, null);
    }

    private RecordAccess access(String resource, Long id) {
        RecordAccess access = byResource.get(resource);
        if (access == null) {
            throw new ResourceNotFoundException(resource, id);
        }
        return access;
    }

    private static void requireAuthority(String code) {
        if (!CurrentUser.has(code)) {
            throw new AccessDeniedException(code);
        }
    }
}
