package com.g123.sfems.module.school.facility;

import com.g123.sfems.domain.organization.School;
import com.g123.sfems.domain.school.equipment.Equipment;
import com.g123.sfems.domain.school.facility.Building;
import com.g123.sfems.domain.school.facility.Campus;
import com.g123.sfems.domain.school.facility.Room;
import com.g123.sfems.domain.school.staff.Staff;
import com.g123.sfems.domain.school.team.SubjectTeam;
import com.g123.sfems.module.catalog.base.CampusRule;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.shared.exception.FieldValidationException;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Phạm vi cơ sở: tài khoản trường gắn một cơ sở ({@code user_schools.campus_id}) chỉ thấy và sửa dữ liệu của cơ sở đó.
 * Áp sau phạm vi trường, qua {@link CampusRule}. Cơ sở của bản ghi suy theo {@link FacilityCounting#campusJoins}:
 * theo phòng, rồi khối nhà, không có thì cơ sở chính. Tập id theo cơ sở chỉ tính một lần mỗi request.
 */
@Component
public class CampusScope {

    static final String OUTSIDE = "Không thuộc cơ sở của tài khoản";

    private static final String MEMO = CampusScope.class.getName() + ".";

    private final JdbcTemplate jdbc;
    private final RowLevelPrincipalResolver principals;

    public CampusScope(JdbcTemplate jdbc, RowLevelPrincipalResolver principals) {
        this.jdbc = jdbc;
        this.principals = principals;
    }

    /** Cơ sở mà tài khoản bị giới hạn. null là không giới hạn. */
    public Long pinnedCampusId() {
        return principals.current().map(RowLevelPrincipal::campusId).orElse(null);
    }

    /** Cơ sở cần lọc: tài khoản một cơ sở luôn là cơ sở của mình, tài khoản khác là cơ sở đang chọn. */
    public Long effectiveFilter(Long requested) {
        Long pinned = pinnedCampusId();
        return pinned != null ? pinned : requested;
    }

    // ------------------------------------------------------------------ luật theo loại dữ liệu

    public CampusRule<Campus> campuses() {
        return new Rule<>("campus", self(Kind.CAMPUS_SELF), null, c -> c.getId(), null);
    }

    public CampusRule<Building> buildings() {
        return new Rule<>("campus", self(Kind.BUILDING), null, this::campusOf, null);
    }

    public CampusRule<Room> rooms() {
        return new Rule<>("campus", self(Kind.ROOM), null, this::campusOf, null);
    }

    /** Cán bộ theo cơ sở làm việc, trống hoặc cơ sở đã ngừng thì tính ở cơ sở chính. */
    public CampusRule<Staff> staff() {
        return new Rule<>("campus", List.of(new Step("campus", Kind.CAMPUS)), null,
                s -> effective(s.getCampus(), s.getSchool()), null);
    }

    /** Tổ bộ môn theo cơ sở của tổ trưởng, chưa có tổ trưởng thì tính ở cơ sở chính. */
    public CampusRule<SubjectTeam> subjectTeams() {
        return new Rule<>("leader", List.of(new Step("leader.campus", Kind.CAMPUS)), null,
                t -> t.getLeader() == null ? mainCampusId(t.getSchool())
                        : effective(t.getLeader().getCampus(), t.getSchool()),
                null);
    }

    /** Bản ghi gắn một phòng (lớp, thiết bị). Không có phòng thì tính ở cơ sở chính. */
    public <T> CampusRule<T> byRoom(Function<T, Room> room, Function<T, School> school) {
        return new Rule<>("room", List.of(new Step("room", Kind.ROOM)), null,
                item -> room.apply(item) != null ? campusOf(room.apply(item), school.apply(item))
                        : mainCampusId(school.apply(item)),
                null);
    }

    /**
     * Như {@link #byRoom} nhưng phòng nằm ở liên kết {@code path}, vd. học sinh theo {@code schoolClass.room}.
     * {@code field} là ô báo lỗi khi ghi ngoài cơ sở.
     */
    public <T> CampusRule<T> byRoomAt(String field, String path, Function<T, Room> room, Function<T, School> school) {
        return new Rule<>(field, List.of(new Step(path, Kind.ROOM)), null,
                item -> room.apply(item) != null ? campusOf(room.apply(item), school.apply(item))
                        : mainCampusId(school.apply(item)),
                null);
    }

    // ------------------------------------------------------------------ dùng cho phiếu (VoucherCampus)

    /** Một cơ sở còn dùng của trường, cho nhãn Cơ sở trên danh sách phiếu. */
    public record CampusLabel(Long id, String name, boolean primary, boolean branch) {
    }

    /** Id các phòng thuộc cơ sở. */
    public Set<Long> roomIdsOf(long campusId) {
        return ids(Kind.ROOM, campusId);
    }

    /** Có phải cơ sở chính còn dùng không. Bản ghi không suy ra được cơ sở thì tính ở cơ sở chính. */
    public boolean isMainCampus(long campusId) {
        return isMain(campusId);
    }

    /** Trường của một cơ sở. */
    public Long schoolOfCampus(long campusId) {
        return memo("school." + campusId, () -> jdbc.queryForList(
                "SELECT school_id FROM campuses WHERE id = ?", Long.class, campusId).stream().findFirst())
                .orElse(null);
    }

    /** Cơ sở của một phòng. */
    public Long campusOfRoom(Room room) {
        return room == null ? null : campusOf(room, room.getSchool());
    }

    /** Cơ sở của một thiết bị theo phòng, chưa xếp phòng thì là cơ sở chính. */
    public Long campusOfEquipment(Equipment item) {
        if (item == null) {
            return null;
        }
        return item.getRoom() != null ? campusOf(item.getRoom(), item.getSchool()) : mainCampusId(item.getSchool());
    }

    /** Cơ sở chính của trường, null khi chưa có. */
    public Long mainCampusOf(School school) {
        return mainCampusId(school);
    }

    /** Cơ sở ghi trên bản ghi nếu còn dùng và cùng trường, không thì cơ sở chính. */
    public Long effectiveCampus(Campus own, School school) {
        return effective(own, school);
    }

    /** Cơ sở mà tài khoản bị giới hạn nếu thuộc trường này, không thì null. */
    public Long pinnedCampusIn(Long schoolId) {
        Long pinned = pinnedCampusId();
        return pinned != null && Objects.equals(schoolOfCampus(pinned), schoolId) ? pinned : null;
    }

    /** Các cơ sở còn dùng của trường, cơ sở chính đứng trước. */
    public List<CampusLabel> activeCampuses(Long schoolId) {
        if (schoolId == null) {
            return List.of();
        }
        return memo("active." + schoolId, () -> List.copyOf(jdbc.query(
                "SELECT id, name, is_primary, branch FROM campuses WHERE school_id = ? AND active"
                        + " ORDER BY is_primary DESC, sort_order NULLS LAST, name",
                (rs, n) -> new CampusLabel(rs.getLong(1), rs.getString(2), rs.getBoolean(3), rs.getBoolean(4)),
                schoolId)));
    }

    // ------------------------------------------------------------------ SQL thuần

    /** Điều kiện SQL lọc theo cơ sở của phòng, đẩy tham số vào {@code args}. {@code campusId} null thì không lọc. */
    public String sqlFilter(String roomIdExpr, String schoolIdExpr, Long campusId, List<Object> args) {
        if (campusId == null) {
            return " ";
        }
        args.add(campusId);
        return FacilityCounting.roomInCampusSql(roomIdExpr, schoolIdExpr, "?");
    }

    // ------------------------------------------------------------------ tính cơ sở từ thực thể

    private Long campusOf(Room room) {
        return campusOf(room, room.getSchool());
    }

    private Long campusOf(Room room, School school) {
        Campus own = room.getCampus() != null ? room.getCampus()
                : room.getBuilding() != null ? room.getBuilding().getCampus() : null;
        return effective(own, school);
    }

    private Long campusOf(Building building) {
        return effective(building.getCampus(), building.getSchool());
    }

    private Long campusOf(Building building, School school) {
        return effective(building.getCampus(), school);
    }

    private Long effective(Campus own, School school) {
        if (own != null && Boolean.TRUE.equals(own.getActive()) && school != null
                && own.getSchool().getId().equals(school.getId())) {
            return own.getId();
        }
        return mainCampusId(school);
    }

    private Long mainCampusId(School school) {
        if (school == null) {
            return null;
        }
        return memo("main." + school.getId(), () -> jdbc.queryForList(
                "SELECT id FROM campuses WHERE school_id = ? AND is_primary AND active", Long.class, school.getId())
                .stream().findFirst()).orElse(null);
    }

    // ------------------------------------------------------------------ tập id của một cơ sở

    private enum Kind { ROOM, BUILDING, CAMPUS, CAMPUS_SELF }

    /** Liên kết dùng để suy ra cơ sở của bản ghi. {@code attr} null là chính bản ghi. */
    private record Step(String attr, Kind kind) {
    }

    private static List<Step> self(Kind kind) {
        return List.of(new Step(null, kind));
    }

    private Set<Long> ids(Kind kind, long campusId) {
        return memo(kind + "." + campusId, () -> switch (kind) {
            case ROOM -> idSet("SELECT x.room_id FROM (" + FacilityCounting.ROOM_CAMPUS + ") x"
                    + " WHERE x.campus_id = ? AND x.school_id = (SELECT school_id FROM campuses WHERE id = ?)", campusId);
            case BUILDING -> idSet("SELECT x.building_id FROM (" + FacilityCounting.BUILDING_CAMPUS + ") x"
                    + " WHERE x.campus_id = ? AND x.school_id = (SELECT school_id FROM campuses WHERE id = ?)", campusId);
            case CAMPUS -> idSet("SELECT x.campus_id FROM (" + FacilityCounting.CAMPUS_CAMPUS + ") x"
                    + " WHERE x.effective_id = ? AND x.school_id = (SELECT school_id FROM campuses WHERE id = ?)", campusId);
            case CAMPUS_SELF -> Set.of(campusId);
        });
    }

    private Set<Long> idSet(String sql, long campusId) {
        return Set.copyOf(new HashSet<>(jdbc.queryForList(sql, Long.class, campusId, campusId)));
    }

    private boolean isMain(long campusId) {
        return memo("isMain." + campusId, () -> Boolean.TRUE.equals(jdbc.query(
                "SELECT is_primary AND active FROM campuses WHERE id = ?",
                rs -> rs.next() ? rs.getBoolean(1) : Boolean.FALSE, campusId)));
    }

    @SuppressWarnings("unchecked")
    private <V> V memo(String key, Supplier<V> load) {
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request == null) {
            return load.get();
        }
        Object cached = request.getAttribute(MEMO + key, RequestAttributes.SCOPE_REQUEST);
        if (cached != null) {
            return (V) cached;
        }
        V value = load.get();
        request.setAttribute(MEMO + key, value, RequestAttributes.SCOPE_REQUEST);
        return value;
    }

    // ------------------------------------------------------------------ dựng predicate

    /** Điều kiện dùng khi mọi liên kết đều trống. Mặc định là thuộc cơ sở chính. */
    @FunctionalInterface
    private interface Fallback {
        Predicate build(Root<?> root, CriteriaQuery<?> query, CriteriaBuilder cb,
                long campusId);
    }

    /** Cách kiểm cơ sở khi ghi, cho loại dữ liệu có luật riêng. */
    @FunctionalInterface
    private interface Writable<T> {
        boolean test(T item, long pinned);
    }

    /** Phòng {@code ref} thuộc cơ sở. {@code nullIsMain} thì phòng trống tính ở cơ sở chính. */
    private Predicate roomPredicate(Path<?> ref, CriteriaBuilder cb, long campusId, boolean nullIsMain) {
        Set<Long> rooms = ids(Kind.ROOM, campusId);
        Predicate hit = rooms.isEmpty() ? cb.disjunction() : ref.get("id").in(rooms);
        if (nullIsMain && isMain(campusId)) {
            return cb.or(cb.and(cb.isNotNull(ref), hit), cb.isNull(ref));
        }
        return cb.and(cb.isNotNull(ref), hit);
    }

    /** Đọc thuộc tính dạng {@code a.b} bằng LEFT JOIN để không mất dòng khi {@code a} trống. */
    private static Path<?> path(Root<?> root, String attr) {
        int dot = attr.indexOf('.');
        return dot < 0 ? root.get(attr) : root.join(attr.substring(0, dot), JoinType.LEFT).get(attr.substring(dot + 1));
    }

    private final class Rule<T> implements CampusRule<T> {

        private final String field;
        private final List<Step> steps;
        private final Fallback fallback;
        private final Function<T, Long> campusOf;
        private final Writable<T> writable;

        Rule(String field, List<Step> steps, Fallback fallback, Function<T, Long> campusOf, Writable<T> writable) {
            this.field = field;
            this.steps = steps;
            this.fallback = fallback;
            this.campusOf = campusOf;
            this.writable = writable;
        }

        @Override
        public Specification<T> pinned() {
            return (root, query, cb) -> {
                Long pinned = pinnedCampusId();
                return pinned == null ? null : predicate(root, query, cb, pinned);
            };
        }

        @Override
        public Specification<T> inCampus(long campusId) {
            return (root, query, cb) -> predicate(root, query, cb, campusId);
        }

        @Override
        public void requireWritable(T item) {
            Long pinned = pinnedCampusId();
            if (pinned == null || item == null) {
                return;
            }
            boolean ok = writable != null ? writable.test(item, pinned)
                    : Objects.equals(campusOf.apply(item), pinned);
            if (!ok) {
                throw new FieldValidationException(field, OUTSIDE);
            }
        }

        private Predicate predicate(Root<T> root, CriteriaQuery<?> query,
                CriteriaBuilder cb, long campusId) {
            List<Predicate> branches = new ArrayList<>();
            List<Predicate> before = new ArrayList<>();
            for (Step step : steps) {
                Set<Long> ids = ids(step.kind(), campusId);
                if (step.attr() == null) {
                    return ids.isEmpty() ? cb.disjunction() : root.get("id").in(ids);
                }
                Path<?> ref = path(root, step.attr());
                List<Predicate> all = new ArrayList<>(before);
                all.add(cb.isNotNull(ref));
                all.add(ids.isEmpty() ? cb.disjunction() : ref.get("id").in(ids));
                branches.add(cb.and(all.toArray(Predicate[]::new)));
                before.add(cb.isNull(ref));
            }
            Predicate rest = fallback != null ? fallback.build(root, query, cb, campusId)
                    : isMain(campusId) ? cb.conjunction() : cb.disjunction();
            before.add(rest);
            branches.add(cb.and(before.toArray(Predicate[]::new)));
            return cb.or(branches.toArray(Predicate[]::new));
        }
    }
}
