package com.g123.sfems.module.system.operations;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Sao lưu cơ sở dữ liệu bằng {@code pg_dump -Fc}. Dùng công cụ của PostgreSQL để bản sao lưu có đủ sequence, ràng buộc, chỉ mục.
 *
 * <p>Khôi phục ({@link #restore}) sao lưu bản hiện tại trước rồi chạy {@code pg_restore} trong một giao dịch, lỗi giữa chừng thì
 * dữ liệu giữ nguyên. Khôi phục xong phải khởi động lại ứng dụng để nạp lại bộ đệm và chạy Liquibase.
 *
 * <p>Giữ {@code app.backup.retention} bản mới nhất. Thư mục sao lưu nên nằm ở ổ khác máy chủ ứng dụng.
 */
@Service
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    // Phần sau tên CSDL ghi rõ (?:\?.*)? thay cho .* để hai đoạn không chồng nhau, tránh thử lui chậm.
    private static final Pattern JDBC = Pattern.compile("jdbc:postgresql://([^:/]+)(?::(\\d+))?/([^?]+)(?:\\?.*)?");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    public record BackupFile(String name, long size, Instant createdAt) {
    }

    public record Result(boolean success, String file, long size, long millis, String message) {
    }

    /** Tên tệp sao lưu hợp lệ, không có thư mục hay "..", vì tên được đưa vào đường dẫn và dòng lệnh. */
    private static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9._-]+\\.dump");

    private final String pgDump;
    private final String pgRestore;
    private final Path dir;
    private final int retention;
    private final String url;
    private final String username;
    private final String password;
    private final ReentrantLock running = new ReentrantLock();
    // Không để private để test rút ngắn được.
    Duration dumpTimeout = Duration.ofMinutes(30);
    Duration restoreTimeout = Duration.ofMinutes(60);

    public BackupService(@Value("${app.backup.pg-dump:pg_dump}") String pgDump,
            @Value("${app.backup.pg-restore:}") String pgRestore,
            @Value("${app.backup.dir:./backups}") String dir,
            @Value("${app.backup.retention:14}") int retention,
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        this.pgDump = pgDump;
        // Không khai riêng thì coi pg_restore nằm cạnh pg_dump.
        this.pgRestore = pgRestore == null || pgRestore.isBlank() ? pgDump.replace("pg_dump", "pg_restore") : pgRestore;
        this.dir = Path.of(dir).toAbsolutePath().normalize();
        this.retention = Math.max(retention, 1);
        this.url = url;
        this.username = username;
        this.password = password;
    }

    public Path directory() {
        return dir;
    }

    public List<BackupFile> list() {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> p.getFileName().toString().endsWith(".dump"))
                    .map(p -> {
                        File f = p.toFile();
                        return new BackupFile(f.getName(), f.length(), Instant.ofEpochMilli(f.lastModified()));
                    })
                    .sorted(Comparator.comparing(BackupFile::createdAt).reversed())
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Chạy một lần sao lưu. Đang có lần khác chạy thì từ chối, không xếp hàng. */
    public Result run() {
        return run(null);
    }

    /** @param keep tên bản không được dọn dù đã cũ, null nếu không có */
    private Result run(String keep) {
        if (!running.tryLock()) {
            return new Result(false, null, 0, 0, "Đang có một lần sao lưu khác chạy");
        }
        long started = System.currentTimeMillis();
        try {
            Matcher m = JDBC.matcher(url);
            if (!m.matches()) {
                return new Result(false, null, 0, 0, "Không đọc được địa chỉ cơ sở dữ liệu: " + url);
            }
            Files.createDirectories(dir);
            Path target = dir.resolve("qltb-" + LocalDateTime.now().format(STAMP) + ".dump");
            List<String> command = new ArrayList<>(List.of(pgDump, "-h", m.group(1), "-p",
                    m.group(2) == null ? "5432" : m.group(2), "-U", username, "-Fc", "--no-owner", "-f",
                    target.toString(), m.group(3)));
            ProcessBuilder pb = new ProcessBuilder(command).redirectErrorStream(true);
            // Truyền mật khẩu qua biến môi trường, vì ai liệt kê tiến trình trên máy cũng đọc được dòng lệnh.
            pb.environment().put("PGPASSWORD", password);
            Finished finished = execute(pb, dumpTimeout);
            if (finished == null) {
                Files.deleteIfExists(target);
                return new Result(false, null, 0, System.currentTimeMillis() - started, "pg_dump quá 30 phút");
            }
            if (finished.exitCode() != 0) {
                Files.deleteIfExists(target);
                log.error("Sao lưu thất bại: {}", finished.output());
                return new Result(false, null, 0, System.currentTimeMillis() - started,
                        "pg_dump lỗi: " + finished.output().strip());
            }
            prune(keep);
            long size = Files.size(target);
            log.info("Đã sao lưu {} ({} byte)", target, size);
            return new Result(true, target.getFileName().toString(), size, System.currentTimeMillis() - started,
                    "Đã sao lưu");
        } catch (IOException e) {
            return new Result(false, null, 0, System.currentTimeMillis() - started,
                    "Không chạy được pg_dump (" + pgDump + "): " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(false, null, 0, System.currentTimeMillis() - started, "Bị ngắt");
        } finally {
            running.unlock();
        }
    }

    /** Khôi phục từ một bản trong thư mục sao lưu. Không sao lưu được bản hiện tại thì không khôi phục. */
    public Result restore(String fileName) {
        if (fileName == null || !FILE_NAME.matcher(fileName).matches()) {
            return new Result(false, null, 0, 0, "Tên bản sao lưu không hợp lệ");
        }
        Path source = dir.resolve(fileName).normalize();
        if (!source.startsWith(dir) || !Files.isRegularFile(source)) {
            return new Result(false, null, 0, 0, "Không có bản sao lưu " + fileName);
        }
        Result safety = run(fileName);
        if (!safety.success()) {
            return new Result(false, null, 0, 0, "Chưa khôi phục: không sao lưu được bản hiện tại — " + safety.message());
        }
        if (!running.tryLock()) {
            return new Result(false, null, 0, 0, "Đang có một lần sao lưu / khôi phục khác chạy");
        }
        long started = System.currentTimeMillis();
        try {
            Matcher m = JDBC.matcher(url);
            if (!m.matches()) {
                return new Result(false, null, 0, 0, "Không đọc được địa chỉ cơ sở dữ liệu: " + url);
            }
            List<String> command = List.of(pgRestore, "-h", m.group(1), "-p", m.group(2) == null ? "5432" : m.group(2),
                    "-U", username, "-d", m.group(3), "--clean", "--if-exists", "--no-owner", "--single-transaction",
                    source.toString());
            ProcessBuilder pb = new ProcessBuilder(command).redirectErrorStream(true);
            pb.environment().put("PGPASSWORD", password);
            Finished finished = execute(pb, restoreTimeout);
            if (finished == null) {
                return new Result(false, null, 0, System.currentTimeMillis() - started, "pg_restore quá 60 phút");
            }
            if (finished.exitCode() != 0) {
                log.error("Khôi phục {} thất bại: {}", fileName, finished.output());
                return new Result(false, null, 0, System.currentTimeMillis() - started,
                        "pg_restore lỗi (cơ sở dữ liệu giữ nguyên): " + finished.output().strip());
            }
            log.warn("Đã khôi phục cơ sở dữ liệu từ {} — bản trước khi khôi phục: {}", fileName, safety.file());
            return new Result(true, fileName, Files.size(source), System.currentTimeMillis() - started,
                    "Đã khôi phục từ " + fileName + ". Bản trước khi khôi phục: " + safety.file()
                            + ". Khởi động lại máy chủ ứng dụng để nạp lại bộ đệm.");
        } catch (IOException e) {
            return new Result(false, null, 0, System.currentTimeMillis() - started,
                    "Không chạy được pg_restore (" + pgRestore + "): " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(false, null, 0, System.currentTimeMillis() - started, "Bị ngắt");
        } finally {
            running.unlock();
        }
    }

    /** Một lệnh đã chạy xong. */
    private record Finished(int exitCode, String output) {
    }

    /**
     * Chạy lệnh, trả null nếu quá giờ và đã bị dừng. Kết quả in ra được ghi vào tệp tạm, vì đọc thẳng từ tiến trình thì chờ tới
     * khi tiến trình kết thúc nên giới hạn thời gian không có tác dụng.
     */
    private static Finished execute(ProcessBuilder pb, Duration timeout) throws IOException, InterruptedException {
        Path output = Files.createTempFile("sfems-backup-", ".log");
        try {
            Process process = pb.redirectOutput(output.toFile()).start();
            try {
                if (process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                    // Không dùng readString vì công cụ có thể in chữ theo bảng mã của Windows, readString sẽ ném lỗi.
                    return new Finished(process.exitValue(), new String(Files.readAllBytes(output), StandardCharsets.UTF_8));
                }
                return null;
            } finally {
                if (process.isAlive()) {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
                }
            }
        } finally {
            try {
                Files.deleteIfExists(output);
            } catch (IOException e) {
                log.debug("Chưa xoá được tệp tạm {}", output);
            }
        }
    }

    private void prune(String keep) {
        List<BackupFile> files = list();
        for (int i = retention; i < files.size(); i++) {
            if (files.get(i).name().equals(keep)) {
                continue;
            }
            try {
                Files.deleteIfExists(dir.resolve(files.get(i).name()));
            } catch (IOException e) {
                log.warn("Không xoá được bản sao lưu cũ {}", files.get(i).name());
            }
        }
    }
}
