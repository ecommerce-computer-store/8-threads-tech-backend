package threads.tech.dto.response.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class CartItemResponse {

    private Long cartItemId;
    private Long productVariantId;
    private Integer quantity;
    private String selectedOptions;

    // Giá của một sản phẩm
    private BigDecimal price;

    // Giá gốc (gạch ngang), null nếu không giảm giá
    private BigDecimal oldPrice;

    // Tổng tiền = price * quantity
    private BigDecimal totalPrice;

    // ===== Thông tin hiển thị =====
    private Long productId;
    private String name;          // tên sản phẩm
    private String slug;          // dùng cho link /ban-phim/{slug}
    private String specs;         // mô tả ngắn
    private String variantName;
    private String sku;
    private String color;

    // "switch" là từ khóa Java nên đặt tên field khác, JSON vẫn ra "switch"
    @JsonProperty("switch")
    private String switchName;

    private String image;
    private Integer stockQuantity;
}