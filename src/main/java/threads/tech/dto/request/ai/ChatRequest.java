package threads.tech.dto.request.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank @Size(max = 1000) String message,
        @NotBlank @Size(max = 100) String conversationId) {
}