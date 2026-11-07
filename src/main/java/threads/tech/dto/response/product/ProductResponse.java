package threads.tech.dto.response.product;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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

    private String sku;
    private String name;
    private String slug;

    private String shortDescription;
    private String description;
    private JsonNode specifications;

    private Long viewCount;

    private String status;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
