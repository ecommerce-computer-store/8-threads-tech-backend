package threads.tech.common.constant;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Định nghĩa dùng chung cho các chỉ số doanh thu và thống kê admin.
 * Mọi màn hình (Dashboard, Statistics, Customer, Notification) đều dùng chung tập trạng thái
 * và công thức tính toán tại đây để đảm bảo nhất quán tuyệt đối.
 */
public final class RevenueMetrics {

    private RevenueMetrics() {}

    /**
     * Đơn hàng hợp lệ được tính doanh thu: đã xác nhận trở lên.
     * Loại trừ PENDING (chờ xác nhận), PENDING_PAYMENT (chưa thanh toán online) và CANCELLED (đã hủy).
     */
    public static final List<String> REVENUE_STATUSES = List.of(
            "CONFIRMED", "SHIPPING", "DELIVERED"
    );

    public record MetricValues(BigDecimal current, BigDecimal previous, Double changePercent) {}

    /** Tính % thay đổi giữa kỳ hiện tại và kỳ trước; trả về null nếu kỳ trước bằng 0. */
    public static MetricValues computeMetric(BigDecimal current, BigDecimal previous) {
        BigDecimal cur = current == null ? BigDecimal.ZERO : current;
        BigDecimal prev = previous == null ? BigDecimal.ZERO : previous;
        Double change = null;
        if (prev.signum() != 0) {
            change = cur.subtract(prev)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(prev.abs(), 1, RoundingMode.HALF_UP)
                    .doubleValue();
        }
        return new MetricValues(cur, prev, change);
    }

    /** Giá trị đơn trung bình = Doanh thu gộp / Số đơn hợp lệ (làm tròn đến đồng). */
    public static BigDecimal averageOrderValue(BigDecimal grossRevenue, BigDecimal orderCount) {
        if (orderCount == null || orderCount.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal rev = grossRevenue == null ? BigDecimal.ZERO : grossRevenue;
        return rev.divide(orderCount, 0, RoundingMode.HALF_UP);
    }

    public static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    public static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
