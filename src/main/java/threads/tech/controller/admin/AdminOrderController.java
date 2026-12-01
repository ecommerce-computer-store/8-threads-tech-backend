package threads.tech.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import threads.tech.common.api.ApiResponse;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.request.order.UpdateOrderStatusRequest;
import threads.tech.dto.response.order.AdminOrderListItemResponse;
import threads.tech.dto.response.order.OrderResponse;
import threads.tech.service.order.OrderService;

@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;

    @GetMapping
    public ApiResponse<PageResponse<AdminOrderListItemResponse>> getOrders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status
    ) {
        return ApiResponse.success("Lấy danh sách đơn hàng thành công",
                orderService.getAdminOrders(page, size, sortBy, sortDirection, search, status));
    }

    @GetMapping("/{orderCode}")
    public ApiResponse<OrderResponse> getOrderDetail(@PathVariable String orderCode) {
        return ApiResponse.success("Lấy chi tiết đơn hàng thành công",
                orderService.getAdminOrderDetail(orderCode));
    }

    @PatchMapping("/{orderCode}/status")
    public ApiResponse<OrderResponse> updateOrderStatus(
            Authentication authentication,
            @PathVariable String orderCode,
            @Valid @RequestBody UpdateOrderStatusRequest request
    ) {
        return ApiResponse.success("Cập nhật trạng thái đơn hàng thành công",
                orderService.updateAdminOrderStatus(
                        authentication.getName(), orderCode, request.getStatus(), request.getNote()));
    }
}
