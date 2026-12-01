package threads.tech.service.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class AuditTriggerInitializer implements ApplicationRunner {

    private static final Map<String, String> AUDITED_TABLES = new LinkedHashMap<>();

    static {
        AUDITED_TABLES.put("users", "USER");
        AUDITED_TABLES.put("user_addresses", "USER");
        AUDITED_TABLES.put("roles", "USER");
        AUDITED_TABLES.put("categories", "CATEGORY");
        AUDITED_TABLES.put("brands", "BRAND");
        AUDITED_TABLES.put("products", "PRODUCT");
        AUDITED_TABLES.put("product_variants", "PRODUCT");
        AUDITED_TABLES.put("product_images", "PRODUCT");
        AUDITED_TABLES.put("product_reviews", "PRODUCT");
        AUDITED_TABLES.put("coupons", "COUPON");
        AUDITED_TABLES.put("coupon_usages", "COUPON");
        AUDITED_TABLES.put("orders", "ORDER");
        AUDITED_TABLES.put("order_items", "ORDER");
        AUDITED_TABLES.put("order_status_histories", "ORDER");
        AUDITED_TABLES.put("payments", "PAYMENT");
        AUDITED_TABLES.put("shipping_methods", "SHIPPING");
        AUDITED_TABLES.put("inventory_receipts", "INVENTORY");
        AUDITED_TABLES.put("inventory_receipt_items", "INVENTORY");
        AUDITED_TABLES.put("admin_notification_settings", "SETTINGS");
    }

    private static final Set<String> IGNORED_DIFF_COLUMNS = Set.of(
            "created_at", "updated_at", "suspicious_count"
    );

    private static final Set<String> SENSITIVE_COLUMNS = Set.of(
            "password_hash"
    );

    private static final Set<String> BINARY_TYPES = Set.of(
            "blob", "longblob", "mediumblob", "tinyblob", "binary", "varbinary"
    );

    private final DataSource dataSource;

    @Override
    public void run(ApplicationArguments args) {
        try (Connection conn = dataSource.getConnection()) {
            String product = conn.getMetaData().getDatabaseProductName();
            if (product == null || (!product.toLowerCase(Locale.ROOT).contains("mariadb")
                    && !product.toLowerCase(Locale.ROOT).contains("mysql"))) {
                log.info("Bỏ qua khởi tạo trigger audit vì DB không phải MariaDB/MySQL: {}", product);
                return;
            }

            int installed = 0;
            for (Map.Entry<String, String> entry : AUDITED_TABLES.entrySet()) {
                String table = entry.getKey();
                String module = entry.getValue();
                List<ColumnMeta> columns = loadColumns(conn, table);
                if (columns.isEmpty()) {
                    continue;
                }
                installTriggersForTable(conn, table, module, columns);
                installed++;
            }
            log.info("Đã cài đặt trigger audit (INSERT/UPDATE/DELETE) cho {} bảng.", installed);
        } catch (Exception ex) {
            log.error("Không thể khởi tạo trigger audit trong MariaDB: {}", ex.getMessage(), ex);
        }
    }

    private List<ColumnMeta> loadColumns(Connection conn, String tableName) throws SQLException {
        List<ColumnMeta> cols = new ArrayList<>();
        String sql = """
                SELECT COLUMN_NAME, DATA_TYPE
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
                ORDER BY ORDINAL_POSITION
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    cols.add(new ColumnMeta(
                            rs.getString("COLUMN_NAME"),
                            rs.getString("DATA_TYPE")
                    ));
                }
            }
        }
        return cols;
    }

    private void installTriggersForTable(Connection conn, String table, String module, List<ColumnMeta> columns) throws SQLException {
        String idCol = columns.stream()
                .map(ColumnMeta::name)
                .filter("id"::equalsIgnoreCase)
                .findFirst()
                .orElse(columns.get(0).name());

        List<ColumnMeta> snapshotCols = columns.stream()
                .filter(c -> !IGNORED_DIFF_COLUMNS.contains(c.name().toLowerCase(Locale.ROOT)))
                .toList();
        if (snapshotCols.isEmpty()) {
            snapshotCols = columns;
        }

        try (Statement st = conn.createStatement()) {
            String aiName = "trg_audit_" + table + "_ai";
            String auName = "trg_audit_" + table + "_au";
            String adName = "trg_audit_" + table + "_ad";

            st.execute("DROP TRIGGER IF EXISTS `" + aiName + "`");
            st.execute(buildInsertTrigger(aiName, table, module, idCol, snapshotCols));

            st.execute("DROP TRIGGER IF EXISTS `" + auName + "`");
            st.execute(buildUpdateTrigger(auName, table, module, idCol, snapshotCols));

            st.execute("DROP TRIGGER IF EXISTS `" + adName + "`");
            st.execute(buildDeleteTrigger(adName, table, module, idCol, snapshotCols));
        }
    }

    private String buildTimestampExpr() {
        long offsetMinutes = ZoneId.systemDefault().getRules().getOffset(Instant.now()).getTotalSeconds() / 60;
        return "DATE_ADD(UTC_TIMESTAMP(6), INTERVAL " + offsetMinutes + " MINUTE)";
    }

    private String buildInsertTrigger(String triggerName, String table, String module, String idCol, List<ColumnMeta> cols) {
        String jsonArgs = buildJsonObjectArgs("NEW", cols);
        String tsExpr = buildTimestampExpr();
        return """
                CREATE TRIGGER `%s`
                AFTER INSERT ON `%s`
                FOR EACH ROW
                BEGIN
                    INSERT INTO `audit_logs` (
                        `created_at`, `user_id`, `actor_email`, `actor_name`, `actor_role`,
                        `module`, `action`, `status`, `suspicious`,
                        `target_table`, `target_id`, `details`, `old_values`, `new_values`
                    ) VALUES (
                        %s,
                        @audit_user_id,
                        @audit_actor_email,
                        COALESCE(@audit_actor_name, IF(@audit_user_id IS NOT NULL, @audit_actor_email, 'Hệ thống')),
                        COALESCE(@audit_actor_role, 'SYSTEM'),
                        '%s',
                        'INSERT',
                        'SUCCESS',
                        0,
                        '%s',
                        CAST(NEW.`%s` AS CHAR),
                        CONCAT('Thêm mới %s #', CAST(NEW.`%s` AS CHAR)),
                        NULL,
                        JSON_OBJECT(%s)
                    );
                END
                """.formatted(triggerName, table, tsExpr, module, table, idCol, table, idCol, jsonArgs);
    }

    private String buildUpdateTrigger(String triggerName, String table, String module, String idCol, List<ColumnMeta> cols) {
        String tsExpr = buildTimestampExpr();
        StringBuilder diffChecks = new StringBuilder();
        for (ColumnMeta col : cols) {
            String c = col.name();
            String oldExpr = columnExpr("OLD", col);
            String newExpr = columnExpr("NEW", col);
            diffChecks.append("""
                        IF NOT (OLD.`%s` <=> NEW.`%s`) THEN
                            SET v_old = JSON_SET(v_old, '$.%s', %s);
                            SET v_new = JSON_SET(v_new, '$.%s', %s);
                            SET v_changed = v_changed + 1;
                        END IF;
                    """.formatted(c, c, c, oldExpr, c, newExpr));
        }

        return """
                CREATE TRIGGER `%s`
                AFTER UPDATE ON `%s`
                FOR EACH ROW
                BEGIN
                    DECLARE v_old LONGTEXT DEFAULT '{}';
                    DECLARE v_new LONGTEXT DEFAULT '{}';
                    DECLARE v_changed INT DEFAULT 0;
                %s
                    IF v_changed > 0 THEN
                        INSERT INTO `audit_logs` (
                            `created_at`, `user_id`, `actor_email`, `actor_name`, `actor_role`,
                            `module`, `action`, `status`, `suspicious`,
                            `target_table`, `target_id`, `details`, `old_values`, `new_values`
                        ) VALUES (
                            %s,
                            @audit_user_id,
                            @audit_actor_email,
                            COALESCE(@audit_actor_name, IF(@audit_user_id IS NOT NULL, @audit_actor_email, 'Hệ thống')),
                            COALESCE(@audit_actor_role, 'SYSTEM'),
                            '%s',
                            'UPDATE',
                            'SUCCESS',
                            0,
                            '%s',
                            CAST(NEW.`%s` AS CHAR),
                            CONCAT('Cập nhật %s #', CAST(NEW.`%s` AS CHAR), ' (', v_changed, ' trường)'),
                            v_old,
                            v_new
                        );
                    END IF;
                END
                """.formatted(triggerName, table, diffChecks.toString(), tsExpr, module, table, idCol, table, idCol);
    }

    private String buildDeleteTrigger(String triggerName, String table, String module, String idCol, List<ColumnMeta> cols) {
        String jsonArgs = buildJsonObjectArgs("OLD", cols);
        String tsExpr = buildTimestampExpr();
        return """
                CREATE TRIGGER `%s`
                AFTER DELETE ON `%s`
                FOR EACH ROW
                BEGIN
                    INSERT INTO `audit_logs` (
                        `created_at`, `user_id`, `actor_email`, `actor_name`, `actor_role`,
                        `module`, `action`, `status`, `suspicious`,
                        `target_table`, `target_id`, `details`, `old_values`, `new_values`
                    ) VALUES (
                        %s,
                        @audit_user_id,
                        @audit_actor_email,
                        COALESCE(@audit_actor_name, IF(@audit_user_id IS NOT NULL, @audit_actor_email, 'Hệ thống')),
                        COALESCE(@audit_actor_role, 'SYSTEM'),
                        '%s',
                        'DELETE',
                        'SUCCESS',
                        0,
                        '%s',
                        CAST(OLD.`%s` AS CHAR),
                        CONCAT('Xóa %s #', CAST(OLD.`%s` AS CHAR)),
                        JSON_OBJECT(%s),
                        NULL
                    );
                END
                """.formatted(triggerName, table, tsExpr, module, table, idCol, table, idCol, jsonArgs);
    }

    private String buildJsonObjectArgs(String rowAlias, List<ColumnMeta> cols) {
        List<String> pairs = new ArrayList<>(cols.size());
        for (ColumnMeta col : cols) {
            pairs.add("'" + col.name() + "', " + columnExpr(rowAlias, col));
        }
        return String.join(", ", pairs);
    }

    private String columnExpr(String rowAlias, ColumnMeta col) {
        String colName = col.name();
        String lowerName = colName.toLowerCase(Locale.ROOT);
        String lowerType = col.dataType() != null ? col.dataType().toLowerCase(Locale.ROOT) : "";

        if (SENSITIVE_COLUMNS.contains(lowerName)) {
            return "IF(" + rowAlias + ".`" + colName + "` IS NULL, NULL, '[REDACTED]')";
        }
        if (BINARY_TYPES.contains(lowerType)) {
            return "IF(" + rowAlias + ".`" + colName + "` IS NULL, NULL, '[BINARY]')";
        }
        if ("bit".equals(lowerType)) {
            return "CAST(" + rowAlias + ".`" + colName + "` AS UNSIGNED)";
        }
        return rowAlias + ".`" + colName + "`";
    }

    private record ColumnMeta(String name, String dataType) {}
}
