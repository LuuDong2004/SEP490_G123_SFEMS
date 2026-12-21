package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.DefaultScope;
import java.util.List;

/**
 * Mọi chính sách áp cho một resource và một thao tác, đã gom lại.
 *
 * <pre>
 *   THẤY ĐƯỢC = (OR các SCOPE của những vai đang giữ) AND (AND mọi FILTER của resource)
 * </pre>
 *
 * <p>Không vai nào có SCOPE thì dùng {@link DefaultScope}. Không có thứ tự ưu tiên giữa các chính sách.
 *
 * @param blocked true khi có FILTER hỏng, khi đó chặn hết và không xét phần còn lại
 */
public record EffectiveScope(
        String resource,
        DefaultScope defaultScope,
        List<Contribution> scopes,
        List<Contribution> filters,
        boolean blocked) {

    public EffectiveScope {
        scopes = List.copyOf(scopes);
        filters = List.copyOf(filters);
    }

    /**
     * Một chính sách đang áp, từ CSDL hoặc từ mã nguồn.
     *
     * @param source     nơi khai: {@code runtime#11} hoặc {@code code:<tên>}
     * @param role       vai của {@code SCOPE}, null với {@code FILTER}
     * @param plan       điều kiện đọc đã biên dịch, chỉ có ở chính sách trong CSDL
     * @param checkPlan  điều kiện sau khi ghi, bằng {@code plan} nếu không khai riêng
     * @param designTime cặp điều kiện viết tay của chính sách trong mã nguồn
     */
    public record Contribution(
            String source,
            String role,
            String name,
            ScopePlan plan,
            ScopePlan checkPlan,
            DesignTime designTime) {

        public boolean isRuntime() {
            return plan != null;
        }

        /** Điều kiện đọc ở dạng dễ đọc, cho {@code /explain}. */
        public String describe() {
            return plan != null ? plan.describe() : name;
        }

        /** Điều kiện sau khi ghi ở dạng dễ đọc. */
        public String describeCheck() {
            return checkPlan != null ? checkPlan.describe() : name;
        }

        /** Hai điều kiện có khác nhau không. */
        public boolean hasDistinctCheck() {
            return plan != null && checkPlan != null && !plan.describe().equals(checkPlan.describe());
        }
    }

    /**
     * Hai nửa của chính sách khai trong mã nguồn: lọc bằng SQL và kiểm trong bộ nhớ. Đây là code Java tuỳ ý nên không suy được
     * nửa này từ nửa kia, người viết phải giữ hai nửa khớp nhau.
     */
    public record DesignTime(
            org.springframework.data.jpa.domain.Specification<Object> using,
            com.g123.sfems.shared.security.rowlevel.TriPredicate<Object> check) {
    }
}
