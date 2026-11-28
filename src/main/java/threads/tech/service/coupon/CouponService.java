package threads.tech.service.coupon;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.coupon.CouponPreviewResponse;
import threads.tech.entity.Coupon;
import threads.tech.entity.CouponUsage;
import threads.tech.entity.Order;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.repository.CouponRepository;
import threads.tech.repository.CouponUsageRepository;
import threads.tech.repository.UserRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Áp dụng mã khuyến mãi cho khách hàng.
 * Vòng đời một lần dùng mã (coupon_usages.status):
 *   RESERVED  : đã đặt đơn có dùng mã (tính vào lượt dùng)
 *   CANCELLED : đơn bị hủy, trả lại lượt dùng
 */
@Service
@RequiredArgsConstructor
public class CouponService {

    static final String USAGE_RESERVED = "RESERVED";
    static final String USAGE_CANCELLED = "CANCELLED";

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;
    private final UserRepository userRepository;

    /**
     * Xem trước số tiền giảm ở trang thanh toán (chỉ để hiển thị).
     * Khi đặt hàng, OrderService kiểm tra lại toàn bộ với tạm tính do BE tự tính.
     */
    @Transactional(readOnly = true)
    public CouponPreviewResponse preview(String email, String code, BigDecimal subtotal) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));

        Coupon coupon = couponRepository.findByCodeIgnoreCase(normalize(code))
                .orElseThrow(() -> invalid("Mã khuyến mãi không tồn tại"));

        BigDecimal safeSubtotal = subtotal == null ? BigDecimal.ZERO : subtotal;
        validate(coupon, user, safeSubtotal);

        return new CouponPreviewResponse(
                coupon.getCode(),
                coupon.getName(),
                coupon.getDiscountType(),
                coupon.getDiscountValue(),
                coupon.getMaxDiscountAmount(),
                coupon.getMinOrderValue(),
                calculateDiscount(coupon, safeSubtotal)
        );
    }

    /**
     * Dùng trong lúc tạo đơn (đang trong transaction của OrderService).
     * Khóa dòng coupon để hai đơn đồng thời không vượt usageLimit.
     */
    public Coupon lockAndValidate(String code, User user, BigDecimal subtotal) {
        Coupon coupon = couponRepository.findByCodeForUpdate(normalize(code))
                .orElseThrow(() -> invalid("Mã khuyến mãi không tồn tại"));
        validate(coupon, user, subtotal);
        return coupon;
    }

    /** Ghi nhận lượt dùng sau khi đơn đã được lưu (cần order.id). */
    public void recordUsage(Coupon coupon, User user, Order order, BigDecimal discount) {
        coupon.setUsageCount(coupon.getUsageCount() + 1);

        couponUsageRepository.save(CouponUsage.builder()
                .coupon(coupon)
                .user(user)
                .order(order)
                .discountAmount(discount)
                .status(USAGE_RESERVED)
                .build());
    }

    /** Đơn bị hủy: trả lại lượt dùng mã (nếu đơn có dùng mã). */
    public void releaseForOrder(Order order) {
        couponUsageRepository.findByOrder_Id(order.getId())
                .filter(usage -> USAGE_RESERVED.equals(usage.getStatus()))
                .ifPresent(usage -> {
                    usage.setStatus(USAGE_CANCELLED);
                    Coupon coupon = usage.getCoupon();
                    coupon.setUsageCount(Math.max(0, coupon.getUsageCount() - 1));
                });
    }

    /** Số tiền giảm, không bao giờ vượt quá tạm tính. */
    public static BigDecimal calculateDiscount(Coupon coupon, BigDecimal subtotal) {
        BigDecimal discount;

        if ("PERCENTAGE".equals(coupon.getDiscountType())) {
            discount = subtotal.multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);

            BigDecimal cap = coupon.getMaxDiscountAmount();
            if (cap != null && cap.signum() > 0 && discount.compareTo(cap) > 0) {
                discount = cap;
            }
        } else { // FIXED
            discount = coupon.getDiscountValue();
        }

        return discount.min(subtotal).max(BigDecimal.ZERO);
    }

    // ===================== Kiểm tra điều kiện =====================

    private void validate(Coupon coupon, User user, BigDecimal subtotal) {
        LocalDateTime now = LocalDateTime.now();

        if (!"ACTIVE".equals(coupon.getStatus())) {
            throw invalid("Mã khuyến mãi đã ngừng áp dụng");
        }
        if (now.isBefore(coupon.getStartsAt())) {
            throw invalid("Mã khuyến mãi chưa đến thời gian áp dụng");
        }
        if (!now.isBefore(coupon.getExpiresAt())) {
            throw invalid("Mã khuyến mãi đã hết hạn");
        }
        if (coupon.getUsageLimit() != null && coupon.getUsageCount() >= coupon.getUsageLimit()) {
            throw invalid("Mã khuyến mãi đã hết lượt sử dụng");
        }

        long usedByUser = couponUsageRepository.countByCoupon_IdAndUser_IdAndStatusIn(
                coupon.getId(), user.getId(), List.of(USAGE_RESERVED));
        if (usedByUser >= coupon.getPerUserUsageLimit()) {
            throw invalid("Bạn đã dùng hết lượt cho mã khuyến mãi này");
        }

        if (subtotal.compareTo(coupon.getMinOrderValue()) < 0) {
            throw invalid("Đơn hàng cần tối thiểu "
                    + String.format(java.util.Locale.US, "%,.0f", coupon.getMinOrderValue()).replace(',', '.')
                    + " ₫ để dùng mã này");
        }
    }

    private static String normalize(String code) {
        if (code == null || code.isBlank()) {
            throw invalid("Vui lòng nhập mã khuyến mãi");
        }
        return code.trim().toUpperCase();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }
}