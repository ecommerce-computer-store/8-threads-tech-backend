package threads.tech.service.admin;

import jakarta.persistence.EntityManager;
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
    private final EntityManager entityManager;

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
        settings.setNotifyAuditLogs(request.notifyAuditLogs());

        List<NotificationRecipient> nextRecipients = new ArrayList<>();
        for (UpdateAdminSettingsRequest.RecipientItem item : request.recipients()) {
            String type = "TELEGRAM".equalsIgnoreCase(item.type()) ? "TELEGRAM" : "EMAIL";
            String target = item.target() == null ? "" : item.target().trim();
            if ("TELEGRAM".equals(type) && target.startsWith("#")) {
                target = target.substring(1).trim();
            }
            nextRecipients.add(new NotificationRecipient(type, target, item.enabled()));
        }
        settingsRepository.saveAndFlush(settings);
        settingsRepository.deleteRecipientsBySettingsId(settings.getId());
        for (int i = 0; i < nextRecipients.size(); i++) {
            NotificationRecipient r = nextRecipients.get(i);
            settingsRepository.insertRecipient(settings.getId(), i, r.getType(), r.getTarget(), r.isEnabled());
        }
        entityManager.flush();
        entityManager.clear();

        AdminNotificationSettings reloaded = settingsRepository.findById(settings.getId()).orElse(settings);
        return toResponse(reloaded);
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
                            .notifyAuditLogs(false)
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
                settings.isNotifyAuditLogs(),
                recipientDtos
        );
    }
}
