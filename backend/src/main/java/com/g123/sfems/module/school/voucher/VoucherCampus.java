package com.g123.sfems.module.school.voucher;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.domain.school.facility.Campus;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.voucher.SchoolVoucher;
import com.g123.sfems.module.school.facility.CampusScope;
import com.g123.sfems.module.school.facility.CampusScope.CampusLabel;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.web.ListParams;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.hibernate.Hibernate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.util.ReflectionUtils;

/**
 * Phạm vi cơ sở của phiếu, dùng chung cho mọi loại phiếu. Phiếu thuộc một cơ sở khi phòng, thiết bị hoặc cơ sở
 * ghi trên đầu phiếu hay trên dòng bất kỳ thuộc cơ sở đó, nên một phiếu có thể thuộc nhiều cơ sở.
 * Phiếu không trỏ tới phòng hay thiết bị nào thì thuộc cơ sở chính.
 *
 * <p>Mỗi loại phiếu chỉ khai {@link Shape}, từ đó dựng cả bộ lọc danh sách và phép kiểm khi ghi.
 */
@Component
public class VoucherCampus {

    /** Một tập dòng của phiếu: tên collection, các thuộc tính phòng và thiết bị trên dòng. */
    public record Line(String collection, List<String> rooms, List<String> equipment) {
    }

    /** Các thuộc tính dùng để xác định cơ sở của một loại phiếu. {@code campuses} là thuộc tính cơ sở ở đầu phiếu. */
    public record Shape(List<String> rooms, List<String> equipment, List<Line> lines, List<String> campuses) {

        public Shape(List<String> rooms, List<String> equipment, List<Line> lines) {
            this(rooms, equipment, lines, List.of());
        }

        /** Mặc định: các dòng {@code lines} trỏ tới thiết bị. */
        public static final Shape EQUIPMENT_LINES = new Shape(List.of(), List.of(),
                List.of(new Line("lines", List.of(), List.of("equipment"))));

        /** Phiếu không có phòng và thiết bị, luôn thuộc cơ sở chính. */
        public static final Shape NONE = new Shape(List.of(), List.of(), List.of());

        public static Shape of(List<String> rooms, List<String> equipment, Line... lines) {
            return new Shape(rooms, equipment, List.of(lines));
        }
    }

    static final String OTHER_ROOM = "Phòng thuộc cơ sở khác";
    static final String OTHER_EQUIPMENT = "Thiết bị thuộc cơ sở khác";
    static final String NOT_MINE = "Phiếu phải có thiết bị hoặc phòng thuộc cơ sở của tài khoản";

    private final CampusScope campus;
    private final RowLevelPrincipalResolver principals;

    /** Shape theo loại phiếu, dùng cho {@link #touchedCampuses}. */
    private final Map<Class<?>, Shape> shapes = new ConcurrentHashMap<>();

    public VoucherCampus(CampusScope campus, RowLevelPrincipalResolver principals) {
        this.campus = campus;
        this.principals = principals;
    }

    /** Cơ sở mà người gọi bị giới hạn, null là không giới hạn. */
    public Long pinnedCampus() {
        return campus.pinnedCampusId();
    }

    /** Service của mỗi loại phiếu gọi một lần lúc khởi động. */
    public void register(Class<? extends SchoolVoucher> type, Shape shape) {
        shapes.put(type, shape);
    }

    /** Các cơ sở mà phiếu thuộc về, cùng luật với bộ lọc. Trường chưa khai cơ sở nào thì rỗng. */
    public Set<Long> touchedCampuses(SchoolVoucher voucher) {
        Shape shape = shapes.getOrDefault(Hibernate.getClass(voucher), Shape.EQUIPMENT_LINES);
        Long school = voucher.getSchool() == null ? null : voucher.getSchool().getId();
        Set<Long> out = new HashSet<>();
        for (Anchor a : anchors(shape, voucher)) {
            if (Objects.equals(a.schoolId(), school) && a.campusId() != null) {
                out.add(a.campusId());
            }
        }
        if (out.isEmpty()) {
            Long main = campus.mainCampusOf(voucher.getSchool());
            if (main != null) {
                out.add(main);
            }
        }
        return out;
    }

