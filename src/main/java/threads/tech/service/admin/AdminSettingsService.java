package threads.tech.service.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.admin.UpdateAdminSettingsRequest;
import threads.tech.dto.response.admin.AdminSettingsResponse;
import threads.tech.entity.AdminNotificationSettings;
import threads.tech.entity.AdminNotificationSettings.NotificationRecipient;
import threads.tech.repository.AdminNotificationSettingsRepository;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminSettingsService {

    private final AdminNotificationSettingsRepository settingsRepository;

    @Transactional
    public AdminSettingsResponse getSettings(String currentAdminEmail) {
        AdminNotificationSettings settings = getOrCreate(currentAdminEmail);
        return toResponse(settings);
    }

    @Transactional
    public AdminSettingsResponse updateSettings(UpdateAdminSettingsRequest request, String currentAdminEmail) {
        AdminNotificationSettings settings = getOrCreate(currentAdminEmail);
        settings.setNotifyNewOrders(request.notifyNewOrders());
        settings.setNotifyLowStock(request.notifyLowStock());
        settings.setLowStockThreshold(Math.max(1, request.lowStockThreshold()));
        settings.setNotifyDailyReport(request.notifyDailyReport());
        settings.setDailyReportTime(request.dailyReportTime());
        settings.setNotifySuspiciousAudit(request.notifySuspiciousAudit());

        List<NotificationRecipient> nextRecipients = new ArrayList<>();
        for (UpdateAdminSettingsRequest.RecipientItem item : request.recipients()) {
            String type = "TELEGRAM".equalsIgnoreCase(item.type()) ? "TELEGRAM" : "EMAIL";
            String target = item.target() == null ? "" : item.target().trim();
            nextRecipients.add(new NotificationRecipient(type, target, item.enabled()));
        }
        settings.setRecipients(nextRecipients);

        return toResponse(settingsRepository.save(settings));
    }

    @Transactional
    public AdminNotificationSettings getOrCreate(String currentAdminEmail) {
        return settingsRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> {
                    List<NotificationRecipient> initial = new ArrayList<>();
                    if (currentAdminEmail != null && !currentAdminEmail.isBlank()) {
                        initial.add(new NotificationRecipient("EMAIL", currentAdminEmail.trim(), true));
                    }
                    AdminNotificationSettings created = AdminNotificationSettings.builder()
                            .notifyNewOrders(true)
                            .notifyLowStock(true)
                            .lowStockThreshold(5)
                            .notifyDailyReport(false)
                            .dailyReportTime("22:00")
                            .notifySuspiciousAudit(true)
                            .recipients(initial)
                            .build();
                    return settingsRepository.save(created);
                });
    }

    private AdminSettingsResponse toResponse(AdminNotificationSettings settings) {
        List<AdminSettingsResponse.RecipientDto> recipientDtos = settings.getRecipients().stream()
                .map(r -> new AdminSettingsResponse.RecipientDto(r.getType(), r.getTarget(), r.isEnabled()))
                .toList();
        return new AdminSettingsResponse(
                settings.isNotifyNewOrders(),
                settings.isNotifyLowStock(),
                settings.getLowStockThreshold(),
                settings.isNotifyDailyReport(),
                settings.getDailyReportTime(),
                settings.isNotifySuspiciousAudit(),
                recipientDtos
        );
    }
}
