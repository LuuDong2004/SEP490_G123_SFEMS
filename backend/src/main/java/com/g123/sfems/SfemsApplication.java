package com.g123.sfems;

import com.g123.sfems.shared.data.SecuredRepositoryImpl;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Điểm khởi động ứng dụng. {@link EnableJpaRepositories} chỉ để khai lớp gốc {@link SecuredRepositoryImpl}, lớp này thêm các hàm ghi
 * cho {@link com.g123.sfems.shared.data.SecuredRepository}. Đã khai annotation này thì phải khai cả {@code basePackages}.
 */
@SpringBootApplication
@EnableJpaRepositories(
        basePackages = "com.g123.sfems",
        repositoryBaseClass = SecuredRepositoryImpl.class)
public class SfemsApplication {

    /** Múi giờ nghiệp vụ, dùng cho ngày chứng từ, năm trong mã thiết bị và lịch chạy tác vụ. */
    public static final String ZONE = "Asia/Ho_Chi_Minh";

    public static void main(String[] args) {
        // Đặt trước khi Spring khởi động. Máy chủ thường chạy giờ UTC nên từ 0 đến 7 giờ sáng LocalDate.now() còn là hôm
        // qua. pgjdbc cũng lấy múi giờ này cho phiên CSDL nên CURRENT_DATE trong SQL cùng ngày với Java.
        TimeZone.setDefault(TimeZone.getTimeZone(ZONE));
        SpringApplication.run(SfemsApplication.class, args);
    }

}
