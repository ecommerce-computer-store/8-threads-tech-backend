package threads.tech.dto.response.product;

import java.math.BigDecimal;
import java.util.Map;

public record VariantRow(
        Long productId,
        Long id,
        BigDecimal price,
        BigDecimal compareAtPrice,
        Integer stockQuantity,
        Map<String, Object> attributes
) {}