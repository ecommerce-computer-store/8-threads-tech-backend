package threads.tech.mapper;

import org.mapstruct.Mapper;
import threads.tech.dto.response.admin.AdminSettingsResponse;
import threads.tech.entity.AdminNotificationSettings;

@Mapper(componentModel = "spring")
public interface AdminSettingsMapper {

    // recipients: MapStruct tự map từng phần tử bằng toRecipientDto
    AdminSettingsResponse toResponse(AdminNotificationSettings settings);

    AdminSettingsResponse.RecipientDto toRecipientDto(
            AdminNotificationSettings.NotificationRecipient recipient
    );
}
