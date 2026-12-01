package threads.tech.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import threads.tech.common.api.ApiResponse;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.request.admin.UpdateCustomerStatusRequest;
import threads.tech.dto.response.admin.AdminCustomerResponse;
import threads.tech.dto.response.admin.AdminCustomerStatsResponse;
import threads.tech.service.admin.AdminCustomerService;

@RestController
@RequestMapping("/api/admin/customers")
@RequiredArgsConstructor
public class AdminCustomerController {

    private final AdminCustomerService customerService;

    @GetMapping
    public ApiResponse<PageResponse<AdminCustomerResponse>> getCustomers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "desc") String sortDirection,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status
    ) {
        return ApiResponse.success("Lấy danh sách khách hàng thành công",
                customerService.getCustomers(page, size, sortDirection, search, status));
    }

    @GetMapping("/stats")
    public ApiResponse<AdminCustomerStatsResponse> getStats() {
        return ApiResponse.success("Lấy thống kê khách hàng thành công",
                customerService.getStats());
    }

    @GetMapping("/{id}")
    public ApiResponse<AdminCustomerResponse> getCustomerDetail(@PathVariable Long id) {
        return ApiResponse.success("Lấy chi tiết khách hàng thành công",
                customerService.getCustomerDetail(id));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<AdminCustomerResponse> updateCustomerStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateCustomerStatusRequest request
    ) {
        return ApiResponse.success("Cập nhật trạng thái khách hàng thành công",
                customerService.updateCustomerStatus(id, request));
    }
}
