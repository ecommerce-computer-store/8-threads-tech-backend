package threads.tech.service.payment;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import threads.tech.repository.OrderRepository;
import threads.tech.service.order.OrderService;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Mỗi 30 giây quét các đơn PENDING_PAYMENT đã quá hạn, hủy và hoàn kho.
 * Không có job này thì đơn bỏ dở sẽ giữ hàng mãi, người khác không mua được.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentExpiryJob {

    private static final int BATCH_SIZE = 100;

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    /**
     * Số phút chờ thêm sau hạn trước khi hủy. Mặc định 0 để đúng đặc tả "quá 15 phút tự hủy".
     * Tiền về sau khi đơn đã hủy được đánh dấu REFUND_REQUIRED (xem PaymentService).
     */
    @Value("${payment.expire-grace-minutes:0}")
    private int graceMinutes;

    @Scheduled(initialDelay = 30_000, fixedDelay = 30_000)
    public void cancelExpiredOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(graceMinutes);

        // Chỉ lấy id (nhẹ), mỗi đơn xử lý trong transaction riêng
        List<Long> ids = orderRepository.findIdsByStatusAndPaymentDeadlineBefore(
                "PENDING_PAYMENT", cutoff, PageRequest.of(0, BATCH_SIZE));

        int cancelled = 0;

        for (Long id : ids) {
            try {
                if (orderService.expireUnpaidOrder(id)) {
                    cancelled++;
                }
            } catch (RuntimeException e) {
                log.error("Không hủy được đơn quá hạn id={}", id, e);
            }
        }

        if (cancelled > 0) {
            log.info("Đã hủy {} đơn quá hạn thanh toán", cancelled);
        }
    }
}