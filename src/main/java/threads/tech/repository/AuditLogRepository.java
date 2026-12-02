package threads.tech.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.entity.AuditLog;

import java.util.List;
import java.util.Optional;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    Optional<AuditLog> findTopByOrderByIdDesc();

    List<AuditLog> findTop50ByIdGreaterThanOrderByIdAsc(Long id);

    List<AuditLog> findTop20ByUserIdOrderByCreatedAtDesc(Long userId);

    List<AuditLog> findTop50ByOrderByCreatedAtDesc();

    long countByStatus(String status);

    long countBySuspiciousTrue();

    @Query("""
        select a from AuditLog a
        where (:module is null or a.module = :module)
          and (:status is null or a.status = :status)
          and (:suspiciousOnly = false or a.suspicious = true)
          and (:search is null or lower(coalesce(a.actorName, '')) like :search
               or lower(coalesce(a.actorEmail, '')) like :search
               or lower(coalesce(a.actorRole, '')) like :search
               or lower(a.action) like :search
               or lower(coalesce(a.targetTable, '')) like :search
               or lower(coalesce(a.targetId, '')) like :search
               or lower(coalesce(a.details, '')) like :search)
        order by a.createdAt desc, a.id desc
        """)
    Page<AuditLog> search(
            @Param("search") String search,
            @Param("module") String module,
            @Param("status") String status,
            @Param("suspiciousOnly") boolean suspiciousOnly,
            Pageable pageable
    );
}
