package com.g123.sfems.module.school.facility;

import com.g123.sfems.module.catalog.base.CampusRule;
import org.springframework.beans.factory.annotation.Autowired;
import com.g123.sfems.shared.exception.FieldValidationException;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import com.g123.sfems.domain.school.facility.FacilityCondition;
import com.g123.sfems.domain.school.facility.FacilityStructure;
import com.g123.sfems.domain.school.facility.Building;
import com.g123.sfems.domain.school.facility.Room;
import jakarta.persistence.FlushModeType;
import java.math.BigDecimal;
import java.time.Year;
import java.time.ZoneId;
import com.g123.sfems.module.school.base.SameName;
import com.g123.sfems.module.catalog.base.CatalogSpecifications;
import com.g123.sfems.module.catalog.base.dto.IdRef;
import com.g123.sfems.module.organization.school.service.SchoolService;
import com.g123.sfems.module.school.base.SchoolOwnedService;
import com.g123.sfems.module.school.staff.StaffService;
import com.g123.sfems.module.security.rowlevel.service.RowLevelPrincipalResolver;
import com.g123.sfems.module.security.rowlevel.service.RowLevelSecurity;
import com.g123.sfems.shared.web.ListParams;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/** Khối nhà. Cơ sở và cán bộ phụ trách phải cùng trường với khối nhà. */
@Service
public class BuildingService extends SchoolOwnedService<Building, BuildingRequest, BuildingPatchRequest> {

    private final CampusService campuses;
    private final StaffService staff;

    public BuildingService(
            BuildingRepository repository,
            RowLevelSecurity rowLevel,
            SchoolService schools,
            RowLevelPrincipalResolver principals,
            CampusService campuses,
            StaffService staff) {
        super(repository, rowLevel, Building.class, Building::new, "Khối nhà", schools, principals);
        this.campuses = campuses;
        this.staff = staff;
    }

    @Override
    protected void applyCreateOwned(Building item, BuildingRequest request) {
        item.setCampus(present(request.campus())
                ? FacilityProfile.usable(campuses.get(request.campus().id()), null, "campus", "Cơ sở") : null);
        item.setFloorCount(request.floorCount());
        item.setBuiltYear(request.builtYear());
        item.setFloorArea(request.floorArea());
        item.setCondition(request.condition());
        item.setManagingStaff(present(request.managingStaff())
                ? FacilityProfile.usable(staff.get(request.managingStaff().id()), null, "managingStaff", "Cán bộ")
                : null);
        item.setStructure(request.structure());
        requireSameSchool(item, item.getCampus(), "campus");
        requireSameSchool(item, item.getManagingStaff(), "managingStaff");
        requireProfile(item, true, true, true);
    }

    @Override
    protected void applyUpdateOwned(Building item, BuildingPatchRequest request) {
        Profile before = Profile.of(item);
        if (request.campus() != null) {
            item.setCampus(present(request.campus())
                    ? FacilityProfile.usable(campuses.get(request.campus().id()), item.getCampus(), "campus", "Cơ sở")
                    : null);
        }
        if (request.floorCount() != null) {
            if (!request.floorCount().equals(item.getFloorCount())) {
                requireFloorsFit(item, request.floorCount());
            }
            item.setFloorCount(request.floorCount());
        }
        if (request.builtYear() != null) {
            item.setBuiltYear(request.builtYear());
        }
        if (request.floorArea() != null) {
            item.setFloorArea(request.floorArea());
        }
        if (request.condition() != null) {
            item.setCondition(request.condition());
        }
        if (request.managingStaff() != null) {
            item.setManagingStaff(present(request.managingStaff())
                    ? FacilityProfile.usable(staff.get(request.managingStaff().id()), item.getManagingStaff(),
                            "managingStaff", "Cán bộ")
                    : null);
        }
        if (request.structure() != null) {
            item.setStructure(request.structure());
        }
        requireSameSchool(item, item.getCampus(), "campus");
        requireSameSchool(item, item.getManagingStaff(), "managingStaff");
        // Chỉ kiểm ô vừa gửi, để bản ghi cũ chưa đúng luật vẫn sửa được các ô khác.
        requireProfile(item, request.builtYear() != null, request.floorArea() != null,
                request.name() != null || request.campus() != null || request.active() != null);
        Profile after = Profile.of(item);
        if (after.campus() != null && !after.campus().equals(before.campus())) {
            moveRooms(item);
        }
        cascadeStructure(item, before.structure());
    }

    /** Các ô hiện trạng của khối nhà, để so trước và sau khi sửa. */
    private record Profile(FacilityStructure structure, FacilityCondition condition, Integer floorCount,
            BigDecimal floorArea, Integer builtYear, Long campus) {

        static Profile of(Building b) {
            return new Profile(b.getStructure(), b.getCondition(), b.getFloorCount(),
                    b.getFloorArea() == null ? null : b.getFloorArea().stripTrailingZeros(), b.getBuiltYear(),
                    b.getCampus() == null ? null : b.getCampus().getId());
        }
    }

