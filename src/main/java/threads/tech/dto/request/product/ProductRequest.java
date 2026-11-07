package threads.tech.dto.request.product;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

@Data
public class ProductRequest {

    private Long categoryId;
    private Long brandId;

    private String sku;
    private String name;
    private String slug;

    private String shortDescription;
    private String description;

    private JsonNode specifications;

    private String status;
}
