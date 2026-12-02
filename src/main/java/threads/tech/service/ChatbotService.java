package threads.tech.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import threads.tech.tool.OrderTools;
import threads.tech.tool.ProductTools;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatbotService {

    private static final String TEMPORARY_ERROR =
            "Xin lỗi, trợ lý đang tạm thời không khả dụng. Bạn vui lòng thử lại sau hoặc liên hệ cửa hàng nhé.";

    private final ChatClient chatClient;
    private final PiiMasker piiMasker;
    private final ProductTools productTools;
    private final OrderTools orderTools;

    public String chat(String message, Long userId, String sessionId) {
        try {
            String safeMessage = piiMasker.mask(message);
            String conversationId = userId == null
                    ? "guest-" + sessionId
                    : "user-" + userId;
            String reply = sendMessage(safeMessage, conversationId, userId);
            return reply == null || reply.isBlank() ? TEMPORARY_ERROR : reply;
        } catch (Exception e) {
            log.error("Chatbot request failed ({})", e.getClass().getSimpleName());
            return TEMPORARY_ERROR;
        }
    }

    private String sendMessage(String message, String conversationId, Long userId) {
        ChatClient.ChatClientRequestSpec request = chatClient.prompt()
                .user(message)
                .advisors(advisors -> advisors.param(ChatMemory.CONVERSATION_ID, conversationId))
                .tools(productTools, orderTools);

        if (userId != null) {
            request = request.toolContext(Map.of("userId", userId));
        }

        return request.call().content();
    }
}
