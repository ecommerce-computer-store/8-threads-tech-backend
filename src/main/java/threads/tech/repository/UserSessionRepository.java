package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;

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
}