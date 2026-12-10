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
 * The query string of Refine's {@code simple-rest} data provider, parsed.
 *
 * <p>That provider is the contract this backend has to satisfy; it sends
 *
 * <pre>
 *   GET /blog_posts?_start=0&amp;_end=10&amp;_sort=title,status&amp;_order=asc,desc
 *                  &amp;title_like=foo&amp;status=published&amp;category.id=3&amp;q=lorem
 * </pre>
 *
 * and, for {@code getMany}, {@code ?ids[0]=1&ids[1]=2} (the bracket form comes
 * from {@code qs.stringify}, so Spring cannot bind it to a {@code List} on its
 * own). Everything that is not one of the {@code _}-prefixed control params,
 * {@code q} or {@code ids} is a filter: a field name with an operator suffix.
 *
 * <p>The response side of the contract lives in {@link ListResponse}: a bare
 * JSON array plus the total row count in {@code X-Total-Count}.
 */
public final class ListParams {

    /** Filter operators the provider can emit, keyed by the suffix it appends. */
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

    /** One parsed {@code field[_op]=value} pair. */
    public record Criterion(String field, Operator operator, String value) {}

    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 1_000;

    private final MultiValueMap<String, String> raw;

    public ListParams(MultiValueMap<String, String> raw) {
        this.raw = raw;
    }

    /**
     * {@code _start}/{@code _end} translated to a {@link Pageable}.
     *
     * <p>Only the fields in {@code sortable} are accepted as sort properties —
     * anything else is dropped rather than handed to JPA, which would answer an
     * unknown property with a 500.
     */
    public Pageable pageable(Set<String> sortable, Sort fallback) {
        int start = Math.max(intParam("_start", 0), 0);
        int end = intParam("_end", start + DEFAULT_PAGE_SIZE);

        int size = Math.min(Math.max(end - start, 1), MAX_PAGE_SIZE);
        int page = start / size;

        Sort sort = sort(sortable);
        return PageRequest.of(page, size, stable(sort.isSorted() ? sort : fallback));
    }

    /**
     * Thêm {@code id} làm khoá phụ cuối cùng (BL-07): sắp theo cột có giá trị trùng (trạng thái, tên…) thì PostgreSQL trả
     * thứ tự tuỳ ý giữa các trang — dòng lặp ở trang sau, dòng khác không bao giờ hiện. Mọi thực thể đều có {@code id}.
     */
    static Sort stable(Sort sort) {
        if (sort.isUnsorted() || sort.getOrderFor("id") != null) {
            return sort;
        }
        return sort.and(Sort.by(Sort.Order.asc("id")));
    }

    /** {@code _sort=a,b} + {@code _order=asc,desc} as a {@link Sort}. */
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

    /**
     * Every filter param, with its operator suffix stripped off the field name.
     *
     * <p>Longest suffix first, so {@code createdAt_gte} is not mistaken for a
     * field literally called {@code createdAt_gte} matched with {@code EQ}.
     */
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

    /** The {@code q} full-text term, if the quick filter is in use. */
    public Optional<String> search() {
        String q = raw.getFirst("q");
        return q == null || q.isBlank() ? Optional.empty() : Optional.of(q.trim());
    }

    /**
     * The {@code getMany} id list. Accepts {@code ids=1&ids=2}, {@code ids[0]=1}
     * and {@code ids[]=1}; non-numeric entries are dropped.
     */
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
                    // a non-numeric id simply cannot match a row
                }
            }
        });
        return ids;
    }

    private Map<String, List<String>> sortedByKey() {
        // LinkedHashMap over the raw entries: iteration order does not matter
        // for correctness, only for reproducible error messages.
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

    /** Ký tự thoát của mọi mẫu {@code LIKE} dựng từ ô tìm — cũng là ký tự thoát mặc định của PostgreSQL. */
    public static final char LIKE_ESCAPE = '\\';

    /**
     * Thoát {@code %}, {@code _} và {@code \} trong chữ người dùng gõ (PQ-20): không thì "%" hay "_" thành ký tự đại
     * diện, tìm "%" ra toàn bộ danh sách.
     */
    public static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** Case-insensitive {@code LIKE} pattern for a {@code _like} value — dùng với {@link #LIKE_ESCAPE}. */
    public static String likePattern(String value) {
        return "%" + escapeLike(value.toLowerCase(Locale.ROOT)) + "%";
    }

    // Chữ tiếng Việt có dấu (chữ thường, dạng dựng sẵn NFC) và chữ không dấu tương ứng,
    // từng ký tự một — cho translate() của Postgres.
    public static final String VN_ACCENTED =
            "àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ";
    public static final String VN_PLAIN =
            "aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd";

    /** Bỏ dấu tiếng Việt, về chữ thường — cùng phép với vế SQL của {@link #foldedLike}. */
    public static String fold(String value) {
        String nfd = Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{M}", "").replace('đ', 'd');
    }

    /**
     * {@code expr} chứa {@code term}, KHÔNG phân biệt hoa thường và dấu: "may chieu" khớp
     * "Máy chiếu". Người dùng gõ không dấu rất thường, và một ô tìm phân biệt dấu trả về
     * "không có" cho thứ đang nằm ngay trong bảng. Làm bằng {@code translate()} có sẵn
     * thay vì extension {@code unaccent}: tạo extension cần quyền superuser lúc triển khai.
     */
    public static Predicate foldedLike(CriteriaBuilder cb, Expression<String> expr, String term) {
        Expression<String> folded = cb.function("translate", String.class,
                cb.lower(expr), cb.literal(VN_ACCENTED), cb.literal(VN_PLAIN));
        return cb.like(folded, "%" + escapeLike(fold(term)) + "%", LIKE_ESCAPE);
    }
}
