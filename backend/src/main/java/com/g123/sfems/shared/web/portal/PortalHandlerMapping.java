package com.g123.sfems.shared.web.portal;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Đăng ký thêm mỗi endpoint {@code /api/<x>/...} dưới các cổng mà {@link PortalRoutes} cho phép, ví dụ
 * {@code /api/school/<x>/...}, dùng chung một hàm controller. GET / HEAD theo cổng đọc, phương thức khác theo cổng ghi.
 * {@code legacyApi = true} thì giữ cả đường dẫn cũ không có tiền tố cổng.
 */
public class PortalHandlerMapping extends RequestMappingHandlerMapping {

    private final boolean legacyApi;
    /** Các đoạn đường dẫn chưa khai cổng, {@code PortalRoutesTest} yêu cầu phải rỗng. */
    private final Set<String> unclassified = new TreeSet<>();

    public PortalHandlerMapping(boolean legacyApi) {
        this.legacyApi = legacyApi;
    }

    @Override
    protected RequestMappingInfo getMappingForMethod(Method method, Class<?> handlerType) {
        RequestMappingInfo info = super.getMappingForMethod(method, handlerType);
        if (info == null || info.getPathPatternsCondition() == null) {
            return info;
        }
        Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
        boolean read = !methods.isEmpty() && methods.stream().allMatch(m -> m == RequestMethod.GET || m == RequestMethod.HEAD);
        List<String> paths = new ArrayList<>();
        boolean changed = false;
        for (String pattern : info.getPathPatternsCondition().getPatternValues()) {
            String segment = segment(pattern);
            if (segment == null || PortalRoutes.UNGATED.contains(segment)) {
                paths.add(pattern);
                continue;
            }
            PortalRoutes.Rule rule = PortalRoutes.rule(segment);
            if (rule == null) {
                unclassified.add(segment);
                paths.add(pattern);
                continue;
            }
            if (legacyApi) {
                paths.add(pattern);
            }
            Set<Portal> portals = EnumSet.noneOf(Portal.class);
            portals.addAll(read ? rule.read() : rule.write());
            if (!read) {
                portals.addAll(PortalRoutes.extraWrite(pattern));
            }
            for (Portal portal : portals) {
                paths.add("/api/" + portal.prefix() + pattern.substring("/api".length()));
            }
            changed = true;
        }
        if (!changed) {
            return info;
        }
        if (paths.isEmpty()) {
            // Không cổng nào được dùng phương thức này và đường dẫn cũ đã tắt.
            return null;
        }
        return info.mutate().paths(new LinkedHashSet<>(paths).toArray(String[]::new)).build();
    }

    /**
     * Quản trị viên ghi dữ liệu nghiệp vụ thì báo 403 thay cho 404 / 405, vì cổng Admin không đăng ký đường ghi này.
     */
    @Override
    protected HandlerMethod handleNoMatch(Set<RequestMappingInfo> infos, String lookupPath, HttpServletRequest request)
            throws ServletException {
        if (adminWriteOfBusinessData(request.getMethod(), lookupPath)) {
            throw new AccessDeniedException("Cổng Admin chỉ xem dữ liệu nghiệp vụ");
        }
        return super.handleNoMatch(infos, lookupPath, request);
    }

    /** Ghi qua cổng Admin vào resource mà chỉ cổng khác được ghi. */
    static boolean adminWriteOfBusinessData(String method, String lookupPath) {
        String adminRoot = "/api/" + Portal.ADMIN.prefix();
        if (method == null || "GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method)
                || !lookupPath.startsWith(adminRoot + "/")) {
            return false;
        }
        String segment = segment("/api" + lookupPath.substring(adminRoot.length()));
        PortalRoutes.Rule rule = segment == null ? null : PortalRoutes.rule(segment);
        return rule != null && !rule.write().isEmpty() && !rule.write().contains(Portal.ADMIN);
    }

    /** {@code /api/equipment/{id}} → {@code equipment}, ngoài {@code /api/} thì {@code null}. */
    static String segment(String pattern) {
        if (!pattern.startsWith("/api/")) {
            return null;
        }
        String rest = pattern.substring("/api/".length());
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }

    public Set<String> unclassified() {
        return Set.copyOf(unclassified);
    }
}
