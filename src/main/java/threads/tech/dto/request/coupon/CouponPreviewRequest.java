package threads.tech.dto.request.coupon;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class CouponPreviewRequest {

    @NotBlank(message = "Vui lòng nhập mã khuyến mãi")
    @Size(max = 50)
    private String code;

    @NotNull(message = "Thiếu tạm tính")
    @PositiveOrZero
    private BigDecimal subtotal;
}