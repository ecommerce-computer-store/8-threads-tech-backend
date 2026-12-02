package threads.tech.dto.response.aftersales;

import java.time.LocalDateTime;

/**
 * Một dòng trong danh sách "Yêu cầu đổi/trả của tôi".
 */
public record CustomerAfterSalesSummaryResponse(
        Long id,
        String requestCode,
        String type,
        String orderCode,
        Long orderItemId,
        String productName,
        String productImageUrl,
        Integer quantity,
        String status,
        String statusLabel,
        Integer progressPercent,
        boolean finished,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
