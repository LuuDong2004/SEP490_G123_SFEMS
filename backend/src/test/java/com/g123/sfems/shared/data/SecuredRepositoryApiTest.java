package com.g123.sfems.shared.data;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.g123.sfems.module.organization.school.repo.SchoolRepository;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.domain.Specification;

/**
 * {@link SecuredRepository} không được có hàm đọc nào bỏ qua phạm vi dữ liệu, ví dụ {@code findById} hay
 * {@code findAll()} không tham số. Kiểm bằng reflection, ai đổi sang kế thừa {@code JpaRepository} thì test báo lỗi.
 */
class SecuredRepositoryApiTest {

    /**
     * Các hàm đọc không nhận phạm vi. {@code findAll()} kiểm riêng theo số tham số vì {@code findAll(Specification)}
     * hợp lệ.
     */
    private static final List<String> FORBIDDEN = List.of(
            "findById", "findAllById", "getReferenceById", "getById", "getOne", "existsById");

    @Test
    @DisplayName("T11: a row-level repository has no unscoped read method to call by mistake")
    void unscopedReadsDoNotExist() {
        List<String> names = Arrays.stream(SchoolRepository.class.getMethods())
                .map(Method::getName)
                .toList();

        for (String forbidden : FORBIDDEN) {
            assertFalse(names.contains(forbidden),
                    "SchoolRepository exposes %s, which reads rows without a scope".formatted(forbidden));
        }
    }

    @Test
    @DisplayName("T11: findAll() with no argument does not exist, but findAll(Specification) does")
    void onlyTheScopedFindAllSurvives() {
        boolean unscoped = Arrays.stream(SchoolRepository.class.getMethods())
                .anyMatch(method -> method.getName().equals("findAll") && method.getParameterCount() == 0);
        assertFalse(unscoped, "SchoolRepository exposes findAll(), which reads every row");

        boolean scoped = Arrays.stream(SchoolRepository.class.getMethods())
                .anyMatch(method -> method.getName().equals("findAll")
                        && method.getParameterCount() >= 1
                        && method.getParameterTypes()[0] == Specification.class);
        assertTrue(scoped, "SchoolRepository must still be able to read through a Specification");
    }

    @Test
    @DisplayName("count() is absent too — a total is a read, and an unscoped total leaks the size of the table")
    void unscopedCountDoesNotExist() {
        boolean unscoped = Arrays.stream(SchoolRepository.class.getMethods())
                .anyMatch(method -> method.getName().equals("count") && method.getParameterCount() == 0);
        assertFalse(unscoped, "SchoolRepository exposes count(), which counts rows the caller cannot see");
    }

    @Test
    @DisplayName("The three write methods are still there, or the repository would be useless")
    void writesAreStillAvailable() {
        List<String> names = Arrays.stream(SchoolRepository.class.getMethods())
                .map(Method::getName)
                .toList();

        assertTrue(names.contains("persist"));
        assertTrue(names.contains("remove"));
        // Luồng tạo mới cần flush() để bản ghi có id và các giá trị @PrePersist trước khi kiểm WITH CHECK.
        assertTrue(names.contains("flush"));
    }
}
