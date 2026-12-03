package threads.tech.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import threads.tech.dto.response.admin.OrderSummaryRow;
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

    // ===== Dashboard =====
    @Query("""
        select new threads.tech.dto.response.admin.OrderSummaryRow(count(o), sum(o.totalAmount))
        from Order o
        where o.status in :statuses and o.createdAt >= :from and o.createdAt < :to
        """)
    OrderSummaryRow summarize(@Param("statuses") List<String> statuses,
                              @Param("from") LocalDateTime from,
                              @Param("to") LocalDateTime to);

    @Query("""
        select coalesce(sum(o.subtotalAmount), 0),
               coalesce(sum(o.discountAmount), 0),
               coalesce(sum(o.shippingFee), 0),
               coalesce(sum(o.totalAmount), 0)
        from Order o
        where o.status in :statuses and o.createdAt >= :from and o.createdAt < :to
        """)
    List<Object[]> summarizeBreakdown(@Param("statuses") List<String> statuses,
                                      @Param("from") LocalDateTime from,
                                      @Param("to") LocalDateTime to);

    /** Native SQL vì cần DATE() để gom theo ngày. Trả về [ngày, doanh thu, số đơn] */
    @Query(value = """
        SELECT DATE(o.created_at), SUM(o.total_amount), COUNT(*)
        FROM orders o
        WHERE o.status IN (:statuses) AND o.created_at >= :from AND o.created_at < :to
        GROUP BY DATE(o.created_at)
        """, nativeQuery = true)
    List<Object[]> dailyRevenue(@Param("statuses") List<String> statuses,
                                @Param("from") LocalDateTime from,
                                @Param("to") LocalDateTime to);

    long countByStatus(String status);

    List<Order> findTop5ByOrderByCreatedAtDesc();

    // ===== Thống kê (Admin Statistics) =====
    @Query("""
        select o.status, count(o)
        from Order o
        where o.createdAt >= :from and o.createdAt < :to
        group by o.status
        """)
    List<Object[]> countByStatusBetween(@Param("from") LocalDateTime from,
                                        @Param("to") LocalDateTime to);

    @Query("""
        select o.paymentMethod, count(o), sum(o.totalAmount)
        from Order o
        where o.status in :statuses and o.createdAt >= :from and o.createdAt < :to
        group by o.paymentMethod
        order by sum(o.totalAmount) desc
        """)
    List<Object[]> summarizeByPaymentMethod(@Param("statuses") List<String> statuses,
                                            @Param("from") LocalDateTime from,
                                            @Param("to") LocalDateTime to);

    // ===== Quản lý khách hàng (Admin) =====
    @Query("""
        select o.user.id, count(o), sum(o.totalAmount), max(o.createdAt)
        from Order o
        where o.user.id in :userIds and o.status in :statuses
        group by o.user.id
        """)
    List<Object[]> summarizeByUserIds(@Param("userIds") List<Long> userIds,
                                      @Param("statuses") List<String> statuses);

    @Query("""
        select o.user.id, o.orderCode
        from Order o
        where o.user.id in :userIds
        order by o.createdAt desc
        """)
    List<Object[]> findOrderCodesByUserIdsOrderByCreatedAtDesc(@Param("userIds") List<Long> userIds);

    @Query("""
        select o.user.id, count(o), sum(o.totalAmount)
        from Order o
        where o.user is not null
          and o.status in :statuses
          and not exists (
              select r from o.user.roles r where r.id = 2 or upper(r.code) = 'ADMIN'
          )
        group by o.user.id
        """)
    List<Object[]> summarizeCustomerOrders(@Param("statuses") List<String> statuses);
}
