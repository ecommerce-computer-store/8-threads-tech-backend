package threads.tech.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Slf4j
@Service
public class TelegramService {

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${telegram.bot-token:}")
    private String botToken;

    public TelegramService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public void sendHtml(String chatId, String htmlMessage) {
        if (botToken == null || botToken.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình telegram.bot-token");
        }
        if (chatId == null || chatId.isBlank()) {
            throw new IllegalArgumentException("Telegram Chat ID không được để trống");
        }

        String normalizedChatId = chatId.trim();
        if (normalizedChatId.startsWith("#")) {
            normalizedChatId = normalizedChatId.substring(1).trim();
        }
        String botId = botToken.contains(":") ? botToken.substring(0, botToken.indexOf(':')).trim() : "";
        if (!botId.isEmpty() && normalizedChatId.equals(botId)) {
            throw new IllegalArgumentException(
                    botId + " là ID của bot, không thể gửi tin nhắn cho chính bot. Vui lòng dùng Chat ID cá nhân của bạn."
            );
        }
        String url = "https://api.telegram.org/bot" + botToken.trim() + "/sendMessage";
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "chat_id", normalizedChatId,
                    "text", htmlMessage,
                    "parse_mode", "HTML",
                    "disable_web_page_preview", true
            ));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Telegram API trả về mã " + response.statusCode() + ": " + response.body());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Bị gián đoạn khi gửi tin nhắn Telegram", e);
        } catch (IOException e) {
            throw new IllegalStateException("Không gửi được tin nhắn Telegram: " + e.getMessage(), e);
        }
    }
}
