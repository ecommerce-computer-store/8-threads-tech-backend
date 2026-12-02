package threads.tech.dto.request.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public record UpdateAdminSettingsRequest(
        boolean notifyNewOrders,
        boolean notifyLowStock,
        @Min(value = 1, message = "Ngưỡng tồn kho phải lớn hơn hoặc bằng 1")
        int lowStockThreshold,
        boolean notifyDailyReport,
        @NotNull(message = "Giờ gửi báo cáo không được để trống")
        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Giờ gửi báo cáo phải có định dạng HH:mm")
        String dailyReportTime,
        boolean notifySuspiciousAudit,
        boolean notifyAuditLogs,
        @NotNull List<@Valid RecipientItem> recipients
) {
    public record RecipientItem(
            @NotNull String type,
            @NotNull String target,
            boolean enabled
    ) {}
}
