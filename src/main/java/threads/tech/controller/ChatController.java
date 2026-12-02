package threads.tech.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import threads.tech.dto.request.ai.ChatRequest;
import threads.tech.dto.response.ai.ChatResponse;
import threads.tech.security.CustomUserPrincipal;
import threads.tech.service.ChatbotService;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatbotService chatbotService;

    @PostMapping
    public ChatResponse chat(@RequestBody @Valid ChatRequest req,
                             HttpServletRequest http,
                             @AuthenticationPrincipal Object principal) {
        Long userId = principal instanceof CustomUserPrincipal user
                && "CUSTOMER".equals(user.getPrimaryRole())
                ? user.getUserId()
                : null;
        String reply = chatbotService.chat(req.message(), userId, http.getSession().getId());
        return new ChatResponse(reply);
    }
}
