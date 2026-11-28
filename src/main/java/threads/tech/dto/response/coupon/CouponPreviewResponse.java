package threads.tech.dto.response.coupon;

import java.math.BigDecimal;

/** Kết quả xem trước mã khuyến mãi ở trang giỏ hàng / thanh toán. */
public record CouponPreviewResponse(
        String code,
        String name,
        String discountType,       // PERCENTAGE | FIXED
        BigDecimal discountValue,  // 10 (%) hoặc 50000 (₫)
        BigDecimal maxDiscountAmount, // trần giảm, null = không giới hạn
        BigDecimal minOrderValue,
        BigDecimal discountAmount  // số tiền thực giảm với tạm tính hiện tại
) {}