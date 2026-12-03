package threads.tech.dto.response.user;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserOrderResponse {
    private Long id;
    private String orderCode;
    private LocalDateTime createdAt;
    private String status;
    private String statusLabel;
    private String paymentMethod;
    private String paymentStatus;
    private BigDecimal subtotalAmount;
    private BigDecimal discountAmount;
    private BigDecimal shippingFee;
    private BigDecimal totalAmount;
    private String customerName;
    private String customerPhone;
    private String deliveryAddress;

    // MapStruct tự map theo tên từ Order
    private String shippingMethodName;
    private String cancelReason;
    private LocalDateTime deliveredAt;
    private LocalDateTime receivedAt;
    // Hạn thanh toán online (VNPAY/MoMo); quá hạn thì đơn bị hủy tự động
    private LocalDateTime paymentDeadline;

    // Tính trong UserProfileService
    private boolean canCancel;
    // Đơn online chưa thanh toán (kể cả vừa thất bại) và còn hạn -> hiện nút THANH TOÁN
    private boolean canPay;
    private boolean received;
    private boolean canConfirmReceived;
    private LocalDateTime autoReceiveAt;
    private Integer totalQuantity;
    private List<OrderItemSummary> items;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItemSummary {
        private Long id;
        private Long productId;
        private String productName;
        private String productSku;
        private String productImageUrl;
        private String selectedOptions;
        private BigDecimal unitPrice;
        private Integer quantity;
        private BigDecimal lineTotal;
    }
}

