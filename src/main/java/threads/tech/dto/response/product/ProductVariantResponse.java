package threads.tech.dto.response.product;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductVariantResponse {

    private Long id;

    private String sku;
    private String name;

    private Map<String, Object> attributes;

    private BigDecimal price;
    private BigDecimal compareAtPrice;

    private Integer stockQuantity;
    private String status;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}