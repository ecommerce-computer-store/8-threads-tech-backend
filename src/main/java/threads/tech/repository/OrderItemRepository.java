package threads.tech.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import threads.tech.dto.response.admin.TopProductRow;
import threads.tech.entity.OrderItem;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findByOrder_Id(Long orderId);

    /** Lấy item của nhiều đơn bằng một truy vấn (tránh N+1 ở danh sách đơn). */
    List<OrderItem> findByOrder_IdIn(Collection<Long> orderIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select i from OrderItem i
        where i.id = :id
        """)
    Optional<OrderItem> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select sum(i.quantity) from OrderItem i
        where i.order.status in :statuses and i.order.createdAt >= :from and i.order.createdAt < :to
        """)
    Long sumQuantity(@Param("statuses") List<String> statuses,
                     @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);

    @Query("""
        select new threads.tech.dto.response.admin.TopProductRow(
            i.product.id, max(i.productName), max(i.productImageUrl), sum(i.quantity), sum(i.lineTotal))
        from OrderItem i
        where i.order.status in :statuses and i.order.createdAt >= :from and i.order.createdAt < :to
        group by i.product.id
        order by sum(i.quantity) desc
        """)
    List<TopProductRow> findTopProducts(@Param("statuses") List<String> statuses,
                                        @Param("from") LocalDateTime from,
                                        @Param("to") LocalDateTime to,
                                        Pageable pageable);

    @Query("""
        select i.product.category.id, i.product.category.name, sum(i.quantity), sum(i.lineTotal)
        from OrderItem i
        where i.order.status in :statuses and i.order.createdAt >= :from and i.order.createdAt < :to
        group by i.product.category.id, i.product.category.name
        order by sum(i.lineTotal) desc
        """)
    List<Object[]> summarizeByCategory(@Param("statuses") List<String> statuses,
                                       @Param("from") LocalDateTime from,
                                       @Param("to") LocalDateTime to);

    @Query("""
        select i.product.id, max(i.productName), max(i.productImageUrl),
               i.product.category.id, max(i.product.category.name),
               sum(i.quantity), sum(i.lineTotal)
        from OrderItem i
        where i.order.status in :statuses
          and i.order.createdAt >= :from and i.order.createdAt < :to
          and (:categoryId is null or i.product.category.id = :categoryId)
        group by i.product.id, i.product.category.id
        order by sum(i.lineTotal) desc
        """)
    List<Object[]> findTopProductsDetailed(@Param("statuses") List<String> statuses,
                                           @Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to,
                                           @Param("categoryId") Long categoryId,
                                           Pageable pageable);

    @Query("""
        select i.product.id, sum(i.lineTotal)
        from OrderItem i
        where i.order.status in :statuses
          and i.order.createdAt >= :from and i.order.createdAt < :to
          and i.product.id in :productIds
        group by i.product.id
        """)
    List<Object[]> sumRevenueByProductIds(@Param("statuses") List<String> statuses,
                                          @Param("from") LocalDateTime from,
                                          @Param("to") LocalDateTime to,
                                          @Param("productIds") List<Long> productIds);

    @Query("""
        select i.product.id, sum(i.quantity)
        from OrderItem i
        where i.order.status in :statuses
          and i.order.createdAt >= :from and i.order.createdAt < :to
          and i.product.id in :productIds
        group by i.product.id
        """)
    List<Object[]> sumQuantityByProductIds(@Param("statuses") List<String> statuses,
                                           @Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to,
                                           @Param("productIds") List<Long> productIds);
}
