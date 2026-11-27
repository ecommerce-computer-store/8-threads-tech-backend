package threads.tech.dto.response.product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminProductListItemResponse {
    private Long id;
    private String name;
    private String slug;
    private Long brandId;
    private String brandName;
    private Long categoryId;
    private String categoryName;
    private String imageUrl;
    private String status;
    private int variantCount;
    private int imageCount;
    private BigDecimal minPrice;
    private BigDecimal minCompareAtPrice;
    private int stockQuantity;
    private String stockStatus;
    private LocalDateTime createdAt;
}
