package threads.tech.service.admin;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import threads.tech.common.constant.RevenueMetrics;
import threads.tech.dto.response.admin.OrderSummaryRow;
import threads.tech.entity.AdminNotificationSettings;
import threads.tech.entity.AuditLog;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;
import threads.tech.entity.ProductVariant;
import threads.tech.repository.AdminNotificationSettingsRepository;
import threads.tech.repository.AuditLogRepository;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.ProductVariantRepository;
import threads.tech.service.EmailService;
import threads.tech.service.TelegramService;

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

    private static final List<String> REVENUE_STATUSES = RevenueMetrics.REVENUE_STATUSES;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter AUDIT_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final AdminNotificationSettingsRepository settingsRepository;
    private final AuditLogRepository auditLogRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductVariantRepository productVariantRepository;
    private final EmailService emailService;
    private final TelegramService telegramService;

    private volatile Long lastPolledAuditId;

    @Transactional(readOnly = true)
    public void notifyNewOrder(Order order, List<OrderItem> items, boolean paid) {
        AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
        if (settings == null || !settings.isNotifyNewOrders()) {
            return;
        }
        List<String> emails = getEnabledEmails(settings);
        List<String> telegramTargets = getEnabledTelegramTargets(settings);
        if (emails.isEmpty() && telegramTargets.isEmpty()) {
            return;
        }

        String statusLabel = paid ? "Đã thanh toán (" + esc(order.getPaymentMethod()) + ")" : "Đơn hàng mới (COD)";

        if (!emails.isEmpty()) {
            StringBuilder rows = new StringBuilder();
            for (OrderItem item : items) {
                rows.append("<tr>")
                        .append("<td style=\"padding:6px 0;border-bottom:1px solid #eee\">").append(esc(item.getProductName())).append("</td>")
                        .append("<td style=\"padding:6px 0;border-bottom:1px solid #eee\">× ").append(item.getQuantity()).append("</td>")
                        .append("<td align=\"right\" style=\"padding:6px 0;border-bottom:1px solid #eee\">").append(money(item.getLineTotal())).append("</td>")
                        .append("</tr>");
            }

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

        if (!telegramTargets.isEmpty()) {
            String tgStatusLabel = paid ? "Đã thanh toán (" + tgEsc(order.getPaymentMethod()) + ")" : "Đơn hàng mới (COD)";
            StringBuilder tgItems = new StringBuilder();
            for (OrderItem item : items) {
                tgItems.append("• ")
                        .append(tgEsc(item.getProductName()))
                        .append(" × ").append(item.getQuantity())
                        .append(" — ").append(money(item.getLineTotal()))
                        .append("\n");
            }
            String tgMessage = """
                    <b>[8ThreadsTech] Thông báo đơn hàng mới</b>
                    Mã đơn: <b>%s</b> · %s
                    <b>Khách hàng:</b> %s (%s)
                    <b>SĐT:</b> %s

                    %s<b>Tổng cộng: %s</b>""".formatted(
                    tgEsc(order.getOrderCode()),
                    tgStatusLabel,
                    tgEsc(order.getCustomerName()),
                    tgEsc(order.getCustomerEmail()),
                    tgEsc(order.getCustomerPhone()),
                    tgItems,
                    money(order.getTotalAmount())
            );
            sendTelegramToAll(telegramTargets, tgMessage);
        }
    }

    @Transactional(readOnly = true)
    public void notifyLowStockIfNeeded(List<OrderItem> items) {
        AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
        if (settings == null || !settings.isNotifyLowStock()) {
            return;
        }
        List<String> emails = getEnabledEmails(settings);
        List<String> telegramTargets = getEnabledTelegramTargets(settings);
        if (emails.isEmpty() && telegramTargets.isEmpty()) {
            return;
        }

        int threshold = Math.max(1, settings.getLowStockThreshold());
        List<String> lowRows = new ArrayList<>();
        List<String> tgRows = new ArrayList<>();
        for (OrderItem item : items) {
            if (item.getProductVariant() == null) continue;
            ProductVariant variant = productVariantRepository.findById(item.getProductVariant().getId()).orElse(null);
            if (variant != null && variant.getStockQuantity() < threshold) {
                lowRows.add("<li><b>" + esc(item.getProductName()) + "</b> (SKU: " + esc(variant.getSku())
                        + ") — còn <b>" + variant.getStockQuantity() + "</b> sản phẩm</li>");
                tgRows.add("• <b>" + tgEsc(item.getProductName()) + "</b> (SKU: " + tgEsc(variant.getSku())
                        + ") — còn <b>" + variant.getStockQuantity() + "</b> sản phẩm");
            }
        }
        if (lowRows.isEmpty()) {
            return;
        }

        if (!emails.isEmpty()) {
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

        if (!telegramTargets.isEmpty()) {
            String tgMessage = """
                    <b>[8ThreadsTech] Cảnh báo tồn kho thấp</b>
                    Các sản phẩm sau hiện có số lượng tồn kho dưới ngưỡng <b>%d</b>:
                    %s""".formatted(threshold, String.join("\n", tgRows));
            sendTelegramToAll(telegramTargets, tgMessage);
        }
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
            List<String> telegramTargets = getEnabledTelegramTargets(settings);
            if (emails.isEmpty() && telegramTargets.isEmpty()) {
                return;
            }

            if (!emails.isEmpty()) {
                String subject = "[8ThreadsTech] Cảnh báo nhật ký bất thường: " + entry.getModule();
                String aiBlock = (entry.getAiExplanation() != null && !entry.getAiExplanation().isBlank())
                        ? "<div style=\"margin-top:10px;padding:10px 12px;background:#f7f7f7;border-radius:6px\"><b>Phân tích AI:</b><br>"
                        + formatMarkdownToEmailHtml(entry.getAiExplanation()) + "</div>"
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
            }

            if (!telegramTargets.isEmpty()) {
                String aiLine = (entry.getAiExplanation() != null && !entry.getAiExplanation().isBlank())
                        ? "\n\n<b>Phân tích AI:</b>\n" + formatMarkdownToTelegramHtml(entry.getAiExplanation())
                        : "";
                String tgMessage = """
                        <b>[8ThreadsTech] Phát hiện hoạt động bất thường</b>
                        <b>Tài khoản:</b> %s (%s)
                        <b>Module:</b> %s
                        <b>Hành động:</b> %s (%s)
                        <b>Chi tiết:</b> %s%s""".formatted(
                        tgEsc(entry.getActorName()),
                        tgEsc(entry.getActorEmail()),
                        tgEsc(entry.getModule()),
                        tgEsc(entry.getAction()),
                        tgEsc(entry.getStatus()),
                        tgEsc(entry.getDetails()),
                        aiLine
                );
                sendTelegramToAll(telegramTargets, tgMessage);
            }
        } catch (RuntimeException e) {
            log.error("Không gửi được cảnh báo audit log id={}", entry.getId(), e);
        }
    }

    @Scheduled(fixedDelay = 5000)
    public void pollAndNotifyNewAuditLogs() {
        try {
            if (lastPolledAuditId == null) {
                lastPolledAuditId = auditLogRepository.findTopByOrderByIdDesc()
                        .map(AuditLog::getId)
                        .orElse(0L);
                log.info("Khởi tạo theo dõi nhật ký hệ thống từ audit_logs.id={}", lastPolledAuditId);
                return;
            }

            List<AuditLog> newLogs = auditLogRepository.findTop50ByIdGreaterThanOrderByIdAsc(lastPolledAuditId);
            if (newLogs.isEmpty()) {
                return;
            }
            lastPolledAuditId = newLogs.get(newLogs.size() - 1).getId();

            AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
            if (settings == null || !settings.isNotifyAuditLogs()) {
                return;
            }
            List<String> emails = getEnabledEmails(settings);
            List<String> telegramTargets = getEnabledTelegramTargets(settings);
            if (emails.isEmpty() && telegramTargets.isEmpty()) {
                return;
            }

            log.info("Phát hiện {} nhật ký hệ thống mới, đang gửi tới {} email và {} Telegram chat",
                    newLogs.size(), emails.size(), telegramTargets.size());

            for (AuditLog entry : newLogs) {
                if (entry.isSuspicious() && settings.isNotifySuspiciousAudit()) {
                    continue;
                }
                notifyAuditEntry(entry, emails, telegramTargets);
            }
        } catch (RuntimeException e) {
            log.error("Lỗi khi kiểm tra nhật ký hệ thống mới để gửi thông báo", e);
        }
    }

    private void notifyAuditEntry(AuditLog entry, List<String> emails, List<String> telegramTargets) {
        String target = entry.getTargetTable() != null
                ? entry.getTargetTable() + (entry.getTargetId() != null ? "#" + entry.getTargetId() : "")
                : "—";
        String timeStr = entry.getCreatedAt() != null
                ? entry.getCreatedAt().format(AUDIT_TIME_FORMATTER)
                : LocalDateTime.now().format(AUDIT_TIME_FORMATTER);
        String actor = (entry.getActorName() != null ? entry.getActorName() : "Hệ thống")
                + (entry.getActorEmail() != null && !entry.getActorEmail().isBlank() ? " (" + entry.getActorEmail() + ")" : "");

        if (!emails.isEmpty()) {
            String subject = "[8ThreadsTech] Nhật ký hệ thống: " + entry.getModule() + " · " + entry.getAction();
            String html = """
                    <div style="font-family:Arial,sans-serif;max-width:560px;margin:auto;color:#222">
                      <h2 style="margin-bottom:4px">Nhật ký hệ thống mới</h2>
                      <p style="margin-top:0;color:#555">Thời gian: %s</p>
                      <p><b>Tài khoản:</b> %s (%s)<br>
                         <b>Phân hệ:</b> %s<br>
                         <b>Hành động:</b> %s (%s)<br>
                         <b>Đối tượng:</b> %s<br>
                         <b>Chi tiết:</b> %s</p>
                    </div>
                    """.formatted(
                    esc(timeStr),
                    esc(actor),
                    esc(entry.getActorRole()),
                    esc(entry.getModule()),
                    esc(entry.getAction()),
                    esc(entry.getStatus()),
                    esc(target),
                    esc(entry.getDetails())
            );
            sendToAll(emails, subject, html);
        }

        if (!telegramTargets.isEmpty()) {
            String tgMessage = """
                    <b>[8ThreadsTech] Nhật ký hệ thống mới</b>
                    <b>Thời gian:</b> %s
                    <b>Tài khoản:</b> %s (%s)
                    <b>Phân hệ:</b> %s
                    <b>Hành động:</b> %s (%s)
                    <b>Đối tượng:</b> %s
                    <b>Chi tiết:</b> %s""".formatted(
                    tgEsc(timeStr),
                    tgEsc(actor),
                    tgEsc(entry.getActorRole()),
                    tgEsc(entry.getModule()),
                    tgEsc(entry.getAction()),
                    tgEsc(entry.getStatus()),
                    tgEsc(target),
                    tgEsc(entry.getDetails())
            );
            sendTelegramToAll(telegramTargets, tgMessage);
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

        LocalTime targetTime = LocalTime.parse(settings.getDailyReportTime(), TIME_FORMATTER);
        if (LocalTime.now().isBefore(targetTime)) {
            return;
        }

        List<String> emails = getEnabledEmails(settings);
        List<String> telegramTargets = getEnabledTelegramTargets(settings);
        if (emails.isEmpty() && telegramTargets.isEmpty()) {
            return;
        }

        sendDailyReport(settings, today, false);
        settings.setLastDailyReportDate(today);
        settingsRepository.save(settings);
    }

    @Transactional(readOnly = true)
    public String sendDailyReportNow() {
        AdminNotificationSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElse(null);
        if (settings == null) {
            throw new IllegalArgumentException("Chưa có cấu hình thông báo.");
        }
        List<String> emails = getEnabledEmails(settings);
        List<String> telegramTargets = getEnabledTelegramTargets(settings);
        if (emails.isEmpty() && telegramTargets.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng bật và nhập ít nhất một Email hoặc Telegram Chat ID.");
        }

        return sendDailyReport(settings, LocalDate.now(), true);
    }

    private String sendDailyReport(AdminNotificationSettings settings, LocalDate today, boolean failOnError) {
        List<String> emails = getEnabledEmails(settings);
        List<String> telegramTargets = getEnabledTelegramTargets(settings);

        LocalDateTime from = today.atStartOfDay();
        LocalDateTime to = today.plusDays(1).atStartOfDay();
        OrderSummaryRow summary = orderRepository.summarize(REVENUE_STATUSES, from, to);
        long orderCount = summary != null && summary.orderCount() != null ? summary.orderCount() : 0L;
        BigDecimal revenue = summary != null && summary.revenue() != null ? summary.revenue() : BigDecimal.ZERO;
        Long itemsSoldRaw = orderItemRepository.sumQuantity(REVENUE_STATUSES, from, to);
        long itemsSold = itemsSoldRaw != null ? itemsSoldRaw : 0L;
        int threshold = Math.max(1, settings.getLowStockThreshold());
        long lowStockCount = productVariantRepository.countByStatusAndStockQuantityLessThan("ACTIVE", threshold);

        List<String> errors = new ArrayList<>();
        List<String> sentTargets = new ArrayList<>();

        if (!emails.isEmpty()) {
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
                    threshold,
                    lowStockCount
            );

            for (String email : emails) {
                try {
                    emailService.sendHtml(email, subject, html);
                    sentTargets.add("Email: " + email);
                } catch (RuntimeException e) {
                    log.error("Không gửi được email thông báo tới {}: {}", email, e.getMessage());
                    errors.add("Email (" + email + "): " + e.getMessage());
                }
            }
        }

        if (!telegramTargets.isEmpty()) {
            String tgMessage = """
                    <b>[8ThreadsTech] Báo cáo kinh doanh hằng ngày</b>
                    Ngày %s · Gửi lúc %s

                    • Đơn hàng hợp lệ: <b>%d</b>
                    • Sản phẩm đã bán: <b>%d</b>
                    • Tổng doanh thu: <b>%s</b>
                    • Sản phẩm sắp hết hàng (&lt; %d): <b>%d</b>""".formatted(
                    today,
                    tgEsc(settings.getDailyReportTime()),
                    orderCount,
                    itemsSold,
                    money(revenue),
                    threshold,
                    lowStockCount
            );
            for (String chatId : telegramTargets) {
                try {
                    telegramService.sendHtml(chatId, tgMessage);
                    sentTargets.add("Telegram: " + chatId);
                } catch (RuntimeException e) {
                    log.error("Không gửi được thông báo Telegram tới {}: {}", chatId, e.getMessage());
                    errors.add("Telegram (" + chatId + "): " + e.getMessage());
                }
            }
        }

        if (failOnError && !errors.isEmpty()) {
            String partial = sentTargets.isEmpty() ? "" : " (Đã gửi được: " + String.join(", ", sentTargets) + ")";
            throw new IllegalStateException("Gửi báo cáo thất bại: " + String.join("; ", errors) + partial);
        }
        return sentTargets.isEmpty()
                ? "Không có kênh nào được gửi."
                : "Đã gửi báo cáo tới: " + String.join(", ", sentTargets);
    }

    private List<String> getEnabledEmails(AdminNotificationSettings settings) {
        return settings.getRecipients().stream()
                .filter(r -> r.isEnabled() && "EMAIL".equalsIgnoreCase(r.getType()))
                .map(r -> r.getTarget() == null ? "" : r.getTarget().trim())
                .filter(s -> !s.isBlank() && s.contains("@"))
                .distinct()
                .toList();
    }

    private List<String> getEnabledTelegramTargets(AdminNotificationSettings settings) {
        return settings.getRecipients().stream()
                .filter(r -> r.isEnabled() && "TELEGRAM".equalsIgnoreCase(r.getType()))
                .map(r -> r.getTarget() == null ? "" : r.getTarget().trim())
                .filter(s -> !s.isBlank())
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

    private void sendTelegramToAll(List<String> targets, String message) {
        for (String chatId : targets) {
            try {
                telegramService.sendHtml(chatId, message);
            } catch (RuntimeException e) {
                log.error("Không gửi được thông báo Telegram tới {}: {}", chatId, e.getMessage());
            }
        }
    }

    private static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }

    private static String tgEsc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static String formatMarkdownToEmailHtml(String md) {
        return formatMarkdownToHtml(esc(md), true);
    }

    private static String formatMarkdownToTelegramHtml(String md) {
        return formatMarkdownToHtml(tgEsc(md), false);
    }

    private static String formatMarkdownToHtml(String escaped, boolean useBr) {
        if (escaped == null || escaped.isBlank()) return "";
        String[] lines = escaped.replace("\r\n", "\n").split("\n");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            if (out.length() > 0) {
                out.append(useBr ? "<br>" : "\n");
            }
            if (line.matches("^#{1,4}\\s+.*")) {
                line = "<b>" + line.replaceFirst("^#{1,4}\\s+", "") + "</b>";
            } else if (line.matches("^[-*]\\s+.*")) {
                line = "• " + line.replaceFirst("^[-*]\\s+", "");
            }
            line = line.replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>");
            line = line.replaceAll("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)", "<i>$1</i>");
            line = line.replaceAll("`([^`]+)`", "<code>$1</code>");
            out.append(line);
        }
        return out.toString();
    }

    private static String money(BigDecimal amount) {
        NumberFormat nf = NumberFormat.getInstance(Locale.of("vi", "VN"));
        return nf.format(amount == null ? BigDecimal.ZERO : amount) + " ₫";
    }
}
