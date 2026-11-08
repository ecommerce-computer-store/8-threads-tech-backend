package threads.tech.dto.request.product;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductVariantRequest {
    private Long id;

    private String sku;
    private String name;

    private JsonNode attributes;

    private BigDecimal price;
    private BigDecimal compareAtPrice;

    private Integer stockQuantity;
    private String status;
}