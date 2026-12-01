
package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.persistence.CreatedAtEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "after_sales_refund_transactions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_asrt_refund_attempt",
                        columnNames = {"refund_id", "attempt_number"}
                ),
                @UniqueConstraint(
                        name = "uk_asrt_transaction",
                        columnNames = "transaction_id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AfterSalesRefundTransaction extends CreatedAtEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_id", nullable = false)
    private AfterSalesRefund refund;

    @Column(name = "attempt_number", nullable = false)
    private Integer attemptNumber;

    // Mã giao dịch ngân hàng
    @Column(name = "transaction_id", length = 150)
    private String transactionId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    // PENDING | PROCESSING | SUCCESS | FAILED
    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "failure_reason", length = 1000)
    private String failureReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by")
    private User processedBy;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    // Không map success_refund_id vì đây là generated column.
}
