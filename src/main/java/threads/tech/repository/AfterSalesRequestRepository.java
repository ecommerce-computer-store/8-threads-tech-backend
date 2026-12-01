package threads.tech.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.entity.AfterSalesRequest;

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
}