package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.persistence.AuditableEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "after_sales_exchanges")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AfterSalesExchange extends AuditableEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false, unique = true)
    private AfterSalesRequest request;

    // Variant khách muốn nhận thay thế
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_variant_id", nullable = false)
    private ProductVariant targetVariant;

    // Phí vận chuyển khách hàng chịu
    @Column(name = "shipping_fee", precision = 15, scale = 2)
    private BigDecimal shippingFee;

    // Mã vận đơn gửi sản phẩm mới cho khách
    @Column(name = "outbound_tracking_code", length = 100)
    private String outboundTrackingCode;

    @Column(name = "old_product_amount", precision = 15, scale = 2)
    private BigDecimal oldProductAmount;

    @Column(name = "old_voucher_discount", precision = 15, scale = 2)
    private BigDecimal oldVoucherDiscount;

    @Column(name = "old_net_amount", precision = 15, scale = 2)
    private BigDecimal oldNetAmount;

    @Column(name = "new_product_amount", precision = 15, scale = 2)
    private BigDecimal newProductAmount;

    @Column(name = "price_difference", precision = 15, scale = 2)
    private BigDecimal priceDifference;

    @Column(name = "payment_status", length = 20)
    private String paymentStatus;

    @Column(name = "payment_confirmed_at")
    private LocalDateTime paymentConfirmedAt;
}