    /**
     * Phiếu chỉ thuộc cơ sở của người gọi, dùng cho danh sách chờ duyệt của lãnh đạo một cơ sở.
     * Phiếu thuộc nhiều cơ sở do lãnh đạo cả trường duyệt.
     */
    public <V> Specification<V> solelyPinned(Shape shape) {
        return (root, query, cb) -> {
            Long pinned = campus.pinnedCampusId();
            if (pinned == null) {
                return null;
            }
            List<Predicate> all = new ArrayList<>();
            all.add(touches(shape, root, query, cb, pinned));
            for (CampusLabel other : campus.activeCampuses(campus.schoolOfCampus(pinned))) {
                if (!Objects.equals(other.id(), pinned)) {
                    all.add(cb.not(touches(shape, root, query, cb, other.id())));
                }
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    /** Lọc phiếu theo cơ sở của người gọi. Người gọi không bị giới hạn thì không lọc. */
    public <V> Specification<V> pinned(Shape shape) {
        return (root, query, cb) -> {
            Long pinned = campus.pinnedCampusId();
            return pinned == null ? null : touches(shape, root, query, cb, pinned);
        };
    }

    /** Lọc phiếu theo cơ sở {@code campusId}. */
    public <V> Specification<V> inCampus(Shape shape, long campusId) {
        return (root, query, cb) -> touches(shape, root, query, cb, campusId);
    }

    /** Bộ lọc {@code campus=<id>} của danh sách. Dùng kèm {@link #pinned} nên không nới được phạm vi người gọi. */
    public <V> Specification<V> filter(Shape shape, ListParams params) {
        List<Specification<V>> specs = new ArrayList<>();
        for (ListParams.Criterion criterion : params.filters()) {
            if (!"campus".equals(criterion.field()) || criterion.value() == null || criterion.value().isBlank()) {
                continue;
            }
            try {
                specs.add(inCampus(shape, Long.parseLong(criterion.value().trim())));
            } catch (NumberFormatException e) {
                specs.add((root, query, cb) -> cb.disjunction());
            }
        }
        return Specification.allOf(specs);
    }

    /** Nhãn cơ sở của các phiếu trên một trang. Chỉ có khi người xem thuộc cả trường và trường có từ hai cơ sở. */
    public <V extends SchoolVoucher> Map<Long, List<CampusLabel>> labels(Shape shape, List<Long> ids,
            Function<Specification<V>, List<V>> finder) {
        RowLevelPrincipal principal = principals.current().orElse(null);
        if (ids.isEmpty() || principal == null || principal.schoolId() == null || principal.campusId() != null) {
            return Map.of();
        }
        List<CampusLabel> campuses = campus.activeCampuses(principal.schoolId());
        if (campuses.size() < 2) {
            return Map.of();
        }
        Map<Long, List<CampusLabel>> out = new LinkedHashMap<>();
        for (CampusLabel c : campuses) {
            Specification<V> page = (root, q, cb) -> root.get("id").in(ids);
            Specification<V> spec = page.and(inCampus(shape, c.id()));
            for (V voucher : finder.apply(spec)) {
                out.computeIfAbsent(voucher.getId(), k -> new ArrayList<>()).add(c);
            }
        }
        return out;
    }

    /** Các phòng, thiết bị phiếu đang trỏ tới. Lấy trước khi sửa để sau đó chỉ kiểm phần mới thêm. */
    public Set<String> anchorKeys(Shape shape, SchoolVoucher voucher) {
        if (campus.pinnedCampusId() == null) {
            return Set.of();
        }
        Set<String> keys = new HashSet<>();
        for (Anchor a : anchors(shape, voucher)) {
            keys.add(a.key());
        }
        return keys;
    }

    /**
     * Kiểm khi tài khoản một cơ sở ghi phiếu: phòng, thiết bị mới thêm phải thuộc cơ sở của mình,
     * và phiếu sau khi lưu vẫn phải thuộc cơ sở đó để người lập còn thấy.
     */
    public void requireWritable(Shape shape, SchoolVoucher voucher, Set<String> before) {
        Long pinned = campus.pinnedCampusId();
        if (pinned == null) {
            return;
        }
        Long school = campus.schoolOfCampus(pinned);
        boolean touches = false;
        boolean anchored = false;
        for (Anchor a : anchors(shape, voucher)) {
            anchored = true;
            if (!Objects.equals(a.schoolId(), school)) {
                continue;
            }
            if (Objects.equals(a.campusId(), pinned)) {
                touches = true;
            } else if (!before.contains(a.key())) {
                throw new FieldValidationException(a.field(), a.message());
            }
        }
        if (touches) {
            return;
        }
        if (campus.isMainCampus(pinned)) {
            // Phiếu không trỏ tới phòng hay thiết bị nào thì thuộc cơ sở chính.
            boolean ownSchool = voucher.getSchool() != null && Objects.equals(voucher.getSchool().getId(), school);
            if (ownSchool && !anchored) {
                return;
            }
        }
        throw new FieldValidationException("lines", NOT_MINE);
    }

    private <V> Predicate touches(Shape shape, Root<V> root, CriteriaQuery<?> query, CriteriaBuilder cb,
            long campusId) {
        Set<Long> rooms = campus.roomIdsOf(campusId);
        Long school = campus.schoolOfCampus(campusId);
        boolean main = campus.isMainCampus(campusId);
        List<Predicate> any = new ArrayList<>();
        for (String attr : shape.campuses()) {
            any.add(cb.equal(root.get(attr).get("id"), campusId));
        }
        for (String attr : shape.rooms()) {
            any.add(roomIn(root.get(attr), rooms, cb));
        }
        for (String attr : shape.equipment()) {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<V> self = sq.correlate(root);
            Join<V, Object> e = self.join(attr);
            sq.select(e.<Long>get("id")).where(equipmentIn(e, rooms, school, main, cb));
            any.add(cb.exists(sq));
        }
        for (Line line : shape.lines()) {
            if (line.rooms().isEmpty() && line.equipment().isEmpty()) {
                continue;
            }
            Subquery<Long> sq = query.subquery(Long.class);
            Root<V> self = sq.correlate(root);
            Join<V, Object> l = self.join(line.collection());
            List<Predicate> hit = new ArrayList<>();
            for (String attr : line.rooms()) {
                hit.add(roomIn(l.get(attr), rooms, cb));
            }
            for (String attr : line.equipment()) {
                Join<Object, Object> e = l.join(attr, JoinType.LEFT);
                hit.add(cb.and(cb.isNotNull(l.get(attr)), equipmentIn(e, rooms, school, main, cb)));
            }
            sq.select(l.<Long>get("id")).where(cb.or(hit.toArray(Predicate[]::new)));
            any.add(cb.exists(sq));
        }
        if (main) {
            any.add(noAnchor(shape, root, query, cb, school));
        }
        return cb.or(any.toArray(Predicate[]::new));
    }

    /** Phiếu của trường không trỏ tới phòng, thiết bị nào, tức là thuộc cơ sở chính. */
    private <V> Predicate noAnchor(Shape shape, Root<V> root, CriteriaQuery<?> query, CriteriaBuilder cb,
            Long school) {
        List<Predicate> none = new ArrayList<>();
        none.add(cb.equal(root.get("school").get("id"), school));
        for (String attr : shape.campuses()) {
            none.add(cb.isNull(root.get(attr)));
        }
        for (String attr : shape.rooms()) {
            none.add(cb.isNull(root.get(attr)));
        }
        for (String attr : shape.equipment()) {
            none.add(cb.isNull(root.get(attr)));
        }
        for (Line line : shape.lines()) {
            if (line.rooms().isEmpty() && line.equipment().isEmpty()) {
                continue;
            }
            Subquery<Long> sq = query.subquery(Long.class);
            Root<V> self = sq.correlate(root);
            Join<V, Object> l = self.join(line.collection());
            List<Predicate> set = new ArrayList<>();
            for (String attr : line.rooms()) {
                set.add(cb.isNotNull(l.get(attr)));
            }
            for (String attr : line.equipment()) {
                set.add(cb.isNotNull(l.get(attr)));
            }
            sq.select(l.<Long>get("id")).where(cb.or(set.toArray(Predicate[]::new)));
            none.add(cb.not(cb.exists(sq)));
        }
        return cb.and(none.toArray(Predicate[]::new));
    }

    /** Thiết bị có phòng thuộc cơ sở, hoặc chưa có phòng khi cơ sở là cơ sở chính. */
    private static Predicate equipmentIn(From<?, ?> e, Set<Long> rooms, Long school, boolean main,
            CriteriaBuilder cb) {
        Predicate inRoom = roomIn(e.get("room"), rooms, cb);
        if (!main) {
            return inRoom;
        }
        return cb.or(inRoom, cb.and(cb.isNull(e.get("room")), cb.equal(e.get("school").get("id"), school)));
    }

    private static Predicate roomIn(Path<?> ref, Set<Long> rooms, CriteriaBuilder cb) {
        return rooms.isEmpty() ? cb.disjunction() : ref.get("id").in(rooms);
    }

    /** Một phòng, thiết bị hoặc cơ sở mà phiếu trỏ tới. */
    private record Anchor(String key, String field, String message, Long schoolId, Long campusId) {
    }

    private List<Anchor> anchors(Shape shape, SchoolVoucher voucher) {
        List<Anchor> out = new ArrayList<>();
        Object self = Hibernate.unproxy(voucher);
        for (String attr : shape.campuses()) {
            if (read(self, attr) instanceof Campus c) {
                School school = voucher.getSchool();
                out.add(new Anchor("C" + c.getId(), attr, "Cơ sở khác", school == null ? null : school.getId(),
                        campus.effectiveCampus(c, school)));
            }
        }
        for (String attr : shape.rooms()) {
            room(out, read(self, attr), attr, OTHER_ROOM);
        }
        for (String attr : shape.equipment()) {
            equipment(out, read(self, attr), attr, OTHER_EQUIPMENT);
        }
        for (Line line : shape.lines()) {
            if (!(read(self, line.collection()) instanceof Collection<?> rows)) {
                continue;
            }
            int index = 0;
            for (Object row : rows) {
                index++;
                Object lineNo = read(row, "lineNo");
                int no = lineNo instanceof Integer n ? n : index;
                for (String attr : line.rooms()) {
                    room(out, read(row, attr), line.collection(), "Dòng %d: phòng thuộc cơ sở khác".formatted(no));
                }
                for (String attr : line.equipment()) {
                    Object value = read(row, attr);
                    String code = value instanceof Equipment e ? e.getCode() : "";
                    equipment(out, value, line.collection(),
                            "Dòng %d (%s): thiết bị thuộc cơ sở khác".formatted(no, code));
                }
            }
        }
        return out;
    }

    private void room(List<Anchor> out, Object value, String field, String message) {
        if (value instanceof Room room) {
            out.add(new Anchor("R" + room.getId(), field, message,
                    room.getSchool() == null ? null : room.getSchool().getId(), campus.campusOfRoom(room)));
        }
    }

    private void equipment(List<Anchor> out, Object value, String field, String message) {
        if (value instanceof Equipment item) {
            out.add(new Anchor("E" + item.getId(), field, message,
                    item.getSchool() == null ? null : item.getSchool().getId(), campus.campusOfEquipment(item)));
        }
    }

    /** Đọc giá trị thuộc tính {@code attr} của entity bằng reflection. */
    private static Object read(Object entity, String attr) {
        if (entity == null || attr == null) {
            return null;
        }
        Object target = Hibernate.unproxy(entity);
        Field field = ReflectionUtils.findField(target.getClass(), attr);
        if (field == null) {
            return null;
        }
        ReflectionUtils.makeAccessible(field);
        Object value = ReflectionUtils.getField(field, target);
        return value instanceof Room || value instanceof Equipment || value instanceof School || value instanceof Campus
                ? Hibernate.unproxy(value) : value;
    }
}
