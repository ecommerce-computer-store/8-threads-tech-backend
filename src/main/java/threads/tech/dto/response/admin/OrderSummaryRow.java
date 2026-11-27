package threads.tech.dto.response.admin;

import java.math.BigDecimal;

/** Kết quả gom nhóm từ JPQL: số đơn và tổng doanh thu (revenue có thể null khi không có đơn). */
public record OrderSummaryRow(Long orderCount, BigDecimal revenue) {}