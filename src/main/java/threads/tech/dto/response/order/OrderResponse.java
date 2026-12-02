package threads.tech.dto.response.order;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder(toBuilder = true)
public class OrderResponse {

    private Long id;
    private String orderCode;
    private String status;
    private String paymentMethod;
    private String paymentStatus;

    /** Khách còn hủy được đơn này không (hiện: chỉ khi đang PENDING). */
    private boolean canCancel;

    /** Đơn thanh toán online đang chờ thanh toán và chưa hết hạn: khách có thể bấm "Thanh toán". */
    private boolean canPay;

    private String statusLabel;

    // Shop đã giao / khách đã nhận
    private LocalDateTime deliveredAt;
    private LocalDateTime receivedAt;
    private boolean received;

    // Hiện nút "Đã nhận hàng"; autoReceiveAt: hệ thống tự xác nhận lúc này
    private boolean canConfirmReceived;
    private LocalDateTime autoReceiveAt;

    /** Hạn thanh toán (chỉ có với đơn thanh toán online). */
    private LocalDateTime paymentDeadline;

    /** URL cổng thanh toán, chỉ có ngay sau khi tạo đơn hoặc bấm thanh toán; không lưu lâu dài. */
    private String paymentUrl;

    private String customerName;
    private String customerEmail;
    private String customerPhone;

    private String province;
    private String district;
    private String ward;
    private String addressLine;
    private String deliveryAddress;

    private String shippingMethodCode;
    private String shippingMethodName;

    private BigDecimal subtotalAmount;
    private BigDecimal discountAmount;
    private BigDecimal shippingFee;
    private BigDecimal totalAmount;

    private String customerNote;
    private String cancelReason;
    private LocalDateTime createdAt;
    private LocalDateTime cancelledAt;

    private List<OrderItemResponse> items;
}
