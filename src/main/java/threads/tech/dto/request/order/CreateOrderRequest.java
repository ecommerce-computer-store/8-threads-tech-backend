package threads.tech.dto.request.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CreateOrderRequest {

    /**
     * Đặt từ giỏ hàng: các dòng giỏ được chọn.
     * Chỉ được gửi MỘT trong hai: cartItemIds hoặc buyNow (OrderService kiểm tra).
     */
    @Size(max = 50, message = "Mỗi đơn hàng tối đa 50 dòng sản phẩm")
    private List<@NotNull Long> cartItemIds;

    /** Mua ngay: một biến thể, không đi qua giỏ hàng. */
    @Valid
    private BuyNowItem buyNow;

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

    /** Mã tỉnh sau sáp nhập. Tên tỉnh/xã do BE tra từ DB, FE không gửi tên. */
    @NotBlank(message = "Vui lòng chọn tỉnh/thành phố")
    @Size(max = 2)
    private String provinceCode;

    @NotBlank(message = "Vui lòng chọn phường/xã")
    @Size(max = 5)
    private String wardCode;

    @NotBlank(message = "Địa chỉ không được để trống")
    @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
    private String addressLine;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    private String customerNote;

    @Size(max = 50, message = "Mã khuyến mãi tối đa 50 ký tự")
    private String couponCode;

    @Getter
    @Setter
    public static class BuyNowItem {

        @NotNull(message = "Thiếu phiên bản sản phẩm")
        private Long productVariantId;

        @NotNull(message = "Thiếu số lượng")
        @Min(value = 1, message = "Số lượng phải từ 1")
        @Max(value = 99, message = "Số lượng tối đa 99")
        private Integer quantity;
    }
}