package threads.tech.dto.request.coupon;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class CouponRequest {
    @NotBlank
    @Size(min = 2, max = 50)
    private String code;

    @NotBlank
    @Size(min = 2, max = 150)
    private String name;

    @Size(max = 500)
    private String description;

    @NotBlank
    private String discountType;

    @NotNull
    @DecimalMin(value = "0.01")
    @DecimalMax(value = "9999999999999")
    private BigDecimal discountValue;

    @NotNull
    @DecimalMin(value = "0.00")
    @DecimalMax(value = "9999999999999")
    private BigDecimal minOrderValue;

    @DecimalMin(value = "0.01")
    @DecimalMax(value = "9999999999999")
    private BigDecimal maxDiscountAmount;

    @Min(1)
    private Integer usageLimit;

    @NotNull
    @Min(1)
    private Integer perUserUsageLimit;

    @NotNull
    private LocalDateTime startsAt;

    @NotNull
    private LocalDateTime expiresAt;

    @NotBlank
    private String status;
}
