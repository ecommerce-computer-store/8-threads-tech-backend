package threads.tech.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import threads.tech.dto.response.user.UserOrderResponse;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileResponse {
    // Các trường cũ đang dùng ở AuthService
    private Long id;
    private String fullName;
    private String email;
    private String phone;
    private String status;
    private LocalDateTime createdAt;
    private List<String> roles;

    // Các trường bổ sung cho trang Hồ sơ cá nhân
    private LocalDate dateOfBirth;
    private String gender;
    private Boolean receiveNewsletter;
    private DefaultAddressSummary defaultAddress;
    private UserOrderResponse latestOrder;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DefaultAddressSummary {
        private Long id;
        private String receiverName;
        private String receiverPhone;
        private String addressType;
        private String fullAddress;
    }
}