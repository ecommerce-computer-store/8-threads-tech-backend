package threads.tech.dto.response.order;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class OrderItemResponse {

    private Long id;
    private Long productId;
    private Long productVariantId;
    private String productName;
    private String productSku;
    private String productImageUrl;
    private String selectedOptions;
    private BigDecimal unitPrice;
    private Integer quantity;
    private BigDecimal lineTotal;
}