package threads.tech.dto.response.payment;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PaymentStatusResponse {

    private String orderCode;
    private String orderStatus;
    private String paymentMethod;

    /** Trạng thái thanh toán của đơn: UNPAID hoặc PAID. */
    private String paymentStatus;

    /** Trạng thái của lần thanh toán này: PENDING, PAID, FAILED, EXPIRED, CANCELLED. */
    private String attemptStatus;

    private boolean paid;
}