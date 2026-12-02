package threads.tech.dto.response.aftersales;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Tiến độ xử lý một yêu cầu đổi/trả, trả về cho CUSTOMER.
 *
 * - steps: các bước cố định để FE vẽ thanh tiến độ (stepper)
 * - history: nhật ký chi tiết từng lần ADMIN chuyển trạng thái
 */
public record AfterSalesTimelineResponse(
        Long id,
        String requestCode,
        String type,
        String orderCode,
        String productName,
        Integer quantity,

        String currentStatus,
        String currentStatusLabel,

        // Gợi ý việc khách cần làm / đang chờ gì (có thể null)
        String nextAction,

        // 0 - 100, để FE vẽ progress bar
        Integer progressPercent,

        // true khi yêu cầu đã kết thúc (hoàn tất / bị từ chối / bị hủy)
        boolean finished,

        String rejectReason,
        LocalDateTime createdAt,

        List<Step> steps,
        List<HistoryItem> history,
        RefundInfo refund
) {

    /**
     * state:
     *  DONE      - đã xong
     *  CURRENT   - đang ở bước này
     *  UPCOMING  - chưa tới
     *  FAILED    - dừng ở bước này (bị từ chối)
     *  CANCELLED - dừng ở bước này (bị hủy)
     *  SKIPPED   - không còn thực hiện vì yêu cầu đã dừng trước đó
     */
    public record Step(
            String key,
            String title,
            String description,
            String state,
            LocalDateTime completedAt
    ) {
    }

    public record HistoryItem(
            String oldStatus,
            String status,
            String label,
            String note,
            LocalDateTime createdAt
    ) {
    }

    public record RefundInfo(
            String status,
            String statusLabel,
            BigDecimal amount,
            String method
    ) {
    }
}
