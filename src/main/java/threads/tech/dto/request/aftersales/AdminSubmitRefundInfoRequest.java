package threads.tech.dto.request.aftersales;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * ADMIN nhập thông tin để chuyển khoản hoàn tiền cho khách.
 * Thông tin này được gửi cho quản lý duyệt qua Telegram.
 */
@Getter
@Setter
public class AdminSubmitRefundInfoRequest {

    @NotNull(message = "Vui lòng nhập số tiền hoàn")
    @DecimalMin(value = "1", message = "Số tiền hoàn phải lớn hơn 0")
    private BigDecimal amount;

    // VNPAY / MOMO / BANK_TRANSFER, mặc định chuyển khoản
    private String method;

    @NotBlank(message = "Vui lòng nhập tên ngân hàng")
    @Size(max = 150, message = "Tên ngân hàng tối đa 150 ký tự")
    private String bankName;

    @NotBlank(message = "Vui lòng nhập số tài khoản")
    @Pattern(regexp = "^[0-9 ]{6,30}$", message = "Số tài khoản chỉ gồm chữ số (6-30 ký tự)")
    private String bankAccountNumber;

    @NotBlank(message = "Vui lòng nhập tên chủ tài khoản")
    @Size(max = 150, message = "Tên chủ tài khoản tối đa 150 ký tự")
    private String bankAccountName;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    private String adminNote;
}