package threads.tech.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.response.payment.PaymentMethodResponse;
import threads.tech.dto.response.payment.PaymentStatusResponse;
import threads.tech.dto.response.payment.PaymentUrlResponse;
import threads.tech.service.payment.PaymentService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @GetMapping("/methods")
    public ApiResponse<List<PaymentMethodResponse>> getMethods() {
        return ApiResponse.success("Lấy danh sách phương thức thanh toán thành công",
                paymentService.getMethods());
    }

    @PostMapping("/{orderCode}/start")
    public ApiResponse<PaymentUrlResponse> startPayment(Authentication authentication,
                                                        @PathVariable String orderCode,
                                                        HttpServletRequest request) {
        String url = paymentService.startPayment(authentication.getName(), orderCode, clientIp(request));
        return ApiResponse.success("Tạo liên kết thanh toán thành công", new PaymentUrlResponse(url));
    }

    @GetMapping("/vnpay/ipn")
    public Map<String, String> vnpayIpn(@RequestParam Map<String, String> params) {
        try {
            return switch (paymentService.handleVnpayIpn(params)) {
                case SUCCESS -> vnpayReply("00", "Confirm Success");
                case ALREADY_PROCESSED -> vnpayReply("02", "Order already confirmed");
                case NOT_FOUND -> vnpayReply("01", "Order not found");
                case AMOUNT_MISMATCH -> vnpayReply("04", "Invalid amount");
                case INVALID_SIGNATURE -> vnpayReply("97", "Invalid signature");
            };
        } catch (RuntimeException e) {
            log.error("Lỗi xử lý IPN VNPAY", e);
            return vnpayReply("99", "Unknown error");
        }
    }

    @PostMapping("/momo/ipn")
    public ResponseEntity<Void> momoIpn(@RequestBody Map<String, Object> body) {
        Map<String, String> params = new HashMap<>();
        body.forEach((k, v) -> params.put(k, v == null ? "" : String.valueOf(v)));

        PaymentService.IpnResult result = paymentService.handleMomoIpn(params);
        if (result != PaymentService.IpnResult.SUCCESS && result != PaymentService.IpnResult.ALREADY_PROCESSED)
            log.warn("IPN MoMo bị từ chối ({}) cho orderId {}", result, params.get("orderId"));

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{orderCode}/status")
    public ApiResponse<PaymentStatusResponse> getStatus(Authentication authentication,
                                                        @PathVariable String orderCode) {
        return ApiResponse.success("Lấy trạng thái thanh toán thành công",
                paymentService.getStatus(authentication.getName(), orderCode));
    }

    @PostMapping("/{orderCode}/confirm-return")
    public ApiResponse<PaymentStatusResponse> confirmReturn(Authentication authentication,
                                                            @PathVariable String orderCode,
                                                            @RequestBody Map<String, String> params) {
        return ApiResponse.success("Xác nhận kết quả thanh toán thành công",
                paymentService.confirmReturn(authentication.getName(), orderCode, params));
    }

    private static Map<String, String> vnpayReply(String code, String message) {
        return Map.of("RspCode", code, "Message", message);
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }
}
