package threads.tech.dto.response.product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import threads.tech.common.api.PageResponse;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminProductPageResponse {
    private PageResponse<AdminProductListItemResponse> products;
    private Summary summary;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Summary {
        private long allProducts;
        private long activeProducts;
        private long inactiveProducts;
        private long inStockProducts;
        private long lowStockProducts;
        private long outOfStockProducts;
    }
}
