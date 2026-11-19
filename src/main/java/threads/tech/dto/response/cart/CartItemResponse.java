package threads.tech.dto.response.cart;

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

    // Tổng tiền = price * quantity
    private BigDecimal totalPrice;
}