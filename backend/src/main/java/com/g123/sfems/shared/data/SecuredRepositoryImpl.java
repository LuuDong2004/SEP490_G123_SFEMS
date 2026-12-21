package com.g123.sfems.shared.data;

import jakarta.persistence.EntityManager;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lớp nền của mọi repository, đăng ký qua {@code @EnableJpaRepositories(repositoryBaseClass = ...)}.
 * Chỉ cung cấp ba hàm ghi mà {@link SecuredRepository} khai. Không xử lý phân quyền ở đây: lọc nằm ở
 * {@code Specification}, kiểm ghi nằm ở service.
 */
public class SecuredRepositoryImpl<T, ID> extends SimpleJpaRepository<T, ID> {

    public SecuredRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
    }

    @Transactional
    public <S extends T> S persist(S entity) {
        return save(entity);
    }

    @Transactional
    public void remove(T entity) {
        delete(entity);
    }
}
