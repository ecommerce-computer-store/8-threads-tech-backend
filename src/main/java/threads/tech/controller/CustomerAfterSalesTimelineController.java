package threads.tech.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.response.aftersales.AfterSalesTimelineResponse;
import threads.tech.dto.response.aftersales.CustomerAfterSalesSummaryResponse;
import threads.tech.service.aftersales.CustomerAfterSalesTimelineService;

import java.util.List;

@RestController
@RequestMapping("/api/after-sales/requests")
@RequiredArgsConstructor
public class CustomerAfterSalesTimelineController {

    private final CustomerAfterSalesTimelineService timelineService;

    // Danh sách yêu cầu đổi/trả của tôi (kèm % tiến độ)
    @GetMapping
    public ApiResponse<List<CustomerAfterSalesSummaryResponse>> getMyRequests(
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Lấy danh sách yêu cầu đổi/trả thành công",
                timelineService.getMyRequests(authentication.getName())
        );
    }

    // Tiến độ chi tiết: các bước + lịch sử ADMIN xử lý
    @GetMapping("/{requestId}/timeline")
    public ApiResponse<AfterSalesTimelineResponse> getTimeline(
            @PathVariable Long requestId,
            Authentication authentication
    ) {
        return ApiResponse.success(
                "Lấy tiến độ yêu cầu đổi/trả thành công",
                timelineService.getTimeline(
                        requestId,
                        authentication.getName()
                )
        );
    }
}
