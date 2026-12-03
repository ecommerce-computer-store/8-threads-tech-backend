package threads.tech.dto.request.product;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
public class ProductFilterRequest {

    // Phân trang + sắp xếp
    private int page = 0;
    private int size = 9;
    private String sortBy = "id";
    private String sortDirection = "asc";

    // Bộ lọc (null = không lọc)
    private String search;
    private Long categoryId;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private String layout;          // nhiều giá trị cách nhau dấu phẩy: "75%,tkl"
    private String connectionType;
    private String switchType;
    private Boolean inStock;

    /** Trang mặc định không lọc, dùng cho ProductCacheWarmer. */
    public static ProductFilterRequest firstPage(String sortBy, String sortDirection) {
        ProductFilterRequest filter = new ProductFilterRequest();
        filter.setSortBy(sortBy);
        filter.setSortDirection(sortDirection);
        return filter;
    }

    /** Khóa cache: mỗi tổ hợp tham số khác nhau là một mục cache riêng. */
    public String cacheKey() {
        return page + "-" + size + "-" + sortBy + "-" + sortDirection
                + "-" + search + "-" + categoryId
                + "-" + minPrice + "-" + maxPrice
                + "-" + layout + "-" + connectionType
                + "-" + switchType + "-" + inStock;
    }
}