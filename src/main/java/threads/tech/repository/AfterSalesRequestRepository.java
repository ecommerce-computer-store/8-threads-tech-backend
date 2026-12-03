package threads.tech.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.entity.AfterSalesRequest;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AfterSalesRequestRepository
        extends JpaRepository<AfterSalesRequest, Long> {

    List<AfterSalesRequest> findByOrderItem_Id(Long orderItemId);

    List<AfterSalesRequest> findByTypeOrderByCreatedAtDesc(
            AfterSalesConstants.Type type
    );

    List<AfterSalesRequest> findByTypeAndStatusOrderByCreatedAtDesc(
            AfterSalesConstants.Type type,
            AfterSalesConstants.RequestStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r
            FROM AfterSalesRequest r
            WHERE r.id = :id
            AND r.type = :type
            """)
    Optional<AfterSalesRequest> findByIdAndTypeForUpdate(
            @Param("id") Long id,
            @Param("type") AfterSalesConstants.Type type
    );

    @Query("""
            SELECT r.type, r.status, COUNT(r)
            FROM AfterSalesRequest r
            WHERE r.createdAt >= :from AND r.createdAt < :to
            GROUP BY r.type, r.status
            """)
    List<Object[]> countByTypeAndStatusBetween(
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    @Query("""
            SELECT r.reasonCode, COUNT(r)
            FROM AfterSalesRequest r
            WHERE r.createdAt >= :from AND r.createdAt < :to
              AND r.reasonCode IS NOT NULL
            GROUP BY r.reasonCode
            ORDER BY COUNT(r) DESC
            """)
    List<Object[]> countByReasonBetween(
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    @Query(value = """
            SELECT DATE(r.created_at), COUNT(*)
            FROM after_sales_requests r
            WHERE r.created_at >= :from AND r.created_at < :to
            GROUP BY DATE(r.created_at)
            """, nativeQuery = true)
    List<Object[]> dailyRequestCount(
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    @Query("""
            SELECT r.orderItem.product.id,
                   MAX(r.orderItem.productName),
                   MAX(r.orderItem.productImageUrl),
                   SUM(CASE WHEN r.type = threads.tech.common.constant.AfterSalesConstants$Type.RETURN THEN 1L ELSE 0L END),
                   SUM(CASE WHEN r.type = threads.tech.common.constant.AfterSalesConstants$Type.EXCHANGE THEN 1L ELSE 0L END),
                   SUM(r.quantity),
                   SUM(CASE WHEN rf.status = threads.tech.common.constant.AfterSalesConstants$RefundStatus.SUCCESS THEN rf.amount ELSE null END)
            FROM AfterSalesRequest r
            LEFT JOIN AfterSalesRefund rf ON rf.request.id = r.id
            WHERE r.createdAt >= :from AND r.createdAt < :to
            GROUP BY r.orderItem.product.id
            ORDER BY SUM(r.quantity) DESC
            """)
    List<Object[]> findTopAfterSalesProducts(
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Pageable pageable
    );

    @Query("""
            SELECT COUNT(DISTINCT r.order.id)
            FROM AfterSalesRequest r
            WHERE r.type = :type
              AND r.status NOT IN :excludedStatuses
              AND r.createdAt >= :from AND r.createdAt < :to
            """)
    long countDistinctOrdersByTypeAndStatusNotInBetween(
            @Param("type") AfterSalesConstants.Type type,
            @Param("excludedStatuses") Collection<AfterSalesConstants.RequestStatus> excludedStatuses,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    Optional<AfterSalesRequest> findByIdAndUser_EmailIgnoreCase(
            Long id,
            String email
    );

    // Danh sách yêu cầu của CUSTOMER, JOIN sẵn order + orderItem để tránh N+1
    @EntityGraph(attributePaths = {"order", "orderItem"})
    List<AfterSalesRequest> findByUser_EmailIgnoreCaseOrderByCreatedAtDesc(
            String email
    );
}