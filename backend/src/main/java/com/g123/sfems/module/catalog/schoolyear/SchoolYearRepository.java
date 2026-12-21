package com.g123.sfems.module.catalog.schoolyear;

import com.g123.sfems.domain.catalog.schoolyear.SchoolYear;
import com.g123.sfems.module.catalog.base.CatalogRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập danh mục năm học. */
public interface SchoolYearRepository extends CatalogRepository<SchoolYear> {

    /**
     * Bỏ cờ hiện hành của mọi năm học trừ {@code keepId}. Không lọc phạm vi dòng vì cả hệ thống chỉ có một năm hiện hành.
     * Không dùng {@code clearAutomatically}, vì nó tách luôn bản ghi service đang sửa và lần ghi sau sẽ không tới database.
     */
    @Modifying
    @Query("update SchoolYear s set s.current = false where s.current = true and s.id <> :keepId")
    int clearCurrentExcept(@Param("keepId") Long keepId);

    /** Năm học chứa một ngày, năm mới nhất trước. */
    @Query("select s from SchoolYear s where :day between s.startDate and s.endDate order by s.startDate desc")
    List<SchoolYear> containing(@Param("day") LocalDate day);

    /** Các năm học khác {@code selfId} có khoảng ngày chồng lên {@code [start, end]}. */
    @Query("select s from SchoolYear s where s.id <> :selfId and s.startDate <= :end and s.endDate >= :start")
    List<SchoolYear> overlapping(@Param("selfId") Long selfId, @Param("start") LocalDate start, @Param("end") LocalDate end);

    /** Năm học đang mang cờ hiện hành, tối đa một nhờ unique index. */
    @Query("select s from SchoolYear s where s.current = true")
    List<SchoolYear> currentYears();
}
