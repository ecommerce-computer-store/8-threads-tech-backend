package threads.tech.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import threads.tech.entity.Order;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    Optional<Order> findByOrderCode(String orderCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderCode = :orderCode")
    Optional<Order> findByOrderCodeForUpdate(@Param("orderCode") String orderCode);

    List<Order> findByUserId(Long userId);

    List<Order> findByUser_IdOrderByCreatedAtDesc(Long userId);

    Optional<Order> findFirstByUser_IdOrderByCreatedAtDesc(Long userId);

    Optional<Order> findByOrderCodeAndUser_Id(
            String orderCode,
            Long userId
    );

    /** Khóa dòng đơn hàng khi hủy, tránh hủy hai lần làm hoàn kho hai lần. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select o from Order o
        where o.orderCode = :orderCode and o.user.id = :userId
        """)
    Optional<Order> findByOrderCodeAndUserIdForUpdate(
            @Param("orderCode") String orderCode,
            @Param("userId") Long userId
    );

    /** Khóa đơn theo id (dùng khi xử lý kết quả thanh toán và hết hạn thanh toán). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select o.id from Order o
        where o.status = :status and o.paymentDeadline < :cutoff
        order by o.id
        """)
    List<Long> findIdsByStatusAndPaymentDeadlineBefore(
            @Param("status") String status,
            @Param("cutoff") LocalDateTime cutoff,
            Pageable pageable
    );
}
