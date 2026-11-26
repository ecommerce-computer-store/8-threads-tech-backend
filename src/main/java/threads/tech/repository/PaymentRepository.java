package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import threads.tech.entity.Payment;

import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    /** Lần thanh toán kèm đơn và chủ đơn (đọc ngoài transaction vẫn dùng được). */
    @Query("""
        select p from Payment p
        join fetch p.order o
        join fetch o.user
        where p.providerRequestId = :ref
        """)
    Optional<Payment> findDetailByProviderRequestId(@Param("ref") String ref);

    @Query("select p.order.id from Payment p where p.providerRequestId = :ref")
    Optional<Long> findOrderIdByProviderRequestId(@Param("ref") String ref);

    /** Các lần thanh toán còn PENDING của đơn chuyển sang trạng thái khác (EXPIRED, CANCELLED...). */
    @Modifying
    @Query("""
        update Payment p set p.status = :status
        where p.order.id = :orderId and p.status = 'PENDING'
        """)
    int markPendingAs(@Param("orderId") Long orderId, @Param("status") String status);

    Optional<Payment> findByProviderRequestId(String providerRequestId);

    /** Lần thanh toán mới nhất của đơn (id tăng dần nên id lớn nhất là mới nhất). */
    Optional<Payment> findFirstByOrder_IdOrderByIdDesc(Long orderId);
}