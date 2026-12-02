package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.AfterSalesRefund;

import java.util.Optional;

public interface AfterSalesRefundRepository
        extends JpaRepository<AfterSalesRefund, Long> {

    Optional<AfterSalesRefund> findByRequest_Id(Long requestId);

    boolean existsByRequest_Id(Long requestId);
}