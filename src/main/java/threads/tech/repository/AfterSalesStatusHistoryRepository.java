package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.AfterSalesStatusHistory;

import java.util.List;

public interface AfterSalesStatusHistoryRepository
        extends JpaRepository<AfterSalesStatusHistory, Long> {

    List<AfterSalesStatusHistory> findByRequest_IdOrderByCreatedAtAscIdAsc(Long requestId);
}