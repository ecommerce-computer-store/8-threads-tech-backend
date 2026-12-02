package threads.tech.controller;

import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import threads.tech.security.JwtAuthenticationFilter;
import threads.tech.service.ChatbotService;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChatController.class)
@AutoConfigureMockMvc(addFilters = false)
class ChatControllerTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ChatbotService chatbotService;
    @MockitoBean JwtAuthenticationFilter jwtAuthenticationFilter;
    @MockitoBean CacheManager cacheManager;

    @Test
    void rejectsBlankAndOverlongMessages() throws Exception {
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\" \"}"))
                .andExpect(status().isBadRequest());

        String longMessage = "a".repeat(501);
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"" + longMessage + "\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(chatbotService);
    }

    @Test
    void guestCanUseChatEndpoint() throws Exception {
        when(chatbotService.chat(eq("Xin chào"), isNull(), anyString()))
                .thenReturn("Xin chào bạn!");

        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Xin chào\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("Xin chào bạn!"));

        verify(chatbotService).chat(eq("Xin chào"), isNull(), anyString());
    }
}
