package com.g123.sfems.shared.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình kho tệp (MinIO / S3), đọc từ {@code app.storage.*}.
 *
 * @param endpoint  địa chỉ S3 API, ví dụ {@code http://localhost:9000}
 * @param accessKey khoá truy cập, đặt bằng {@code APP_STORAGE_ACCESS_KEY} khi triển khai
 * @param secretKey khoá bí mật, đặt bằng {@code APP_STORAGE_SECRET_KEY} khi triển khai
 * @param bucket    bucket chứa tệp đính kèm, tự tạo nếu chưa có
 * @param region    MinIO không dùng, nhưng để trống thì SDK sẽ hỏi region trước mỗi lần gọi
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(String endpoint, String accessKey, String secretKey, String bucket, String region) {
}
