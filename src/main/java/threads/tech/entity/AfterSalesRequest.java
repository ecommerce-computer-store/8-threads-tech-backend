
package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.common.persistence.AuditableEntity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "after_sales_requests",
        indexes = {
                @Index(
                        name = "idx_asr_order_item_type_status",
                        columnList = "order_item_id, type, status"
                ),
                @Index(
                        name = "idx_asr_user_created",
                        columnList = "user_id, created_at"
                ),
                @Index(
                        name = "idx_asr_status_created",
                        columnList = "status, created_at"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AfterSalesRequest extends AuditableEntity {

    @Column(name = "request_code", nullable = false, unique = true, length = 40)
    private String requestCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private AfterSalesConstants.Type type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_item_id", nullable = false)
    private OrderItem orderItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Column(name = "accepted_quantity")
    private Integer acceptedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_code", length = 50)
    private AfterSalesConstants.ReasonCode reasonCode;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private AfterSalesConstants.RequestStatus status;

    @Column(name = "reject_reason", length = 1000)
    private String rejectReason;

    @Column(name = "admin_note", length = 1000)
    private String adminNote;

    // ADMIN duyệt yêu cầu trả hàng
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    // Kho xác nhận nhận hàng
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "received_by")
    private User receivedBy;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;

    // Nhân viên kiểm tra hàng
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspected_by")
    private User inspectedBy;

    @Column(name = "inspected_at")
    private LocalDateTime inspectedAt;

    @Column(name = "inspection_note", length = 1000)
    private String inspectionNote;

    // Quản lý cấp cao quyết định hoàn tiền qua Telegram
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "refund_decided_by")
    private User refundDecidedBy;

    @Column(name = "refund_decided_at")
    private LocalDateTime refundDecidedAt;

    @Column(name = "refund_decision_note", length = 1000)
    private String refundDecisionNote;

    // Mã vận đơn khách gửi hàng về
    @Column(name = "return_tracking_code", length = 100)
    private String returnTrackingCode;

    @Builder.Default
    @Column(nullable = false)
    private Boolean restocked = false;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    // Thông tin tin nhắn Telegram
    @Column(name = "telegram_chat_id", length = 100)
    private String telegramChatId;

    @Column(name = "telegram_message_id")
    private Long telegramMessageId;

    // Danh sách tệp đính kèm
    @Builder.Default
    @OneToMany(
            mappedBy = "request",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("id ASC")
    private List<AfterSalesAttachment> attachments = new ArrayList<>();

    // Hồ sơ hoàn tiền: tối đa một hồ sơ cho mỗi phiếu
    @OneToOne(
            mappedBy = "request",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.LAZY
    )
    private AfterSalesRefund refund;

    // Thông tin riêng của yêu cầu EXCHANGE
    @OneToOne(
            mappedBy = "request",
            cascade = CascadeType.ALL,
            orphanRemoval = true,
            fetch = FetchType.LAZY
    )
    private AfterSalesExchange exchange;
}
