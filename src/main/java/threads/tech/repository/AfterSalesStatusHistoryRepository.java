package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.AfterSalesStatusHistory;

public interface AfterSalesStatusHistoryRepository
        extends JpaRepository<AfterSalesStatusHistory, Long> {
}