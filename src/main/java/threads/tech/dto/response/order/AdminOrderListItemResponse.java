package threads.tech.dto.response.order;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class AdminOrderListItemResponse {

    private Long id;
    private String orderCode;
    private LocalDateTime createdAt;
    private String status;
    private String paymentMethod;
    private String paymentStatus;
    private String customerName;
    private String customerEmail;
    private String customerPhone;
    private BigDecimal totalAmount;
}
