package threads.tech.dto.response.aftersales;

import java.math.BigDecimal;

/**
 * Gợi ý số tiền hoàn để ADMIN điền form.
 * maxRefundAmount = giá sản phẩm x số lượng được chấp nhận - phần voucher phân bổ.
 */
public record AdminRefundPreviewResponse(
        Integer acceptedQuantity,
        BigDecimal unitPrice,
        BigDecimal originalAmount,
        BigDecimal discountAmount,
        BigDecimal maxRefundAmount,
        boolean telegramConfigured
) {
}