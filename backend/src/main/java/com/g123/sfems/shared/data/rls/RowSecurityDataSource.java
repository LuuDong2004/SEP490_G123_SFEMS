package com.g123.sfems.shared.data.rls;

import com.g123.sfems.shared.security.CurrentUser;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Bọc DataSource của ứng dụng: mỗi lần mượn kết nối thì ghi phạm vi trường của người gọi vào session PostgreSQL, để
 * policy row-level security chặn cả câu SQL thuần quên lọc trường.
 *
 * <p>Luôn ghi đủ cả ba khoá để giá trị của yêu cầu trước không sót lại trên kết nối dùng lại:
 * <ul>
 * <li>{@code role}: {@value #APP_ROLE} khi bị giới hạn, còn lại là {@code none}. Phải hạ role vì RLS không áp cho
 * superuser.</li>
 * <li>{@code app.rls_mode}: {@code bypass} / {@code all} / {@code school}.</li>
 * <li>{@code app.rls_school_ids}: mảng id trường.</li>
 * </ul>
 *
 * <p>Ghi ở mức session chứ không dùng {@code SET LOCAL}, vì lúc mượn kết nối transaction chưa mở.
 * Phạm vi được tính trước khi mượn kết nối để không giữ một kết nối trong lúc chờ kết nối thứ hai.
 */
public class RowSecurityDataSource extends DelegatingDataSource {

    /** Role PostgreSQL không vượt được RLS. */
    public static final String APP_ROLE = "qltb_app";

    private static final Logger log = LoggerFactory.getLogger(RowSecurityDataSource.class);

    private static final String APPLY = "SELECT set_config('role', ?, false), set_config('app.rls_mode', ?, false),"
            + " set_config('app.rls_school_ids', ?, false)";

    private static final String ROLE_USABLE = "SELECT CASE WHEN EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '"
            + APP_ROLE + "' AND NOT rolsuper AND NOT rolbypassrls) THEN pg_has_role(session_user, '" + APP_ROLE
            + "', 'MEMBER') ELSE false END";

    private static final ThreadLocal<Boolean> RESOLVING = new ThreadLocal<>();

    private final ObjectProvider<DbRowScopeSource> scopes;
    private volatile Boolean roleUsable;

    public RowSecurityDataSource(DataSource target, ObjectProvider<DbRowScopeSource> scopes) {
        super(target);
        this.scopes = scopes;
    }

    @Override
    public Connection getConnection() throws SQLException {
        DbRowScope scope = scope();
        return applied(obtainTargetDataSource().getConnection(), scope);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        DbRowScope scope = scope();
        return applied(obtainTargetDataSource().getConnection(username, password), scope);
    }

    /**
     * Chạy {@code work} với kết nối không gắn phạm vi trường. Dùng khi nạp quyền của người gọi ({@code AuthorityCache}):
     * tính phạm vi cần quyền, nạp quyền lại cần kết nối, nếu không tách ra sẽ deadlock.
     */
    public static <T> T unscoped(Supplier<T> work) {
        Boolean previous = RESOLVING.get();
        RESOLVING.set(Boolean.TRUE);
        try {
            return work.get();
        } finally {
            if (previous == null) {
                RESOLVING.remove();
            } else {
                RESOLVING.set(previous);
            }
        }
    }

    private DbRowScope scope() {
        // Không có người dùng thì không hỏi nguồn phạm vi. Nhờ vậy Liquibase mượn kết nối lúc khởi động không bị gọi vòng.
        if (RESOLVING.get() != null || CurrentUser.id().isEmpty()) {
            return DbRowScope.bypass();
        }
        DbRowScopeSource source = scopes.getIfAvailable();
        if (source == null) {
            return DbRowScope.bypass();
        }
        return unscoped(source::current);
    }

    private Connection applied(Connection connection, DbRowScope scope) throws SQLException {
        try {
            String role = scope.restricted() && roleUsable(connection) ? APP_ROLE : "none";
            try (PreparedStatement statement = connection.prepareStatement(APPLY)) {
                statement.setString(1, role);
                statement.setString(2, scope.mode().setting());
                statement.setString(3, scope.schoolIdsLiteral());
                statement.execute();
            }
            return connection;
        } catch (SQLException | RuntimeException e) {
            // Không ghi được phạm vi thì đóng kết nối và báo lỗi, không đưa kết nối chưa lọc ra ngoài.
            connection.close();
            throw e;
        }
    }

    /**
     * Tài khoản database có chuyển được sang {@value #APP_ROLE} không, chỉ kiểm một lần. Không được thì vẫn ghi phạm vi,
     * nhưng RLS chỉ có tác dụng khi tài khoản đó không phải superuser / BYPASSRLS.
     */
    private boolean roleUsable(Connection connection) throws SQLException {
        Boolean known = roleUsable;
        if (known == null) {
            try (PreparedStatement statement = connection.prepareStatement(ROLE_USABLE);
                    ResultSet rows = statement.executeQuery()) {
                known = rows.next() && rows.getBoolean(1);
            }
            roleUsable = known;
            if (known) {
                log.info("RLS CSDL: yêu cầu bị giới hạn chạy dưới vai {}", APP_ROLE);
            } else {
                log.warn("RLS CSDL: không hạ được xuống vai {} — chính sách chỉ áp khi tài khoản CSDL không phải"
                        + " superuser / BYPASSRLS (docs/kien-truc/03, mục Lớp CSDL)", APP_ROLE);
            }
        }
        return known;
    }
}
