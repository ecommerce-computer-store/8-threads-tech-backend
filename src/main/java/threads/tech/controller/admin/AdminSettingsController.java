package threads.tech.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.admin.UpdateAdminSettingsRequest;
import threads.tech.dto.response.admin.AdminSettingsResponse;
import threads.tech.service.admin.AdminNotificationService;
import threads.tech.service.admin.AdminSettingsService;

@RestController
@RequestMapping("/api/admin/settings")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final AdminSettingsService adminSettingsService;
    private final AdminNotificationService adminNotificationService;

    @GetMapping
    public ApiResponse<AdminSettingsResponse> getSettings(Authentication authentication) {
        String email = authentication != null ? authentication.getName() : null;
        return ApiResponse.success(adminSettingsService.getSettings(email));
    }

    @PutMapping
    public ApiResponse<AdminSettingsResponse> updateSettings(
            @Valid @RequestBody UpdateAdminSettingsRequest request,
            Authentication authentication
    ) {
        String email = authentication != null ? authentication.getName() : null;
        return ApiResponse.success(adminSettingsService.updateSettings(request, email));
    }

    @PostMapping("/send-daily-report")
    public ApiResponse<Void> sendDailyReportNow() {
        adminNotificationService.sendDailyReportNow();
        return ApiResponse.success("Đã gửi báo cáo hằng ngày.", null);
    }
}
