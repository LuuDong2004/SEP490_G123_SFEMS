package com.g123.sfems.module.security.rowlevel.service;

import com.g123.sfems.shared.security.rowlevel.RowLevelContextProvider;
import com.g123.sfems.shared.security.rowlevel.RowLevelPrincipal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Các khoá ngữ cảnh dùng trong chính sách phạm vi dòng. Thêm khoá mới là thêm một bean cùng dạng.
 * Giá trị lấy từ {@link RowLevelPrincipal}, không được truy vấn CSDL vì chạy ở mọi danh sách.
 */
@Configuration
public class RowLevelContextProviders {

    @Bean
    RowLevelContextProvider currentUserId() {
        return provider("user.id", Long.class, principal -> principal.userId());
    }

    /** Trường của người đang gọi. Null khi tài khoản không thuộc trường nào, khi đó phép so ra UNKNOWN và không thấy dòng nào. */
    @Bean
    RowLevelContextProvider currentSchoolId() {
        return provider("user.schoolId", Long.class, RowLevelPrincipal::schoolId);
    }

    /** Cơ sở mà tài khoản trường bị giới hạn, null là cả trường. Dữ liệu phòng, thiết bị còn lọc qua {@code CampusScope}. */
    @Bean
    RowLevelContextProvider currentCampusId() {
        return provider("user.campusId", Long.class, RowLevelPrincipal::campusId);
    }

    /**
     * Cơ quan quản lý của tài khoản, so với {@code schools.departmentOfEducation.id}. Null với tài khoản trường và quản trị,
     * khi đó phép so ra UNKNOWN và bị từ chối.
     */
    @Bean
    RowLevelContextProvider currentManagingBodyId() {
        return provider("user.managingBodyId", Long.class, RowLevelPrincipal::managingBodyId);
    }

    /** Là một tập nên chỉ dùng được với {@code in} và {@code notIn}. */
    @Bean
    RowLevelContextProvider currentRoleCodes() {
        return new RowLevelContextProvider() {
            @Override
            public String key() {
                return "user.roleCodes";
            }

            @Override
            public Class<?> type() {
                return String.class;
            }

            @Override
            public boolean isCollection() {
                return true;
            }

            @Override
            public Object resolve(RowLevelPrincipal principal) {
                return Set.copyOf(principal.roleCodes());
            }
        };
    }

    /** Ngày hiện tại theo máy chủ, không nhận từ trình duyệt vì múi giờ có thể khác. */
    @Bean
    RowLevelContextProvider today() {
        return provider("today", LocalDate.class, principal -> LocalDate.now());
    }

    @Bean
    RowLevelContextProvider now() {
        return provider("now", Instant.class, principal -> Instant.now());
    }

    private static RowLevelContextProvider provider(
            String key, Class<?> type, java.util.function.Function<RowLevelPrincipal, Object> resolve) {

        return new RowLevelContextProvider() {
            @Override
            public String key() {
                return key;
            }

            @Override
            public Class<?> type() {
                return type;
            }

            @Override
            public Object resolve(RowLevelPrincipal principal) {
                return resolve.apply(principal);
            }
        };
    }
}
