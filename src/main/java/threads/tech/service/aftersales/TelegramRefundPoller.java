package threads.tech.service.aftersales;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;
import threads.tech.service.EmailService;
import threads.tech.service.TelegramService;
import threads.tech.service.aftersales.RefundApprovalService.Callback;
import threads.tech.service.aftersales.RefundApprovalService.CallbackResult;
import threads.tech.service.aftersales.RefundApprovalService.DecisionMail;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Nhận lượt bấm nút duyệt hoàn tiền bằng polling getUpdates.
 *
 * Không dùng webhook vì backend chạy localhost (webhook cần URL HTTPS công khai).
 * Mỗi 3 giây hỏi Telegram một lần, timeout = 0 nên không giữ thread scheduler.
 *
 * Lưu ý: bot đã setWebhook thì getUpdates sẽ lỗi 409; nhiều máy chạy chung
 * một token thì chỉ bật polling ở MỘT máy (telegram.polling.enabled=false ở máy khác).
 */
@Slf4j
@Component
public class TelegramRefundPoller {

    private final TelegramService telegramService;
    private final RefundApprovalService refundApprovalService;
    private final EmailService emailService;

    public TelegramRefundPoller(
            @Qualifier("refundTelegramService") TelegramService telegramService,
            RefundApprovalService refundApprovalService,
            EmailService emailService
    ) {
        this.telegramService = telegramService;
        this.refundApprovalService = refundApprovalService;
        this.emailService = emailService;
    }

    @Value("${telegram.polling.enabled:true}")
    private boolean pollingEnabled;

    // update_id kế tiếp cần lấy; Telegram xóa các update < offset
    private final AtomicLong offset = new AtomicLong(0);

    // Tránh log lỗi mạng mỗi 3 giây
    private volatile String lastError;

    @Scheduled(initialDelay = 10_000, fixedDelay = 3_000)
    public void poll() {
        if (!pollingEnabled || !refundApprovalService.isTelegramReady()) {
            return;
        }

        JsonNode updates;

        try {
            updates = telegramService.getCallbackUpdates(offset.get());
            lastError = null;
        } catch (Exception ex) {
            String message = String.valueOf(ex.getMessage());
            if (!message.equals(lastError)) {
                log.warn("Không lấy được cập nhật Telegram: {}", message);
                lastError = message;
            }
            return;
        }

        for (JsonNode update : updates) {
            offset.set(update.path("update_id").asLong() + 1);

            JsonNode query = update.path("callback_query");

            if (!query.isMissingNode()
                    && query.path("data").asText("").startsWith(RefundApprovalService.CALLBACK_PREFIX)) {
                handle(query);
            }
        }
    }

    private void handle(JsonNode query) {
        JsonNode from = query.path("from");
        JsonNode message = query.path("message");

        String name = from.path("username").asText("");
        name = StringUtils.hasText(name)
                ? "@" + name
                : (from.path("first_name").asText("") + " " + from.path("last_name").asText("")).trim();

        Callback callback = new Callback(
                query.path("id").asText(),
                query.path("data").asText(),
                from.hasNonNull("id") ? from.path("id").asLong() : null,
                name,
                message.path("chat").path("id").asText(),
                message.hasNonNull("message_id") ? message.path("message_id").asLong() : null
        );

        CallbackResult result;

        try {
            result = refundApprovalService.handleCallback(callback);
        } catch (Exception ex) {
            log.error("Lỗi xử lý duyệt hoàn tiền {}", callback.data(), ex);
            safe(() -> telegramService.answerCallback(callback.callbackId(), "Lỗi hệ thống, vui lòng thử lại"));
            return;
        }

        // Dữ liệu đã commit, các bước dưới lỗi thì chỉ ghi log
        safe(() -> telegramService.answerCallback(callback.callbackId(), result.toast()));

        if (callback.messageId() != null) {
            if (result.newText() != null) {
                safe(() -> telegramService.editHtml(
                        callback.chatId(), callback.messageId(), result.newText(), result.buttons()));
            } else if (result.buttons() != null) {
                safe(() -> telegramService.editButtons(
                        callback.chatId(), callback.messageId(), result.buttons()));
            }
        }

        if (result.mail() != null) {
            safe(() -> sendDecisionMail(result.mail()));
        }
    }

    private void sendDecisionMail(DecisionMail mail) {
        String body = mail.approved()
                ? "<p>Yêu cầu trả hàng <b>" + mail.requestCode() + "</b> đã được duyệt hoàn tiền "
                + "<b>" + RefundApprovalService.money(mail.amount()) + "</b>.</p>"
                + "<p>8Threads sẽ chuyển khoản vào tài khoản bạn đã cung cấp trong thời gian sớm nhất.</p>"
                : "<p>Rất tiếc, đề nghị hoàn tiền cho yêu cầu <b>" + mail.requestCode()
                + "</b> chưa được chấp thuận.</p>"
                + "<p>Vui lòng liên hệ 8Threads nếu bạn cần hỗ trợ thêm.</p>";

        emailService.sendHtml(
                mail.email(),
                "8ThreadsTech - " + (mail.approved() ? "Đã duyệt hoàn tiền " : "Kết quả hoàn tiền ")
                        + mail.requestCode(),
                "<p>Xin chào " + HtmlUtils.htmlEscape(mail.customerName() == null ? "" : mail.customerName()) + ",</p>" + body
        );
    }

    private void safe(Runnable action) {
        try {
            action.run();
        } catch (Exception ex) {
            log.warn("Telegram/Email sau duyệt hoàn tiền lỗi: {}", ex.getMessage());
        }
    }
}
