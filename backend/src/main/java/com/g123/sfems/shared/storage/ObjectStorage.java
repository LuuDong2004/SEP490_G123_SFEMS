package com.g123.sfems.shared.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import java.io.InputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Lưu nội dung tệp trong MinIO, database chỉ giữ khoá của tệp. Hai nơi không chung transaction nên phải đúng thứ tự:
 * <ul>
 * <li>Ghi: đẩy tệp lên trước rồi mới lưu dòng, rollback thì {@link #putInTransaction} xoá tệp vừa đẩy. Tệp lớn thì
 * {@link #put} ngoài transaction để không giữ kết nối database, lưu dòng thất bại thì gọi {@link #discard}.</li>
 * <li>Xoá: xoá dòng trước, xoá tệp sau khi commit ({@link #deleteAfterCommit}).</li>
 * </ul>
 * Xoá tệp lỗi thì chỉ ghi log. Bucket được kiểm ở lần dùng đầu để MinIO chưa chạy thì ứng dụng vẫn khởi động được.
 */
@Component
@EnableConfigurationProperties(StorageProperties.class)
public class ObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(ObjectStorage.class);
    /** Kích thước phần nhỏ nhất MinIO cho phép (5 MB). */
    private static final long PART_SIZE = 5L * 1024 * 1024;

    private final MinioClient client;
    private final String bucket;
    private volatile boolean bucketReady;

    public ObjectStorage(StorageProperties props) {
        MinioClient.Builder builder = MinioClient.builder()
                .endpoint(props.endpoint())
                .credentials(props.accessKey(), props.secretKey());
        if (props.region() != null && !props.region().isBlank()) {
            builder.region(props.region());
        }
        this.client = builder.build();
        this.bucket = props.bucket();
    }

    public void put(String key, InputStream content, long size, String contentType) {
        ensureBucket();
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket).object(key)
                    .stream(content, size, size < 0 ? PART_SIZE : -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            throw new StorageException("Không lưu được tệp vào kho lưu trữ", e);
        }
    }

    /** Như {@link #put}, và xoá tệp nếu transaction hiện tại rollback. */
    public void putInTransaction(String key, InputStream content, long size, String contentType) {
        put(key, content, size, contentType);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        deleteQuietly(key);
                    }
                }
            });
        }
    }

    /**
     * Xoá một tệp ngay, lỗi chỉ ghi log. Dùng khi đã {@link #put} ngoài transaction mà không lưu được dòng trỏ tới nó.
     */
    public void discard(String key) {
        if (key != null) {
            deleteQuietly(key);
        }
    }

    /** Luồng đọc nội dung, nơi gọi phải đóng. */
    public InputStream get(String key) {
        ensureBucket();
        try {
            return client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception e) {
            throw new StorageException("Không đọc được tệp từ kho lưu trữ", e);
        }
    }

    /** Xoá tệp khi transaction hiện tại commit, không có transaction thì xoá ngay. */
    public void deleteAfterCommit(String key) {
        if (key == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteQuietly(key);
                }
            });
        } else {
            deleteQuietly(key);
        }
    }

    private void deleteQuietly(String key) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception e) {
            log.warn("Không xoá được đối tượng {} khỏi bucket {} — để lại mồ côi", key, bucket, e);
        }
    }

    private void ensureBucket() {
        if (bucketReady) {
            return;
        }
        synchronized (this) {
            if (bucketReady) {
                return;
            }
            try {
                if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
                    client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                    log.info("Đã tạo bucket {}", bucket);
                }
                bucketReady = true;
            } catch (Exception e) {
                throw new StorageException("Kho lưu trữ tệp không truy cập được", e);
            }
        }
    }

    /** Lỗi khi truy cập kho tệp, {@code ApiExceptionHandler} trả 503. */
    public static class StorageException extends RuntimeException {
        public StorageException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
