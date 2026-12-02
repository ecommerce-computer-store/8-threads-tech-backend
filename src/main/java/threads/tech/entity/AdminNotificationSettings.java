package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.persistence.BaseEntity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "admin_notification_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminNotificationSettings extends BaseEntity {

    @Builder.Default
    @Column(name = "notify_new_orders", nullable = false)
    private boolean notifyNewOrders = true;

    @Builder.Default
    @Column(name = "notify_low_stock", nullable = false)
    private boolean notifyLowStock = true;

    @Builder.Default
    @Column(name = "low_stock_threshold", nullable = false)
    private int lowStockThreshold = 5;

    @Builder.Default
    @Column(name = "notify_daily_report", nullable = false)
    private boolean notifyDailyReport = false;

    @Builder.Default
    @Column(name = "daily_report_time", nullable = false, length = 5)
    private String dailyReportTime = "22:00";

    @Builder.Default
    @Column(name = "notify_suspicious_audit", nullable = false)
    private boolean notifySuspiciousAudit = true;

    @Builder.Default
    @Column(name = "notify_audit_logs", nullable = false)
    private boolean notifyAuditLogs = false;

    @Column(name = "last_daily_report_date")
    private LocalDate lastDailyReportDate;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "admin_notification_recipients",
            joinColumns = @JoinColumn(name = "settings_id")
    )
    @OrderColumn(name = "sort_order")
    @Builder.Default
    private List<NotificationRecipient> recipients = new ArrayList<>();

    @Embeddable
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class NotificationRecipient {
        @Column(name = "channel_type", nullable = false, length = 20)
        private String type; // EMAIL | TELEGRAM

        @Column(name = "target", nullable = false, length = 255)
        private String target;

        @Column(name = "enabled", nullable = false)
        private boolean enabled = true;
    }
}
