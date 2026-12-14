package com.g123.sfems.module.security.auth.api.dto;

import com.g123.sfems.module.security.auth.service.AuthorityCache;
import java.util.List;

/**
 * Quyền của tài khoản đang đăng nhập. {@code GET /auth/permissions} và kênh WebSocket trả cùng một dạng.
 *
 * @param roles           mã vai, chỉ để hiển thị, không dùng để phân quyền
 * @param permissions     mã quyền gộp từ mọi vai, đã bỏ trùng và sắp xếp
 * @param version         cùng giá trị với header {@code X-Auth-Version}. Thiếu nó thì sau khi nhận qua WebSocket,
 *                        giao diện lại tưởng quyền vừa đổi và gọi đọc lại
 * @param scopedResources các resource mà tài khoản chỉ thấy một phần dòng, để màn danh sách trống nói rõ là do phạm vi
 * @param schoolId        trường của tài khoản, hoặc null. Giao diện chọn màn của trường hay màn quản lý theo ô này
 * @param managingBodyId  cơ quan quản lý của tài khoản, hoặc null
 * @param campusId        cơ sở mà tài khoản trường bị giới hạn, null là cả trường. Có giá trị thì giao diện ẩn lọc Cơ sở
 */
public record AuthoritiesResponse(
        List<String> roles,
        List<String> permissions,
        String version,
        List<String> scopedResources,
        Long schoolId,
        Long managingBodyId,
        Long campusId) {

    public static AuthoritiesResponse from(AuthorityCache.Entry entry, List<String> scopedResources) {
        return new AuthoritiesResponse(
                entry.roles(), entry.permissions(), entry.version(), scopedResources,
                entry.schoolId(), entry.managingBodyId(), entry.campusId());
    }
}
