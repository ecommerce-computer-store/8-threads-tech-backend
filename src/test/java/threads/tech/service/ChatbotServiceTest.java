package threads.tech.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.ai.chat.client.ChatClient;
import threads.tech.tool.OrderTools;
import threads.tech.tool.ProductTools;

import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatbotServiceTest {

    @Mock ChatClient chatClient;
    @Mock PiiMasker piiMasker;
    @Mock ProductTools productTools;
    @Mock OrderTools orderTools;
    @Mock ChatClient.ChatClientRequestSpec request;
    @Mock ChatClient.CallResponseSpec response;

    private ChatbotService chatbotService;

    @BeforeEach
    void setUp() {
        chatbotService = new ChatbotService(chatClient, piiMasker, productTools, orderTools);
        when(piiMasker.mask(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(chatClient.prompt()).thenReturn(request);
        when(request.user(anyString())).thenReturn(request);
        when(request.advisors(
                org.mockito.ArgumentMatchers.<Consumer<ChatClient.AdvisorSpec>>any()))
                .thenReturn(request);
        when(request.tools(productTools, orderTools)).thenReturn(request);
        when(request.toolContext(anyMap())).thenReturn(request);
        when(request.call()).thenReturn(response);
        when(response.content()).thenReturn("Đây là câu trả lời.");
    }

    @Test
    void sendsOnlyMaskedMessageToChatClient() {
        when(piiMasker.mask("Gọi 0912345678 user@example.com"))
                .thenReturn("Gọi [số điện thoại đã ẩn] [email đã ẩn]");

        chatbotService.chat("Gọi 0912345678 user@example.com", null, "session");

        verify(request).user("Gọi [số điện thoại đã ẩn] [email đã ẩn]");
        verify(request, never()).user("Gọi 0912345678 user@example.com");
    }

    @Test
    void guestDoesNotReceiveUserToolContext() {
        assertEquals("Đây là câu trả lời.",
                chatbotService.chat("Xin chào", null, "session"));

        verify(request, never()).toolContext(anyMap());
        verify(request).tools(productTools, orderTools);
    }

    @Test
    void customerReceivesServerSuppliedUserIdInToolContext() {
        assertEquals("Đây là câu trả lời.",
                chatbotService.chat("Xin chào", 42L, "session"));

        verify(request).toolContext(Map.of("userId", 42L));
    }

    @Test
    void chatClientFailuresReturnFriendlyReply() {
        when(chatClient.prompt()).thenThrow(new IllegalStateException("provider unavailable"));

        String reply = chatbotService.chat("Xin chào", null, "session");

        assertTrue(reply.contains("tạm thời không khả dụng"));
        assertFalse(reply.contains("provider unavailable"));
    }

    @Test
    void emptyChatClientReplyReturnsFriendlyReply() {
        when(response.content()).thenReturn("  ");

        assertTrue(chatbotService.chat("Xin chào", null, "session")
                .contains("tạm thời không khả dụng"));
    }
}
