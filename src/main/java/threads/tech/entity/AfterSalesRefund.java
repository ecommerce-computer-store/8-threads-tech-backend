
package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.common.persistence.AuditableEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "after_sales_refunds",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_asrf_refund_code",
                        columnNames = "refund_code"
                ),
                @UniqueConstraint(
                        name = "uk_asrf_request",
                        columnNames = "request_id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AfterSalesRefund extends AuditableEntity {

    @Column(name = "refund_code", nullable = false, unique = true, length = 40)
    private String refundCode;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false, unique = true)
    private AfterSalesRequest request;

    // Giá trị sản phẩm trước giảm giá
    @Column(name = "original_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal originalAmount;

    // Phần giảm giá được phân bổ cho sản phẩm trả
    @Column(name = "discount_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal discountAmount;

    // Phí vận chuyển được hoàn
    @Builder.Default
    @Column(name = "shipping_refund_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal shippingRefundAmount = BigDecimal.ZERO;

    // Phí vận chuyển bị khấu trừ
    @Builder.Default
    @Column(name = "shipping_deduction_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal shippingDeductionAmount = BigDecimal.ZERO;

    // Số tiền hoàn cuối cùng
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 30)
    private AfterSalesConstants.RefundMethod method;

    @Column(name = "bank_name", length = 150)
    private String bankName;

    @Column(name = "bank_account_number", length = 50)
    private String bankAccountNumber;

    @Column(name = "bank_account_name", length = 150)
    private String bankAccountName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AfterSalesConstants.RefundStatus status;

    // Quản lý cấp cao duyệt trên Telegram
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "approval_note", length = 1000)
    private String approvalNote;

    // Dành cho chức năng kế toán sau này
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by")
    private User processedBy;

    // Thời điểm hệ thống ghi nhận duyệt hoàn tiền
    // Không khẳng định tiền đã được chuyển thực tế
    @Column(name = "recorded_at")
    private LocalDateTime recordedAt;

    @Column(name = "admin_note", length = 1000)
    private String adminNote;
}
