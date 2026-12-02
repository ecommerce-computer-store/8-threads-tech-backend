package threads.tech.service.order;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.repository.OrderAutoReceiveRepository;

import java.time.LocalDateTime;

/** Mỗi 10 phút: đơn đã giao quá 3 ngày mà khách chưa bấm "Đã nhận hàng" thì tự xác nhận. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderAutoReceiveJob {

    private final OrderAutoReceiveRepository orderAutoReceiveRepository;

    @Scheduled(initialDelay = 60_000, fixedDelay = 600_000)
    @Transactional
    public void autoConfirm() {
        int days = OrderReceiptPolicy.AUTO_RECEIVE_DAYS;
        int updated = orderAutoReceiveRepository.autoConfirmReceived(
                LocalDateTime.now().minusDays(days), days);

        if (updated > 0) {
            log.info("Tự xác nhận đã nhận hàng cho {} đơn (giao quá {} ngày)", updated, days);
        }
    }
}
