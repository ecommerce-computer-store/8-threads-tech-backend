package threads.tech.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import threads.tech.service.TelegramService;

/**
 * Bot riêng cho duyệt hoàn tiền.
 * telegram.refund-bot-token bỏ trống -> dùng chung telegram.bot-token.
 */
@Configuration
public class TelegramConfig {

    @Bean("refundTelegramService")
    public TelegramService refundTelegramService(
            ObjectMapper objectMapper,
            @Value("${telegram.refund-bot-token:${telegram.bot-token:}}") String token
    ) {
        return new TelegramService(objectMapper, token);
    }
}