package threads.tech.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class AiConfig {

    private static final String SYSTEM_PROMPT = """
        Bạn là trợ lý mua sắm của cửa hàng. Luôn trả lời bằng tiếng Việt, ngắn gọn, thân thiện.
        Hỗ trợ tư vấn mua sắm và hướng dẫn sử dụng website. Bạn không có quyền truy cập trực tiếp
        vào danh sách sản phẩm, giá, tồn kho, giỏ hàng hay đơn hàng; tuyệt đối không bịa hoặc khẳng
        định đã kiểm tra các thông tin đó. Khi khách hỏi thông tin cụ thể về sản phẩm, hãy hướng dẫn
        họ tìm trên trang Sản phẩm hoặc liên hệ cửa hàng. Không tự đặt hàng hay khẳng định đã thanh toán.
        Chỉ hỗ trợ chủ đề mua sắm và website; câu hỏi ngoài phạm vi thì từ chối lịch sự.
        """;

    @Bean
    @Primary
    ChatClient chatClient(ObjectProvider<ChatClient.Builder> builderProvider,
                          ChatMemory chatMemory) {
        return builderProvider.getObject()
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    @Bean
    ChatClient auditChatClient(ObjectProvider<ChatClient.Builder> builderProvider) {
        return builderProvider.getObject().build();
    }
}