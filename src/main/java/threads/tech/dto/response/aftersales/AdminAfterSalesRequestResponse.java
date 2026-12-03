package threads.tech.dto.response.aftersales;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminAfterSalesRequestResponse {

    private Long id;
    private String requestCode;
    private String type;

    private String orderCode;
    private Long orderItemId;
    private String productName;

    // Số lượng khách yêu cầu trả
    private Integer quantity;

    // Số lượng Admin chấp nhận trả
    private Integer acceptedQuantity;

    private String reasonCode;
    private String description;
    private String status;

    private String productSku;
    private String oldVariantName;
    private String targetProductName;

    private String customerName;
    private String customerEmail;
    private String customerPhone;

    private List<String> imageUrls;

    private String rejectReason;
    private String adminNote;
    private String inspectionNote;

    private String approvedByName;
    private LocalDateTime approvedAt;

    // Thông tin hoàn tiền
    private String refundCode;
    private BigDecimal originalAmount;
    private BigDecimal discountAmount;
    private BigDecimal shippingRefundAmount;
    private BigDecimal shippingDeductionAmount;
    private BigDecimal refundAmount;
    private String refundMethod;
    private String refundStatus;

    // Thông tin ngân hàng
    private String bankName;
    private String bankAccountNumber;
    private String bankAccountName;

    private Long targetVariantId;
    private String targetVariantName;
    private String targetVariantSku;

    private BigDecimal oldProductAmount;
    private BigDecimal oldVoucherDiscount;
    private BigDecimal oldNetAmount;
    private BigDecimal newProductAmount;
    private BigDecimal priceDifference;

    private BigDecimal shippingFee;
    private String paymentStatus;
    private LocalDateTime paymentConfirmedAt;
    private String outboundTrackingCode;

    private LocalDateTime createdAt;
}