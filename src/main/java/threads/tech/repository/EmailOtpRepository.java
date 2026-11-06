package threads.tech.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import threads.tech.entity.EmailOtp;

import java.util.Optional;

@Repository
public interface EmailOtpRepository
        extends JpaRepository<EmailOtp, Long> {

    Optional<EmailOtp> findTopByUser_IdAndPurposeAndVerifiedAtIsNullOrderByCreatedAtDesc(
            Long userId,
            String purpose
    );
}