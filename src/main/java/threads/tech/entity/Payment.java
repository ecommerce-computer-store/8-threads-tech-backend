package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.persistence.AuditableEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments", uniqueConstraints = {
        @UniqueConstraint(name = "uk_payments_provider_transaction", columnNames = {"method", "provider_transaction_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(nullable = false, length = 20)
    private String method;

    @Column(name = "provider_request_id", length = 120)
    private String providerRequestId;

    @Column(name = "provider_transaction_id", length = 150)
    private String providerTransactionId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "payment_url", length = 2000)
    private String paymentUrl;

    @Column(name = "provider_request", columnDefinition = "JSON")
    private String providerRequest;

    @Column(name = "provider_response", columnDefinition = "JSON")
    private String providerResponse;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "expired_at")
    private LocalDateTime expiredAt;
}
