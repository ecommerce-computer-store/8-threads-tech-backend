package threads.tech.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.coupon.CouponPreviewRequest;
import threads.tech.dto.response.coupon.CouponPreviewResponse;
import threads.tech.service.coupon.CouponService;

/** Khách hàng kiểm tra mã ở trang thanh toán. Cần đăng nhập (anyRequest().authenticated()). */
@RestController
@RequestMapping("/api/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    @PostMapping("/preview")
    public ApiResponse<CouponPreviewResponse> preview(
            Authentication authentication,
            @Valid @RequestBody CouponPreviewRequest request
    ) {
        return ApiResponse.success("Áp dụng mã khuyến mãi thành công",
                couponService.preview(authentication.getName(), request.getCode(), request.getSubtotal()));
    }
}