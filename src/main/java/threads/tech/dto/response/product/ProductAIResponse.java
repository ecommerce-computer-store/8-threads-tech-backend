package threads.tech.dto.response.product;

import java.util.Map;

public record ProductAIResponse (
    String name,
    String slug,
    String brandName,
    String categoryName,
    String shortDescription,
    Map<String, Object> specifications,
    String status
){}