    /** Năm sử dụng không sau năm nay, diện tích sàn phải dương, tên không trùng trong cùng cơ sở. */
    private void requireProfile(Building item, boolean year, boolean area, boolean name) {
        int thisYear = Year.now(ZoneId.of("Asia/Ho_Chi_Minh")).getValue();
        if (year && item.getBuiltYear() != null && item.getBuiltYear() > thisYear) {
            throw new FieldValidationException("builtYear", "Năm đưa vào sử dụng không được sau năm nay");
        }
        if (area && item.getFloorArea() != null && item.getFloorArea().signum() <= 0) {
            throw new FieldValidationException("floorArea", "Diện tích sàn phải lớn hơn 0");
        }
        if (name && item.getCampus() != null
                && SameName.taken(entityManager(), Building.class, item, "campus", item.getCampus().getId())) {
            throw new FieldValidationException("name",
                    "Cơ sở đã có khối nhà tên \"%s\"".formatted(item.getName().trim()));
        }
    }

    /** Không cho giảm số tầng khi còn hạng mục đang dùng ở tầng cao hơn. Số tầng 0 hoặc trống là không giới hạn. */
    private void requireFloorsFit(Building item, int floors) {
        if (floors <= 0 || item.getId() == null) {
            return;
        }
        Object[] row = (Object[]) entityManager().createNativeQuery("""
                SELECT count(*), min(f), max(f) FROM (
                    SELECT CASE WHEN floor ~ '^[0-9]{1,4}$' THEN CAST(floor AS INTEGER) END AS f
                    FROM rooms WHERE building_id = :id AND active) x
                WHERE f > :floors""")
                .setFlushMode(FlushModeType.COMMIT)
                .setParameter("id", item.getId())
                .setParameter("floors", floors)
                .getSingleResult();
        long n = ((Number) row[0]).longValue();
        if (n == 0) {
            return;
        }
        int low = ((Number) row[1]).intValue();
        int high = ((Number) row[2]).intValue();
        throw new FieldValidationException("floorCount", "Còn " + n + " hạng mục ở tầng "
                + (low == high ? String.valueOf(low) : low + "–" + high) + " — chuyển trước khi giảm số tầng");
    }

    /**
     * Khối nhà đổi kết cấu thì các phòng đang trống hoặc trùng kết cấu cũ đổi theo.
     * Phòng đã khai kết cấu khác thì giữ nguyên.
     */
    private void cascadeStructure(Building item, FacilityStructure old) {
        FacilityStructure now = item.getStructure();
        if (now == null || now == old) {
            return;
        }
        List<Room> rooms = entityManager()
                .createQuery("SELECT r FROM Room r WHERE r.building.id = :id", Room.class)
                .setParameter("id", item.getId())
                .getResultList();
        for (Room room : rooms) {
            if (room.getStructure() == null || room.getStructure() == old) {
                room.setStructure(now);
            }
        }
    }

    private void moveRooms(Building item) {
        List<Room> rooms = entityManager()
                .createQuery("SELECT r FROM Room r WHERE r.building.id = :id", Room.class)
                .setParameter("id", item.getId())
                .getResultList();
        for (Room room : rooms) {
            room.setCampus(item.getCampus());
        }
    }

    /** Không xoá khối nhà còn hạng mục hoặc đã có trong phiếu kiểm kê. */
    @Override
    protected void beforeDelete(Building item) {
        long rooms = count("SELECT count(*) FROM rooms WHERE building_id = :id", item.getId());
        if (rooms > 0) {
            throw new FieldValidationException("id", "Khối nhà còn " + rooms + " hạng mục — chuyển đi trước khi xoá");
        }
        long inventories = count(
                "SELECT count(DISTINCT session_id) FROM inventory_facility_lines WHERE building_id = :id", item.getId());
        if (inventories > 0) {
            throw new FieldValidationException("id",
                    "Khối nhà đã có trong " + inventories + " phiếu kiểm kê — không xoá được");
        }
    }

    private long count(String sql, Long id) {
        return ((Number) entityManager().createNativeQuery(sql).setParameter("id", id).getSingleResult()).longValue();
    }

    @Override
    protected Specification<Building> ownedFilters(ListParams params) {
        return CatalogSpecifications.<Building>referenceFilter(params, "campus");
    }

    /** Ghi kết quả kiểm kê CSVC vào hồ sơ khối nhà. Ô null là giữ nguyên. */
    @Transactional
    public Building applyInventory(Long id, FacilityStructure structure, FacilityCondition condition) {
        Building item = getWritable(id);
        Profile before = Profile.of(item);
        if (structure != null) {
            item.setStructure(structure);
        }
        if (condition != null) {
            item.setCondition(condition);
        }
        cascadeStructure(item, before.structure());
        return item;
    }

    private static boolean present(IdRef ref) {
        return ref != null && ref.id() != null;
    }

    private CampusScope campusScope;

    @Autowired
    void setCampusScope(CampusScope campusScope) {
        this.campusScope = campusScope;
    }

    @Override
    protected CampusRule<Building> campusRule() {
        return campusScope.buildings();
    }
}
