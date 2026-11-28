package threads.tech.dto.request.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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

    private String addressType; // Nhà riêng, Văn phòng, Khác

    @NotBlank(message = "Số điện thoại không được để trống")
    private String receiverPhone;

    /** Mã tỉnh sau sáp nhập (VD "79"). Tên tỉnh do BE tra từ bảng provinces. */
    @NotBlank(message = "Vui lòng chọn tỉnh/thành phố")
    @Size(max = 2)
    private String provinceCode;

    /** Mã phường/xã (VD "26734"). Phải thuộc provinceCode. */
    @NotBlank(message = "Vui lòng chọn phường/xã")
    @Size(max = 5)
    private String wardCode;

    /** Số nhà, tên đường */
    @NotBlank(message = "Địa chỉ không được để trống")
    @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
    private String addressLine;

    private Boolean isDefault;
}