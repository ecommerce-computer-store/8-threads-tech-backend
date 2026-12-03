package threads.tech.service.admin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import threads.tech.entity.AdminNotificationSettings;
import threads.tech.entity.AdminNotificationSettings.NotificationRecipient;
import threads.tech.entity.AuditLog;
import threads.tech.repository.AdminNotificationSettingsRepository;
import threads.tech.repository.AuditLogRepository;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.ProductVariantRepository;
import threads.tech.service.EmailService;
import threads.tech.service.TelegramService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminNotificationServiceTest {

    @Mock
    private AdminNotificationSettingsRepository settingsRepository;
    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private ProductVariantRepository productVariantRepository;
    @Mock
    private EmailService emailService;
    @Mock
    private TelegramService telegramService;

    @InjectMocks
    private AdminNotificationService adminNotificationService;

    @Test
    void pollAndNotifyNewAuditLogs_sendsOneMessagePerNewEntryToTelegramAndEmail() {
        AuditLog initialLatest = AuditLog.builder().module("ORDER").action("INSERT").status("SUCCESS").build();
        initialLatest.setId(80L);
        when(auditLogRepository.findTopByOrderByIdDesc()).thenReturn(Optional.of(initialLatest));

        // First poll initializes baseline ID without sending historical logs
        adminNotificationService.pollAndNotifyNewAuditLogs();
        verifyNoInteractions(emailService, telegramService);

        AuditLog log1 = AuditLog.builder()
                .actorName("Khách hàng")
                .actorEmail("user@example.com")
                .actorRole("CUSTOMER")
                .module("ORDER")
                .action("INSERT")
                .status("SUCCESS")
                .suspicious(false)
                .targetTable("orders")
                .targetId("15")
                .details("Thêm mới orders #15")
                .build();
        log1.setId(81L);
        log1.setCreatedAt(LocalDateTime.of(2026, 12, 3, 15, 29, 4));

        AuditLog log2 = AuditLog.builder()
                .actorName("Khách hàng")
                .actorEmail("user@example.com")
                .actorRole("CUSTOMER")
                .module("PRODUCT")
                .action("UPDATE")
                .status("SUCCESS")
                .suspicious(false)
                .targetTable("product_variants")
                .targetId("47")
                .details("Cập nhật product_variants #47 (1 trường)")
                .build();
        log2.setId(82L);
        log2.setCreatedAt(LocalDateTime.of(2026, 12, 3, 15, 29, 4));

        AuditLog suspiciousAlreadyHandled = AuditLog.builder()
                .actorName("Khách")
                .actorRole("GUEST")
                .module("AUTH")
                .action("LOGIN_FAILED")
                .status("FAILED")
                .suspicious(true)
                .details("Sai mật khẩu")
                .build();
        suspiciousAlreadyHandled.setId(83L);
        suspiciousAlreadyHandled.setCreatedAt(LocalDateTime.of(2026, 12, 3, 15, 29, 5));

        when(auditLogRepository.findTop50ByIdGreaterThanOrderByIdAsc(80L))
                .thenReturn(List.of(log1, log2, suspiciousAlreadyHandled));

        AdminNotificationSettings settings = AdminNotificationSettings.builder()
                .notifyAuditLogs(true)
                .notifySuspiciousAudit(true)
                .recipients(List.of(
                        new NotificationRecipient("EMAIL", "admin@8threads.vn", true),
                        new NotificationRecipient("TELEGRAM", "9270575801", true)
                ))
                .build();
        when(settingsRepository.findFirstByOrderByIdAsc()).thenReturn(Optional.of(settings));

        // Second poll sends 1 message per non-suspicious entry (2 total)
        adminNotificationService.pollAndNotifyNewAuditLogs();

        verify(telegramService, times(2)).sendHtml(eq("9270575801"), anyString());
        verify(telegramService).sendHtml(eq("9270575801"), contains("orders#15"));
        verify(telegramService).sendHtml(eq("9270575801"), contains("product_variants#47"));
        verify(emailService, times(2)).sendHtml(eq("admin@8threads.vn"), anyString(), anyString());
    }
}
