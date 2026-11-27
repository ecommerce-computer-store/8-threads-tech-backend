package threads.tech.dto.response.admin;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Dữ liệu cho trang Tổng quan (Dashboard) của Admin.
 * Dùng record: chỉ chứa dữ liệu, bất biến, Jackson tự chuyển sang JSON.
 */
public record DashboardResponse(
        LocalDate fromDate,
        LocalDate toDate,
        int days,
        Metric revenue,
        Metric orders,
        Metric itemsSold,
        Metric averageOrderValue,
        List<DailyRevenue> dailyRevenue,
        Tasks tasks,
        List<RecentOrder> recentOrders,
        List<TopProduct> topProducts,
        LocalDateTime generatedAt
) {

    /** Một chỉ số: giá trị kỳ này, kỳ trước và % thay đổi (null nếu kỳ trước = 0). */
    public record Metric(BigDecimal value, BigDecimal previous, Double changePercent) {}

    /** Một điểm trên biểu đồ doanh thu theo ngày. */
    public record DailyRevenue(LocalDate date, BigDecimal revenue, long orderCount) {}

    /** Các việc cần xử lý (không phụ thuộc khoảng thời gian). */
    public record Tasks(long pendingConfirm, long waitingShipment, long lowStockVariants, int lowStockThreshold) {}

    public record RecentOrder(String orderCode, String customerName, LocalDateTime createdAt,
                              BigDecimal totalAmount, String status) {}

    public record TopProduct(Long productId, String name, String imageUrl,
                             long soldQuantity, BigDecimal revenue) {}
}