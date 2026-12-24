package com.g123.sfems.shared.web;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.util.MultiValueMap;

/**
 * Đọc query string do data provider {@code simple-rest} của Refine gửi lên:
 *
 * <pre>
 * GET /blog_posts?_start=0&amp;_end=10&amp;_sort=title,status&amp;_order=asc,desc
 * &amp;title_like=foo&amp;status=published&amp;category.id=3&amp;q=lorem
 * </pre>
 *
 * Với {@code getMany} là {@code ?ids[0]=1&ids[1]=2}, Spring không tự bind được dạng này vào {@code List}.
 * Tham số không bắt đầu bằng {@code _}, không phải {@code q} hay {@code ids} thì là bộ lọc: tên trường kèm hậu tố toán
 * tử. Phần phản hồi xem {@link ListResponse}.
 */
public final class ListParams {

    /** Các toán tử lọc, theo hậu tố của tham số. */
    public enum Operator {
        EQ(""),
        NE("_ne"),
        GTE("_gte"),
        LTE("_lte"),
        LIKE("_like");

        private final String suffix;

        Operator(String suffix) {
            this.suffix = suffix;
        }

        public String suffix() {
            return suffix;
        }
    }

    /** Một bộ lọc {@code field[_op]=value}. */
    public record Criterion(String field, Operator operator, String value) {}

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 1_000;

    private final MultiValueMap<String, String> raw;

    public ListParams(MultiValueMap<String, String> raw) {
        this.raw = raw;
    }

    /**
     * Đổi {@code _start}/{@code _end} thành {@link Pageable}. Chỉ sắp xếp theo các trường trong {@code sortable}, trường khác
     * bị bỏ qua vì JPA sẽ báo lỗi 500.
     */
    public Pageable pageable(Set<String> sortable, Sort fallback) {
        int start = Math.max(intParam("_start", 0), 0);
        int end = intParam("_end", start + DEFAULT_PAGE_SIZE);

        int size = Math.min(Math.max(end - start, 1), MAX_PAGE_SIZE);
        int page = start / size;

        Sort sort = sort(sortable);
        return PageRequest.of(page, size, stable(sort.isSorted() ? sort : fallback));
    }

    /** Thêm {@code id} làm khoá sắp xếp cuối để thứ tự giữa các trang ổn định. */
    static Sort stable(Sort sort) {
        if (sort.isUnsorted() || sort.getOrderFor("id") != null) {
            return sort;
        }
        return sort.and(Sort.by(Sort.Order.asc("id")));
    }

    /** Đổi {@code _sort=a,b} và {@code _order=asc,desc} thành {@link Sort}. */
    private Sort sort(Set<String> sortable) {
        String sortParam = raw.getFirst("_sort");
        if (sortParam == null || sortParam.isBlank()) {
            return Sort.unsorted();
        }

        String[] fields = sortParam.split(",");
        String orderParam = Optional.ofNullable(raw.getFirst("_order")).orElse("");
        String[] orders = orderParam.split(",");

        List<Sort.Order> orderList = new ArrayList<>();
        for (int i = 0; i < fields.length; i++) {
            String field = fields[i].trim();
            if (!sortable.contains(field)) {
                continue;
            }
            String direction = i < orders.length ? orders[i].trim() : "asc";
            orderList.add("desc".equalsIgnoreCase(direction) ? Sort.Order.desc(field) : Sort.Order.asc(field));
        }
        return orderList.isEmpty() ? Sort.unsorted() : Sort.by(orderList);
    }

    /** Mọi bộ lọc, đã tách hậu tố toán tử khỏi tên trường. */
    public List<Criterion> filters() {
        List<Criterion> criteria = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : sortedByKey().entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("_") || key.equals("q") || key.equals("ids") || key.startsWith("ids[")) {
                continue;
            }
            String value = entry.getValue().isEmpty() ? null : entry.getValue().getFirst();
            if (value == null || value.isBlank()) {
                continue;
            }

            Operator operator = Operator.EQ;
            String field = key;
            for (Operator candidate : Operator.values()) {
                if (!candidate.suffix().isEmpty() && key.endsWith(candidate.suffix())) {
                    operator = candidate;
                    field = key.substring(0, key.length() - candidate.suffix().length());
                    break;
                }
            }
            criteria.add(new Criterion(field, operator, value));
        }
        return criteria;
    }

    /** Từ khoá của ô tìm nhanh ({@code q}). */
    public Optional<String> search() {
        String q = raw.getFirst("q");
        return q == null || q.isBlank() ? Optional.empty() : Optional.of(q.trim());
    }

    /** Danh sách id, nhận {@code ids=1&ids=2}, {@code ids[0]=1} và {@code ids[]=1}. Giá trị không phải số bị bỏ qua. */
    public List<Long> ids() {
        List<Long> ids = new ArrayList<>();
        raw.forEach((key, values) -> {
            if (!key.equals("ids") && !key.startsWith("ids[")) {
                return;
            }
            for (String value : values) {
                try {
                    ids.add(Long.valueOf(value.trim()));
                } catch (NumberFormatException ignored) {
                    // Không phải số thì không khớp dòng nào, bỏ qua.
                }
            }
        });
        return ids;
    }

    private Map<String, List<String>> sortedByKey() {
        return new LinkedHashMap<>(raw);
    }

    private int intParam(String name, int fallback) {
        String value = raw.getFirst(name);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /**
     * Mẫu {@code LIKE} "chứa chuỗi con". Thoát {@code %}, {@code _} và dấu gạch ngược để người dùng gõ chúng được tìm đúng
     * từng chữ. Ký tự thoát là dấu gạch ngược, mặc định của {@code LIKE} trong PostgreSQL.
     */
    public static String contains(String value) {
        return "%" + value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    // Hai chuỗi khớp nhau từng ký tự, dùng cho translate() của PostgreSQL để bỏ dấu.
    public static final String VN_ACCENTED =
            "àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ";
    public static final String VN_PLAIN =
            "aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd";

    /** Bỏ dấu tiếng Việt và đổi về chữ thường, cho cùng kết quả với {@link #foldedLike}. */
    public static String fold(String value) {
        String nfd = Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{M}", "").replace('đ', 'd');
    }

    /**
     * Biểu thức SQL thuần bỏ dấu và viết thường {@code column}, so với mẫu {@code contains(fold(q))}.
     * Chỉ truyền tên cột viết sẵn trong code, không truyền chuỗi người dùng gõ.
     */
    public static String foldedSql(String column) {
        return "translate(lower(" + column + "), '" + VN_ACCENTED + "', '" + VN_PLAIN + "')";
    }

    /**
     * {@code expr} chứa {@code term}, không phân biệt hoa thường và dấu: "may chieu" khớp "Máy chiếu".
     * Dùng {@code translate()} vì extension {@code unaccent} cần quyền superuser để cài.
     */
    public static Predicate foldedLike(CriteriaBuilder cb, Expression<String> expr, String term) {
        Expression<String> folded = cb.function("translate", String.class,
                cb.lower(expr), cb.literal(VN_ACCENTED), cb.literal(VN_PLAIN));
        return cb.like(folded, contains(fold(term)), '\\');
    }
}
