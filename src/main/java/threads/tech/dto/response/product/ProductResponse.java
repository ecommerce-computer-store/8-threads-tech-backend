package threads.tech.dto.response.product;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductResponse {

    private Long id;

    private Long categoryId;
    private String categoryName;

    private Long brandId;
    private String brandName;

    private String name;
    private String slug;

    private String shortDescription;
    private String description;

    private Map<String, Object> specifications;

    private Long viewCount;

    private String status;

    private List<ProductVariantResponse> variants;
    private List<ProductImageResponse> images;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}