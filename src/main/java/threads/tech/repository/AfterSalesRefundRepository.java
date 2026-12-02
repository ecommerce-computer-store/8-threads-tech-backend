package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.entity.AfterSalesRefund;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AfterSalesRefundRepository
        extends JpaRepository<AfterSalesRefund, Long> {

    Optional<AfterSalesRefund> findByRequest_Id(Long requestId);

    boolean existsByRequest_Id(Long requestId);

    @Query("""
        select rf.status, count(rf), sum(rf.amount)
        from AfterSalesRefund rf
        where rf.request.createdAt >= :from and rf.request.createdAt < :to
        group by rf.status
        """)
    List<Object[]> summarizeByStatusBetween(@Param("from") LocalDateTime from,
                                            @Param("to") LocalDateTime to);

    @Query("""
        select rf.method, count(rf), sum(rf.amount)
        from AfterSalesRefund rf
        where rf.status = :status
          and rf.request.createdAt >= :from and rf.request.createdAt < :to
        group by rf.method
        order by sum(rf.amount) desc
        """)
    List<Object[]> summarizeByMethodAndStatusBetween(@Param("status") AfterSalesConstants.RefundStatus status,
                                                     @Param("from") LocalDateTime from,
                                                     @Param("to") LocalDateTime to);

    @Query(value = """
        SELECT DATE(r.created_at), COALESCE(SUM(rf.amount), 0)
        FROM after_sales_refunds rf
        JOIN after_sales_requests r ON r.id = rf.request_id
        WHERE rf.status = :status AND r.created_at >= :from AND r.created_at < :to
        GROUP BY DATE(r.created_at)
        """, nativeQuery = true)
    List<Object[]> dailyRefundAmount(@Param("status") String status,
                                     @Param("from") LocalDateTime from,
                                     @Param("to") LocalDateTime to);
}