package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import threads.tech.entity.AdminNotificationSettings;

import java.util.Optional;

public interface AdminNotificationSettingsRepository extends JpaRepository<AdminNotificationSettings, Long> {
    Optional<AdminNotificationSettings> findFirstByOrderByIdAsc();
}
