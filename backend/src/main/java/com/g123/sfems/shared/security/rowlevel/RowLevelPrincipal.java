package com.g123.sfems.shared.security.rowlevel;

import java.util.Set;

/**
 * Người dùng mà chính sách phân quyền dòng được xét cho. Dựng theo từng request từ cache quyền chứ không từ access
 * token, để đổi đơn vị hoặc vai trò có hiệu lực ngay.
 *
 * @param userId         tài khoản gọi request
 * @param schoolId       trường của tài khoản, hoặc {@code null}
 * @param managingBodyId cơ quan quản lý (Sở hoặc UBND) của tài khoản, hoặc {@code null}. Chính sách so với
 * {@code schools.departmentOfEducation.id}
 * @param campusId       phạm vi cơ sở của tài khoản trường, {@code null} là cả trường. Dùng ở {@code CampusScope}
 * @param roleCodes      mã các vai trò
 * @param roleIds        id các vai trò, chính sách {@code SCOPE} gắn theo id này
 */
public record RowLevelPrincipal(
        long userId,
        Long schoolId,
        Long managingBodyId,
        Long campusId,
        Set<String> roleCodes,
        Set<Long> roleIds) {

    public RowLevelPrincipal {
        roleCodes = Set.copyOf(roleCodes);
        roleIds = Set.copyOf(roleIds);
    }

    public boolean hasRole(long roleId) {
        return roleIds.contains(roleId);
    }
}
