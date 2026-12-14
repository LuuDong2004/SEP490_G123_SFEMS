package com.g123.sfems.module.system.operations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

/** Sao lưu, khôi phục với pg_dump và pg_restore giả bằng script, không chạm tới CSDL. */
class BackupServiceTest {

    private static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");

    @TempDir(cleanup = CleanupMode.ON_SUCCESS)
    Path temp;

    private Path dir;

    @BeforeEach
    void setUp() throws IOException {
        dir = Files.createDirectory(temp.resolve("backups"));
    }

    @Test
    void hangingDumpIsStoppedAtTheLimit() throws IOException {
        BackupService service = service(hanging("pg_dump"), hanging("pg_restore"), 5);
        service.dumpTimeout = Duration.ofSeconds(1);

        BackupService.Result result = assertTimeoutPreemptively(Duration.ofSeconds(15), () -> service.run());

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("pg_dump quá");
        // Tệp dở dang mà để lại thì sẽ bị tính là bản mới nhất.
        assertThat(service.list()).isEmpty();
    }

    @Test
    void hangingRestoreIsStoppedAtTheLimit() throws IOException {
        backup("cu.dump", 1);
        BackupService service = service(dump(), hanging("pg_restore"), 5);
        service.restoreTimeout = Duration.ofSeconds(1);

        BackupService.Result result = assertTimeoutPreemptively(Duration.ofSeconds(15), () -> service.restore("cu.dump"));

        assertThat(result.success()).isFalse();
        assertThat(result.message()).contains("pg_restore quá");
    }

    /** Bản cần khôi phục là bản cũ nhất, đúng bản mà lần sao lưu trước khi khôi phục định dọn đi. */
    @Test
    void restoreKeepsTheFileBeingRestored() throws IOException {
        backup("cu-nhat.dump", 3);
        backup("cu-hon.dump", 2);
        BackupService service = service(dump(), restore(), 1);

        BackupService.Result result = service.restore("cu-nhat.dump");

        assertThat(result.message()).startsWith("Đã khôi phục từ cu-nhat.dump");
        assertThat(result.success()).isTrue();
        assertThat(dir.resolve("cu-nhat.dump")).exists();
        assertThat(dir.resolve("cu-hon.dump")).doesNotExist();
    }

    @Test
    void failedDumpReportsTheToolOutput() throws IOException {
        Path tool = script("pg_dump", "echo loi ket noi\nexit /b 1", "echo loi ket noi\nexit 1");
        assertThat(service(tool, tool, 5).run().message()).isEqualTo("pg_dump lỗi: loi ket noi");
    }

    private BackupService service(Path pgDump, Path pgRestore, int retention) {
        return new BackupService(pgDump.toString(), pgRestore.toString(), dir.toString(), retention,
                "jdbc:postgresql://localhost:5432/khong_dung", "u", "p");
    }

    private void backup(String name, int daysAgo) throws IOException {
        Path file = Files.writeString(dir.resolve(name), "x");
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(Duration.ofDays(daysAgo))));
    }

    /** Ghi tệp ở tham số {@code -f} (thứ 10) rồi thoát. */
    private Path dump() throws IOException {
        return script("pg_dump", "shift\necho x> \"%~9\"", "echo x > \"${10}\"");
    }

    /** Báo lỗi nếu không còn tệp cần khôi phục (tham số thứ 13). */
    private Path restore() throws IOException {
        return script("pg_restore", "shift\nshift\nshift\nshift\nif not exist \"%~9\" exit /b 1\nexit /b 0",
                "test -f \"${13}\"");
    }

    /** Ghi dở tệp đích rồi treo 60 giây. */
    private Path hanging(String name) throws IOException {
        return script(name, "shift\nif \"%~8\"==\"-f\" echo x> \"%~9\"\nping -n 60 127.0.0.1",
                "[ \"$9\" = -f ] && echo x > \"${10}\"\nsleep 60");
    }

    private Path script(String name, String windows, String unix) throws IOException {
        Path file = temp.resolve(WINDOWS ? name + ".cmd" : name);
        Files.writeString(file, WINDOWS ? "@echo off\r\n" + windows.replace("\n", "\r\n") + "\r\n"
                : "#!/bin/sh\n" + unix + "\n");
        file.toFile().setExecutable(true);
        return file;
    }
}
