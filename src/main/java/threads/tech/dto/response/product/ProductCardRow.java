package threads.tech.dto.response.product;

import java.time.LocalDateTime;
import java.util.Map;

public record ProductCardRow(
        Long id,
        String name,
        String slug,
        String brandName,
        String categoryName,
        String shortDescription,
        Map<String, Object> specifications,
        String primaryImageUrl,
        String status
) {}