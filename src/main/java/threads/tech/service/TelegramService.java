package threads.tech.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gọi Telegram Bot API.
 *
 * Bean mặc định (@Primary) dùng telegram.bot-token: thông báo chung của hệ thống.
 * Bot duyệt hoàn tiền là một bean khác, tạo ở TelegramConfig với token riêng.
 */
@Slf4j
@Service
@Primary
public class TelegramService {

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final String botToken;

    public TelegramService(
            ObjectMapper objectMapper,
            @Value("${telegram.bot-token:}") String botToken
    ) {
        this.objectMapper = objectMapper;
        this.botToken = botToken;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /** Nút bấm gắn dưới tin nhắn: text hiển thị + callbackData (tối đa 64 byte). */
    public record InlineButton(String text, String callbackData) {
    }

    public boolean isConfigured() {
        return botToken != null && !botToken.isBlank();
    }

    // ==================== GỬI TIN ====================

    public void sendHtml(String chatId, String htmlMessage) {
        sendHtmlWithButtons(chatId, htmlMessage, List.of());
    }

    /**
     * Gửi tin HTML kèm một hàng nút bấm.
     *
     * @return message_id của tin vừa gửi, dùng để sửa tin / gỡ nút sau này
     */
    public Long sendHtmlWithButtons(
            String chatId,
            String htmlMessage,
            List<InlineButton> buttons
    ) {
        String normalizedChatId = normalizeChatId(chatId);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", normalizedChatId);
        body.put("text", htmlMessage);
        body.put("parse_mode", "HTML");
        body.put("disable_web_page_preview", true);

        if (buttons != null && !buttons.isEmpty()) {
            body.put("reply_markup", keyboard(buttons));
        }

        JsonNode result = call("sendMessage", body);
        return result.path("message_id").isMissingNode()
                ? null
                : result.path("message_id").asLong();
    }

    /** Sửa nội dung tin đã gửi. buttons rỗng = gỡ hết nút. */
    public void editHtml(
            String chatId,
            Long messageId,
            String htmlMessage,
            List<InlineButton> buttons
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", normalizeChatId(chatId));
        body.put("message_id", messageId);
        body.put("text", htmlMessage);
        body.put("parse_mode", "HTML");
        body.put("disable_web_page_preview", true);
        body.put("reply_markup", keyboard(buttons == null ? List.of() : buttons));

        call("editMessageText", body);
    }

    /** Chỉ thay hàng nút, giữ nguyên nội dung tin. */
    public void editButtons(String chatId, Long messageId, List<InlineButton> buttons) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", normalizeChatId(chatId));
        body.put("message_id", messageId);
        body.put("reply_markup", keyboard(buttons == null ? List.of() : buttons));

        call("editMessageReplyMarkup", body);
    }

    /** Tắt vòng xoay trên nút và hiện thông báo nhỏ cho người bấm. */
    public void answerCallback(String callbackQueryId, String text) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("callback_query_id", callbackQueryId);

        if (text != null) {
            body.put("text", text);
        }

        call("answerCallbackQuery", body);
    }

    // ==================== NHẬN SỰ KIỆN ====================

    /**
     * Lấy các lần bấm nút mới (polling, không cần webhook / URL công khai).
     * timeout = 0: hỏi xong trả về ngay, không giữ thread của scheduler.
     */
    public JsonNode getCallbackUpdates(long offset) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("offset", offset);
        body.put("timeout", 0);
        body.put("allowed_updates", List.of("callback_query"));

        return call("getUpdates", body);
    }

    // ==================== NỘI BỘ ====================

    private Map<String, Object> keyboard(List<InlineButton> buttons) {
        List<Map<String, String>> row = new ArrayList<>();

        for (InlineButton button : buttons) {
            row.add(Map.of(
                    "text", button.text(),
                    "callback_data", button.callbackData()
            ));
        }

        return Map.of("inline_keyboard", row.isEmpty() ? List.of() : List.of(row));
    }

    private String normalizeChatId(String chatId) {
        if (chatId == null || chatId.isBlank()) {
            throw new IllegalArgumentException("Telegram Chat ID không được để trống");
        }

        String normalizedChatId = chatId.trim();

        if (normalizedChatId.startsWith("#")) {
            normalizedChatId = normalizedChatId.substring(1).trim();
        }

        String token = botToken == null ? "" : botToken.trim();
        String botId = token.contains(":") ? token.substring(0, token.indexOf(':')).trim() : "";

        if (!botId.isEmpty() && normalizedChatId.equals(botId)) {
            throw new IllegalArgumentException(
                    botId + " là ID của bot, không thể gửi tin nhắn cho chính bot. Vui lòng dùng Chat ID cá nhân của bạn."
            );
        }

        return normalizedChatId;
    }

    /** Gọi Bot API, trả về trường "result" của phản hồi. */
    private JsonNode call(String method, Map<String, Object> payload) {
        if (!isConfigured()) {
            throw new IllegalStateException("Chưa cấu hình telegram.bot-token");
        }

        String url = "https://api.telegram.org/bot" + botToken.trim() + "/" + method;

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(payload)
                    ))
                    .build();

            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            JsonNode json = objectMapper.readTree(response.body());

            if (response.statusCode() < 200
                    || response.statusCode() >= 300
                    || !json.path("ok").asBoolean(false)) {
                throw new IllegalStateException(
                        "Telegram API " + method + " trả về mã " + response.statusCode()
                                + ": " + json.path("description").asText(response.body())
                );
            }

            return json.path("result");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Bị gián đoạn khi gọi Telegram", e);
        } catch (IOException e) {
            throw new IllegalStateException("Không gọi được Telegram: " + e.getMessage(), e);
        }
    }
}
