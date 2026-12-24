package com.g123.sfems.module.security.permission.service;

import com.g123.sfems.domain.security.permission.Permission;
import com.g123.sfems.domain.security.user.UserType;
import com.g123.sfems.shared.web.portal.Portal;
import com.g123.sfems.shared.web.portal.PortalRoutes;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Vai loại nào được mang quyền nào, dùng chung cho màn Vai trò, {@code RoleService} và test.
 *
 * <p>Vai chỉ mang được quyền mà cổng của loại tài khoản đó mở ({@link PortalRoutes}). Vì vậy vai quản trị chỉ xem và xuất
 * được dữ liệu nghiệp vụ. CSDL giữ cùng luật cho vai quản trị bằng trigger {@code role_permission_fits}.
 */
public final class PermissionGrants {

    private static final Set<String> READ_ACTIONS = Set.of("read", "export");

    /** Mã quyền có tên khác đoạn đường dẫn API của nó. */
    private static final Map<String, String> SEGMENT = Map.of("staff_accounts", "staff");

    /** Chốt năm học là việc của lãnh đạo trường. Cổng quản trị và Sở cũng mở hồ sơ năm học nên phải chặn riêng ở đây. */
    private static final Set<String> SCHOOL_ONLY = Set.of("school_year_profiles:confirm");

    /**
     * Phiếu mà một vai không được vừa lập vừa duyệt. Kế hoạch mua sắm không nằm trong luật này: lãnh đạo Sở được vừa lập vừa
     * duyệt kế hoạch.
     */
    private static final Map<String, String> VOUCHERS = Map.of(
            "equipment_intakes", "Phiếu ghi tăng",
            "inventory_sessions", "Phiếu kiểm kê",
            "purchase_proposals", "Đề xuất mua sắm");

    private PermissionGrants() {
    }

    public static boolean grantable(Permission permission, UserType roleType) {
        if (!permission.getScope().fits(roleType)) {
            return false;
        }
        String code = permission.getCode();
        if (SCHOOL_ONLY.contains(code)) {
            return roleType == UserType.SCHOOL;
        }
        String resource = resource(code);
        PortalRoutes.Rule rule = PortalRoutes.rule(SEGMENT.getOrDefault(resource, resource));
        if (rule == null) {
            return true;
        }
        Set<Portal> open = READ_ACTIONS.contains(action(code)) ? rule.read() : rule.write();
        return Arrays.stream(Portal.values()).anyMatch(p -> p.userType() == roleType && open.contains(p));
    }

    /** Tên các loại phiếu mà bộ quyền này vừa lập vừa duyệt. Rỗng là hợp lệ. */
    public static List<String> selfApproving(Set<String> codes) {
        return VOUCHERS.entrySet().stream()
                .filter(v -> codes.contains(v.getKey() + ":write") && codes.contains(v.getKey() + ":approve"))
                .map(Map.Entry::getValue)
                .sorted()
                .toList();
    }

    private static String resource(String code) {
        return code.substring(0, code.indexOf(':'));
    }

    private static String action(String code) {
        return code.substring(code.indexOf(':') + 1);
    }
}
