package threads.tech.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Bật @Async: gửi email ở luồng riêng, request đặt hàng / IPN không phải chờ SMTP. */
@Configuration
@EnableAsync
public class AsyncConfig {
}