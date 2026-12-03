package threads.tech.dto.request.product;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class ProductRequest {

    private Long categoryId;
    private Long brandId;

    private String name;
    private String slug;

    private String shortDescription;
    private String description;
    private String badge;

    private Map<String, Object> specifications;

    private String status;

    private List<ProductVariantRequest> variants;
    private List<ProductImageRequest> images;
}