package threads.tech.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.response.order.ShippingMethodResponse;
import threads.tech.service.ShippingMethodService;

import java.util.List;

@RestController
@RequestMapping("/api/shipping-methods")
@RequiredArgsConstructor
public class ShippingMethodController {

    private final ShippingMethodService shippingMethodService;

    @GetMapping
    public ApiResponse<List<ShippingMethodResponse>> getShippingMethods() {
        return ApiResponse.success(
                "Lấy danh sách phương thức vận chuyển thành công",
                shippingMethodService.getActiveMethods()
        );
    }
}
