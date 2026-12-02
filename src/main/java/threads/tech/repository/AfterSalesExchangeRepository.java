package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.AfterSalesExchange;

import java.util.Optional;

public interface AfterSalesExchangeRepository
        extends JpaRepository<AfterSalesExchange, Long> {

    Optional<AfterSalesExchange> findByRequest_Id(Long requestId);

    boolean existsByRequest_Id(Long requestId);
}