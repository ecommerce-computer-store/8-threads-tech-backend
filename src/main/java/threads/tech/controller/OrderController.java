package threads.tech.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.order.CancelOrderRequest;
import threads.tech.dto.request.order.CreateOrderRequest;
import threads.tech.dto.response.order.OrderResponse;
import threads.tech.service.order.OrderService;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OrderResponse> createOrder(
            Authentication authentication,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        OrderResponse response = orderService.createOrder(
                authentication.getName(),
                request
        );

        return ApiResponse.success("Đặt hàng thành công", response);
    }

    @GetMapping("/my-orders")
    public ApiResponse<List<OrderResponse>> getMyOrders(
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Lấy danh sách đơn hàng thành công",
                orderService.getMyOrders(authentication.getName())
        );
    }

    @GetMapping("/{orderCode}")
    public ApiResponse<OrderResponse> getOrderDetail(
            Authentication authentication,
            @PathVariable String orderCode
    ) {
        return ApiResponse.success(
                "Lấy chi tiết đơn hàng thành công",
                orderService.getOrderDetail(authentication.getName(), orderCode)
        );
    }

    /** Khách hủy đơn đang chờ xác nhận. Tồn kho được hoàn lại trong cùng giao dịch. */
    @PostMapping("/{orderCode}/cancel")
    public ApiResponse<OrderResponse> cancelOrder(
            Authentication authentication,
            @PathVariable String orderCode,
            @Valid @RequestBody CancelOrderRequest request
    ) {

        return ApiResponse.success("Hủy đơn hàng thành công",
                orderService.cancelOrder(authentication.getName(), orderCode, request.getReason()));
    }

    // Khách xác nhận đã nhận hàng
    @PostMapping("/{orderCode}/confirm-received")
    public ApiResponse<OrderResponse> confirmReceived(
            Authentication authentication,
            @PathVariable String orderCode
    ) {
        return ApiResponse.success("Đã xác nhận nhận hàng",
                orderService.confirmReceived(authentication.getName(), orderCode));
    }
}
