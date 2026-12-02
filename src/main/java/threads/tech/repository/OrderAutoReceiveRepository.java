package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.entity.Order;

import java.time.LocalDateTime;

/**
 * Tách riêng khỏi OrderRepository để không đụng file nhóm đang sửa.
 */
public interface OrderAutoReceiveRepository extends JpaRepository<Order, Long> {

    /**
     * Tự xác nhận "đã nhận hàng" cho đơn giao trước mốc cutoff mà khách chưa bấm.
     * receivedAt = deliveredAt + số ngày chờ, để hạn đổi trả tính đúng từ mốc đó.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE orders
            SET received_at = DATE_ADD(delivered_at, INTERVAL :days DAY),
                updated_at = NOW()
            WHERE status = 'DELIVERED'
              AND received_at IS NULL
              AND delivered_at IS NOT NULL
              AND delivered_at < :cutoff
            """, nativeQuery = true)
    int autoConfirmReceived(@Param("cutoff") LocalDateTime cutoff, @Param("days") int days);
}
