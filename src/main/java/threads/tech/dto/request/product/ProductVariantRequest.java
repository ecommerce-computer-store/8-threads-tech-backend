package threads.tech.dto.request.product;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Data
public class ProductVariantRequest {
    private Long id;

    private String sku;
    private String name;

    private Map<String, Object> attributes;

    private BigDecimal price;
    private BigDecimal compareAtPrice;

    private Integer stockQuantity;
    private String status;
}