package com.g123.sfems.module.catalog.base;

import com.g123.sfems.domain.catalog.base.CatalogEntity;
import com.g123.sfems.shared.data.SecuredRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * Repository chung cho các danh mục kế thừa {@link CatalogEntity}.
 * {@link #findByCodeIgnoreCase} không lọc theo phạm vi dòng vì mã là duy nhất trên toàn bảng.
 */
@NoRepositoryBean
public interface CatalogRepository<T extends CatalogEntity> extends SecuredRepository<T, Long> {

    Optional<T> findByCodeIgnoreCase(String code);

    /**
     * Các dòng trùng tên, không phân biệt hoa thường, trên toàn bảng. Trả danh sách vì dữ liệu cũ có thể đã trùng sẵn.
     */
    List<T> findByNameIgnoreCase(String name);
}
