package threads.tech.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import threads.tech.entity.AdminNotificationSettings;

import java.util.Optional;

public interface AdminNotificationSettingsRepository extends JpaRepository<AdminNotificationSettings, Long> {
    Optional<AdminNotificationSettings> findFirstByOrderByIdAsc();

    @Modifying
    @Query(value = "DELETE FROM admin_notification_recipients WHERE settings_id = :settingsId", nativeQuery = true)
    void deleteRecipientsBySettingsId(@Param("settingsId") Long settingsId);

    @Modifying
    @Query(
            value = "INSERT INTO admin_notification_recipients (settings_id, sort_order, channel_type, target, enabled) " +
                    "VALUES (:settingsId, :sortOrder, :channelType, :target, :enabled)",
            nativeQuery = true
    )
    void insertRecipient(
            @Param("settingsId") Long settingsId,
            @Param("sortOrder") int sortOrder,
            @Param("channelType") String channelType,
            @Param("target") String target,
            @Param("enabled") boolean enabled
    );
}
