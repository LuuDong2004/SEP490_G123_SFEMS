package com.g123.sfems.domain.catalog.subject;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.LinkedHashSet;
import java.util.Set;
import org.hibernate.annotations.BatchSize;

/** Môn học, kèm các cấp học mà môn được dạy và ở mỗi cấp là bắt buộc hay tự chọn. */
@Entity
@Table(name = "subjects")
public class Subject extends CatalogEntity {

    /** Mã môn theo chương trình dạy học (ví dụ 22), khác với mã danh mục. */
    @Column(name = "teaching_code", length = 32)
    private String teachingCode;

    /**
     * Các cấp học mà môn được dạy. Gỡ một cấp khỏi danh sách là xoá dòng đó ({@code orphanRemoval}).
     * Phải là {@code Set}: tổ bộ môn cũng nạp EAGER danh sách môn, hai {@code List} EAGER lồng nhau sẽ gây
     * {@code MultipleBagFetchException}.
     */
    @OneToMany(mappedBy = "subject", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.EAGER)
    @OrderBy("sortOrder ASC, id ASC")
    @BatchSize(size = 100)
    private Set<SubjectEducationLevel> educationLevels = new LinkedHashSet<>();

    public String getTeachingCode() {
        return teachingCode;
    }

    public void setTeachingCode(String teachingCode) {
        this.teachingCode = teachingCode;
    }

    /**
     * Tập Hibernate đang theo dõi, sửa trực tiếp trên đây. Gán tập mới sẽ làm {@code orphanRemoval} báo lỗi lúc flush.
     */
    public Set<SubjectEducationLevel> getEducationLevels() {
        return educationLevels;
    }
}
