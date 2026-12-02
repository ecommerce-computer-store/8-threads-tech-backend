
package threads.tech.dto.response.aftersales;

import lombok.*;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminExchangePricePreviewResponse {

    private Long targetVariantId;
    private String targetVariantName;
    private String targetVariantSku;

    private Integer acceptedQuantity;

    private BigDecimal oldUnitPrice;
    private BigDecimal oldProductAmount;
    private BigDecimal oldVoucherDiscount;
    private BigDecimal oldNetAmount;

    private BigDecimal newUnitPrice;
    private BigDecimal newProductAmount;

    private BigDecimal priceDifference;
    private BigDecimal shippingFee;

    private Integer availableStock;
    private String targetVariantStatus;
}
