package threads.tech.dto.response.admin;

import java.util.List;

public record AdminSettingsResponse(
        boolean notifyNewOrders,
        boolean notifyLowStock,
        int lowStockThreshold,
        boolean notifyDailyReport,
        String dailyReportTime,
        boolean notifySuspiciousAudit,
        boolean notifyAuditLogs,
        List<RecipientDto> recipients
) {
    public record RecipientDto(
            String type,
            String target,
            boolean enabled
    ) {}
}
