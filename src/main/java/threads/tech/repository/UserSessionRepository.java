package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.entity.UserSession;

import java.util.Optional;
import java.time.LocalDateTime;

public interface UserSessionRepository
        extends JpaRepository<UserSession, Long> {

    Optional<UserSession> findByTokenJtiAndUser_Id(
            String tokenJti,
            Long userId
    );

    boolean existsByTokenJtiAndRevokedAtIsNullAndExpiresAtAfter(
            String tokenJti,
            LocalDateTime now
    );

    @Modifying
    @Query("update UserSession s set s.revokedAt = :now where s.user.id = :userId and s.revokedAt is null")
    int revokeAllByUserId(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}