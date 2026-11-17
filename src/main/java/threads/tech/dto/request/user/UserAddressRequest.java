package threads.tech.dto.request.user;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserAddressRequest {
    @NotBlank(message = "Tên người nhận không được để trống")
    private String receiverName;

    private String addressType; // NHÀ RIÊNG, VĂN PHÒNG

    @NotBlank(message = "Số điện thoại không được để trống")
    private String receiverPhone;

    private String province;
    private String district;
    private String ward;

    @NotBlank(message = "Địa chỉ không được để trống")
    private String addressLine;

    private Boolean isDefault;
}
