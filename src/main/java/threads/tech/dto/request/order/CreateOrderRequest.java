package threads.tech.dto.request.order;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CreateOrderRequest {

    @NotEmpty(message = "Vui lòng chọn sản phẩm")
    @Size(max = 50, message = "Mỗi đơn hàng tối đa 50 dòng sản phẩm")
    private List<@NotNull Long> cartItemIds;

    @NotBlank(message = "Vui lòng chọn phương thức vận chuyển")
    @Size(max = 50)
    private String shippingMethodCode;

    /** Không bắt buộc: bỏ trống thì mặc định COD. Hiện chỉ hỗ trợ COD. */
    @Size(max = 20)
    private String paymentMethod;

    @NotBlank(message = "Tên người nhận không được để trống")
    @Size(max = 150, message = "Tên người nhận tối đa 150 ký tự")
    private String customerName;

    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không hợp lệ")
    @Size(max = 190, message = "Email tối đa 190 ký tự")
    private String customerEmail;

    @NotBlank(message = "Số điện thoại không được để trống")
    @Pattern(regexp = "^[0-9+()\\-\\s.]{8,20}$", message = "Số điện thoại không hợp lệ")
    private String customerPhone;

    @NotBlank(message = "Tỉnh/thành phố không được để trống")
    @Size(max = 120)
    private String province;

    @NotBlank(message = "Quận/huyện không được để trống")
    @Size(max = 120)
    private String district;

    @NotBlank(message = "Phường/xã không được để trống")
    @Size(max = 120)
    private String ward;

    @NotBlank(message = "Địa chỉ không được để trống")
    @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
    private String addressLine;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    private String customerNote;
}
