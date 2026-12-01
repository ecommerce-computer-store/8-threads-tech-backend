package threads.tech.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.aftersales.AdminApproveReturnRequest;
import threads.tech.dto.request.aftersales.AdminInspectReturnRequest;
import threads.tech.dto.request.aftersales.AdminReceiveReturnRequest;
import threads.tech.dto.request.aftersales.AdminRejectReturnRequest;
import threads.tech.dto.response.aftersales.AdminAfterSalesRequestResponse;
import threads.tech.service.aftersales.AdminAfterSalesService;

import java.util.List;

@RestController
@RequestMapping("/api/admin/after-sales/returns")
@RequiredArgsConstructor
public class AdminAfterSalesController {

    private final AdminAfterSalesService adminAfterSalesService;

    @GetMapping
    public ApiResponse<List<AdminAfterSalesRequestResponse>> getRequests(
            @RequestParam(required = false) String status
    ) {
        return ApiResponse.success(
                "Lấy danh sách yêu cầu RETURN thành công",
                adminAfterSalesService.getReturnRequests(status)
        );
    }

    @GetMapping("/{id}")
    public ApiResponse<AdminAfterSalesRequestResponse> getDetail(
            @PathVariable Long id
    ) {
        return ApiResponse.success(
                "Lấy chi tiết yêu cầu RETURN thành công",
                adminAfterSalesService.getReturnDetail(id)
        );
    }

    @PutMapping("/{id}/approve")
    public ApiResponse<AdminAfterSalesRequestResponse> approve(
            @PathVariable Long id,
            @RequestBody(required = false)
            AdminApproveReturnRequest request,
            Authentication authentication
    ) {
        String adminNote = request != null
                ? request.getAdminNote()
                : null;

        return ApiResponse.success(
                "Chấp nhận yêu cầu RETURN thành công",
                adminAfterSalesService.approveReturn(
                        id,
                        authentication.getName(),
                        adminNote
                )
        );
    }

    @PutMapping("/{id}/reject")
    public ApiResponse<AdminAfterSalesRequestResponse> reject(
            @PathVariable Long id,
            @Valid @RequestBody AdminRejectReturnRequest request,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Từ chối yêu cầu RETURN thành công",
                adminAfterSalesService.rejectReturn(
                        id,
                        authentication.getName(),
                        request.getRejectReason()
                )
        );
    }

    @PutMapping("/{id}/receive")
    public ApiResponse<AdminAfterSalesRequestResponse> receive(
            @PathVariable Long id,
            @Valid @RequestBody AdminReceiveReturnRequest request,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Xác nhận nhận hàng hoàn trả thành công",
                adminAfterSalesService.receiveReturn(
                        id,
                        authentication.getName(),
                        request
                )
        );
    }

    @PutMapping("/{id}/inspect")
    public ApiResponse<AdminAfterSalesRequestResponse> inspect(
            @PathVariable Long id,
            @Valid @RequestBody AdminInspectReturnRequest request,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Bắt đầu kiểm tra hàng hoàn trả thành công",
                adminAfterSalesService.inspectReturn(
                        id,
                        authentication.getName(),
                        request
                )
        );
    }

    @PutMapping("/{id}/complete-inspection")
    public ApiResponse<AdminAfterSalesRequestResponse> completeInspection(
            @PathVariable Long id,
            @Valid @RequestBody AdminInspectReturnRequest request,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Hoàn tất kiểm tra hàng hoàn trả thành công",
                adminAfterSalesService.completeInspection(
                        id,
                        authentication.getName(),
                        request
                )
        );
    }
}