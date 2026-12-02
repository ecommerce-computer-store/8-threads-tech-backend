package threads.tech.controller.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.response.admin.StatisticsResponse;
import threads.tech.service.admin.AdminStatisticsService;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/statistics")
@RequiredArgsConstructor
public class AdminStatisticsController {

    private final AdminStatisticsService statisticsService;

    @GetMapping
    public ApiResponse<StatisticsResponse> getStatistics(
            @RequestParam(defaultValue = "7") int days,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long categoryId
    ) {
        return ApiResponse.success(
                "Lấy dữ liệu thống kê thành công",
                statisticsService.getStatistics(days, fromDate, toDate, categoryId)
        );
    }
}
