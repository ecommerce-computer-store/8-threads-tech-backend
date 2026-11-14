package threads.tech.dto.response.product;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductCardResponse {
    private Long id;
    private String name;
    private String slug;
    private String brandName;
    private String categoryName;
    private String subtitle;              // "Bạc ánh trăng · Linear Red Switch"
    private List<String> highlights;      // ["75%", "Nhôm CNC", "3 chế độ"]
    private BigDecimal price;

    private String layout;
    private String connectionType;
    private String switchType;

    private BigDecimal compareAtPrice;
    private Boolean inStock;
    private String primaryImageUrl;
    private String badge;                 // "MỚI RA MẮT" hoặc null
    private Long defaultVariantId;        // cho nút giỏ hàng
    private List<ColorDot> colors;        // 3 chấm màu
    private String status;

    public record ColorDot(Long variantId, String name, String hex,
                           String switchName, BigDecimal price, BigDecimal compareAtPrice) {}
}