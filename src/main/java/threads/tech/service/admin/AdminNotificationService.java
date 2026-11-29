package threads.tech.service.admin;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import threads.tech.dto.response.admin.OrderSummaryRow;
import threads.tech.entity.AdminNotificationSettings;
import threads.tech.entity.AuditLog;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;
import threads.tech.entity.ProductVariant;
import threads.tech.repository.AdminNotificationSettingsRepository;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.ProductVariantRepository;
import threads.tech.service.EmailService;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminNotificationService {

    private static final List<String> REVENUE_STATUSES = List.of("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final AdminNotificationSettingsRepository settingsRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductVariantRepository productVariantRepository;
    private final EmailService emailService;

    @Transactional(readOnly = true)
    public void notifyNewOrder(Order order, List<OrderItem> items, boolean paid) {
        AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
        if (settings == null || !settings.isNotifyNewOrders()) {
            return;
        }
        List<String> emails = getEnabledEmails(settings);
        if (emails.isEmpty()) {
            return;
        }

        StringBuilder rows = new StringBuilder();
        for (OrderItem item : items) {
            rows.append("<tr>")
                    .append("<td style=\"padding:6px 0;border-bottom:1px solid #eee\">").append(esc(item.getProductName())).append("</td>")
                    .append("<td style=\"padding:6px 0;border-bottom:1px solid #eee\">× ").append(item.getQuantity()).append("</td>")
                    .append("<td align=\"right\" style=\"padding:6px 0;border-bottom:1px solid #eee\">").append(money(item.getLineTotal())).append("</td>")
                    .append("</tr>");
        }

        String statusLabel = paid ? "Đã thanh toán (" + esc(order.getPaymentMethod()) + ")" : "Đơn hàng mới (COD)";
        String subject = "[8ThreadsTech] Đơn hàng mới " + order.getOrderCode();
        String html = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#222">
                  <h2 style="margin-bottom:4px">Thông báo đơn hàng mới</h2>
                  <p style="margin-top:0;color:#555">Mã đơn: <b>%s</b> · %s</p>
                  <p><b>Khách hàng:</b> %s (%s)<br><b>SĐT:</b> %s</p>
                  <table width="100%%" cellpadding="4" style="border-collapse:collapse;border-top:1px solid #ddd">
                    %s
                    <tr><td colspan="2" style="padding-top:8px"><b>Tổng cộng</b></td><td align="right" style="padding-top:8px"><b>%s</b></td></tr>
                  </table>
                </div>
                """.formatted(
                esc(order.getOrderCode()),
                statusLabel,
                esc(order.getCustomerName()),
                esc(order.getCustomerEmail()),
                esc(order.getCustomerPhone()),
                rows,
                money(order.getTotalAmount())
        );

        sendToAll(emails, subject, html);
    }

    @Transactional(readOnly = true)
    public void notifyLowStockIfNeeded(List<OrderItem> items) {
        AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
        if (settings == null || !settings.isNotifyLowStock()) {
            return;
        }
        List<String> emails = getEnabledEmails(settings);
        if (emails.isEmpty()) {
            return;
        }

        int threshold = Math.max(1, settings.getLowStockThreshold());
        List<String> lowRows = new ArrayList<>();
        for (OrderItem item : items) {
            if (item.getProductVariant() == null) continue;
            ProductVariant variant = productVariantRepository.findById(item.getProductVariant().getId()).orElse(null);
            if (variant != null && variant.getStockQuantity() < threshold) {
                lowRows.add("<li><b>" + esc(item.getProductName()) + "</b> (SKU: " + esc(variant.getSku())
                        + ") — còn <b>" + variant.getStockQuantity() + "</b> sản phẩm</li>");
            }
        }
        if (lowRows.isEmpty()) {
            return;
        }

        String subject = "[8ThreadsTech] Cảnh báo tồn kho dưới " + threshold + " sản phẩm";
        String html = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#222">
                  <h2 style="margin-bottom:4px;color:#d92d20">Cảnh báo tồn kho thấp</h2>
                  <p style="margin-top:0;color:#555">Các sản phẩm sau hiện có số lượng tồn kho dưới ngưỡng <b>%d</b>:</p>
                  <ul>%s</ul>
                </div>
                """.formatted(threshold, String.join("", lowRows));

        sendToAll(emails, subject, html);
    }

    @Async
    @Transactional(readOnly = true)
    public void notifySuspiciousAudit(AuditLog entry) {
        try {
            AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
            if (settings == null || !settings.isNotifySuspiciousAudit()) {
                return;
            }
            List<String> emails = getEnabledEmails(settings);
            if (emails.isEmpty()) {
                return;
            }

            String subject = "[8ThreadsTech] Cảnh báo nhật ký bất thường: " + entry.getModule();
            String aiBlock = (entry.getAiExplanation() != null && !entry.getAiExplanation().isBlank())
                    ? "<p><b>Phân tích AI:</b> " + esc(entry.getAiExplanation()) + "</p>"
                    : "";
            String html = """
                    <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#222">
                      <h2 style="margin-bottom:4px;color:#d92d20">Phát hiện hoạt động bất thường</h2>
                      <p><b>Tài khoản:</b> %s (%s)<br>
                         <b>Module:</b> %s<br>
                         <b>Hành động:</b> %s (%s)<br>
                         <b>Chi tiết:</b> %s</p>
                      %s
                    </div>
                    """.formatted(
                    esc(entry.getActorName()),
                    esc(entry.getActorEmail()),
                    esc(entry.getModule()),
                    esc(entry.getAction()),
                    esc(entry.getStatus()),
                    esc(entry.getDetails()),
                    aiBlock
            );

            sendToAll(emails, subject, html);
        } catch (RuntimeException e) {
            log.error("Không gửi được email cảnh báo audit log id={}", entry.getId(), e);
        }
    }

    @Scheduled(cron = "0 * * * * *")
    @Transactional
    public void sendDailyReportIfDue() {
        AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
        if (settings == null || !settings.isNotifyDailyReport()) {
            return;
        }

        LocalDate today = LocalDate.now();
        if (today.equals(settings.getLastDailyReportDate())) {
            return;
        }

        String nowHm = LocalTime.now().format(TIME_FORMATTER);
        if (!nowHm.equals(settings.getDailyReportTime())) {
            return;
        }

        List<String> emails = getEnabledEmails(settings);
        if (emails.isEmpty()) {
            return;
        }

        LocalDateTime from = today.atStartOfDay();
        LocalDateTime to = today.plusDays(1).atStartOfDay();
        OrderSummaryRow summary = orderRepository.summarize(REVENUE_STATUSES, from, to);
        long orderCount = summary != null && summary.orderCount() != null ? summary.orderCount() : 0L;
        BigDecimal revenue = summary != null && summary.revenue() != null ? summary.revenue() : BigDecimal.ZERO;
        Long itemsSoldRaw = orderItemRepository.sumQuantity(REVENUE_STATUSES, from, to);
        long itemsSold = itemsSoldRaw != null ? itemsSoldRaw : 0L;
        long lowStockCount = productVariantRepository.countByStatusAndStockQuantityLessThan(
                "ACTIVE", Math.max(1, settings.getLowStockThreshold()));

        String subject = "[8ThreadsTech] Báo cáo kinh doanh ngày " + today;
        String html = """
                <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#222">
                  <h2 style="margin-bottom:4px">Báo cáo kinh doanh hằng ngày</h2>
                  <p style="margin-top:0;color:#555">Ngày %s · Gửi lúc %s</p>
                  <table width="100%%" cellpadding="8" style="border-collapse:collapse;border:1px solid #e5e5e5">
                    <tr><td>Đơn hàng hợp lệ</td><td align="right"><b>%d</b></td></tr>
                    <tr><td>Sản phẩm đã bán</td><td align="right"><b>%d</b></td></tr>
                    <tr><td>Tổng doanh thu</td><td align="right"><b>%s</b></td></tr>
                    <tr><td>Sản phẩm sắp hết hàng (&lt; %d)</td><td align="right"><b>%d</b></td></tr>
                  </table>
                </div>
                """.formatted(
                today,
                esc(settings.getDailyReportTime()),
                orderCount,
                itemsSold,
                money(revenue),
                Math.max(1, settings.getLowStockThreshold()),
                lowStockCount
        );

        sendToAll(emails, subject, html);
        settings.setLastDailyReportDate(today);
        settingsRepository.save(settings);
    }

    private List<String> getEnabledEmails(AdminNotificationSettings settings) {
        return settings.getRecipients().stream()
                .filter(r -> r.isEnabled() && "EMAIL".equalsIgnoreCase(r.getType()))
                .map(r -> r.getTarget() == null ? "" : r.getTarget().trim())
                .filter(s -> !s.isBlank() && s.contains("@"))
                .distinct()
                .toList();
    }

    private void sendToAll(List<String> emails, String subject, String html) {
        for (String email : emails) {
            try {
                emailService.sendHtml(email, subject, html);
            } catch (RuntimeException e) {
                log.error("Không gửi được email thông báo tới {}: {}", email, e.getMessage());
            }
        }
    }

    private static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }

    private static String money(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getInstance(Locale.of("vi", "VN"));
        return nf.format(amount == null ? BigDecimal.ZERO : amount) + " ₫";
    }
}
