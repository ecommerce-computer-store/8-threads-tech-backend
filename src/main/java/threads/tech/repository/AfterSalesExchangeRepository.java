package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.entity.AfterSalesExchange;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AfterSalesExchangeRepository
        extends JpaRepository<AfterSalesExchange, Long> {

    Optional<AfterSalesExchange> findByRequest_Id(Long requestId);

    boolean existsByRequest_Id(Long requestId);

    @Query("""
        select count(e),
               sum(case when e.request.status = threads.tech.common.constant.AfterSalesConstants$RequestStatus.COMPLETED then 1L else 0L end),
               sum(e.priceDifference),
               sum(e.shippingFee)
        from AfterSalesExchange e
        where e.request.createdAt >= :from and e.request.createdAt < :to
        """)
    List<Object[]> summarizeBetween(@Param("from") LocalDateTime from,
                                    @Param("to") LocalDateTime to);
}