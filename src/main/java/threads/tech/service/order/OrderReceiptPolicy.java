package threads.tech.service.order;

import threads.tech.entity.Order;
import threads.tech.service.payment.PaymentMethods;

import java.time.LocalDateTime;

/**
 * Quy tắc "đã nhận hàng" dùng chung cho mọi nơi trả đơn về cho khách.
 *
 * DELIVERED + receivedAt == null : shop đã giao, chờ khách bấm "Đã nhận hàng"
 * DELIVERED + receivedAt != null : khách đã nhận (bấm nút hoặc tự xác nhận sau 3 ngày)
 *                                  -> mới được đánh giá, đổi / trả hàng
 */
public final class OrderReceiptPolicy {

    public static final String STATUS_DELIVERED = "DELIVERED";

    // Quá số ngày này kể từ lúc giao mà khách chưa bấm thì hệ thống tự xác nhận
    public static final int AUTO_RECEIVE_DAYS = 3;

    private OrderReceiptPolicy() {
    }

    /** Đơn online chờ thanh toán (lần trước có thể đã thất bại) và còn trong hạn 15 phút. */
    public static boolean canPay(Order order) {
        return "PENDING_PAYMENT".equals(order.getStatus())
                && PaymentMethods.isOnline(order.getPaymentMethod())
                && order.getPaymentDeadline() != null
                && LocalDateTime.now().isBefore(order.getPaymentDeadline());
    }

    public static boolean isReceived(Order order) {
        return STATUS_DELIVERED.equals(order.getStatus()) && order.getReceivedAt() != null;
    }

    public static boolean canConfirmReceived(Order order) {
        return STATUS_DELIVERED.equals(order.getStatus()) && order.getReceivedAt() == null;
    }

    /** Thời điểm hệ thống sẽ tự xác nhận; null nếu không còn chờ xác nhận. */
    public static LocalDateTime autoReceiveAt(Order order) {
        if (!canConfirmReceived(order) || order.getDeliveredAt() == null) {
            return null;
        }
        return order.getDeliveredAt().plusDays(AUTO_RECEIVE_DAYS);
    }

    public static String statusLabel(Order order) {
        if (order.getStatus() == null) {
            return null;
        }

        return switch (order.getStatus()) {
            case "PENDING_PAYMENT" -> "Chờ thanh toán";
            case "PENDING" -> "Chờ xác nhận";
            case "CONFIRMED" -> "Đang xử lý";
            case "SHIPPING" -> "Đang giao hàng";
            case STATUS_DELIVERED -> order.getReceivedAt() == null ? "Đã giao hàng" : "Hoàn thành";
            case "CANCELLED" -> "Đã hủy";
            default -> order.getStatus();
        };
    }
}
