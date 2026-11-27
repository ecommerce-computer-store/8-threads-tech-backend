package threads.tech.service.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.admin.DashboardResponse;
import threads.tech.dto.response.admin.DashboardResponse.DailyRevenue;
import threads.tech.dto.response.admin.DashboardResponse.Metric;
import threads.tech.dto.response.admin.DashboardResponse.RecentOrder;
import threads.tech.dto.response.admin.DashboardResponse.Tasks;
import threads.tech.dto.response.admin.DashboardResponse.TopProduct;
import threads.tech.dto.response.admin.OrderSummaryRow;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.ProductVariantRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    /**
     * Đơn được tính doanh thu: đã đặt thành công và chưa hủy.
     * Bỏ PENDING_PAYMENT (chưa trả tiền online) và CANCELLED.
     */
    static final List<String> REVENUE_STATUSES = List.of("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED");

    static final int LOW_STOCK_THRESHOLD = 10;
    private static final int MAX_DAYS = 90;

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductVariantRepository productVariantRepository;

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(int days) {
        if (days < 1 || days > MAX_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "Số ngày thống kê phải từ 1 đến " + MAX_DAYS);
        }

        // Kỳ này: [from, to) — tính cả ngày hôm nay
        LocalDate toDate = LocalDate.now();
        LocalDate fromDate = toDate.minusDays(days - 1L);
        LocalDateTime from = fromDate.atStartOfDay();
        LocalDateTime to = toDate.plusDays(1).atStartOfDay();

        // Kỳ trước có cùng độ dài, nằm ngay trước kỳ này
        LocalDateTime prevFrom = from.minusDays(days);

        OrderSummaryRow current = orderRepository.summarize(REVENUE_STATUSES, from, to);
        OrderSummaryRow previous = orderRepository.summarize(REVENUE_STATUSES, prevFrom, from);

        BigDecimal curRevenue = nz(current.revenue());
        BigDecimal prevRevenue = nz(previous.revenue());
        BigDecimal curOrders = BigDecimal.valueOf(nz(current.orderCount()));
        BigDecimal prevOrders = BigDecimal.valueOf(nz(previous.orderCount()));
        BigDecimal curItems = BigDecimal.valueOf(nz(orderItemRepository.sumQuantity(REVENUE_STATUSES, from, to)));
        BigDecimal prevItems = BigDecimal.valueOf(nz(orderItemRepository.sumQuantity(REVENUE_STATUSES, prevFrom, from)));

        return new DashboardResponse(
                fromDate,
                toDate,
                days,
                metric(curRevenue, prevRevenue),
                metric(curOrders, prevOrders),
                metric(curItems, prevItems),
                metric(average(curRevenue, curOrders), average(prevRevenue, prevOrders)),
                buildDailyRevenue(fromDate, toDate, from, to),
                buildTasks(),
                buildRecentOrders(),
                buildTopProducts(from, to),
                LocalDateTime.now()
        );
    }

    /** Biểu đồ: lấy doanh thu đã gom theo ngày, rồi điền 0 cho ngày không có đơn. */
    private List<DailyRevenue> buildDailyRevenue(LocalDate fromDate, LocalDate toDate,
                                                 LocalDateTime from, LocalDateTime to) {
        Map<LocalDate, Object[]> byDay = new HashMap<>();
        for (Object[] row : orderRepository.dailyRevenue(REVENUE_STATUSES, from, to)) {
            byDay.put(toLocalDate(row[0]), row);
        }

        List<DailyRevenue> result = new ArrayList<>();
        for (LocalDate day = fromDate; !day.isAfter(toDate); day = day.plusDays(1)) {
            Object[] row = byDay.get(day);
            BigDecimal revenue = row == null ? BigDecimal.ZERO : toBigDecimal(row[1]);
            long count = row == null ? 0 : ((Number) row[2]).longValue();
            result.add(new DailyRevenue(day, revenue, count));
        }
        return result;
    }

    private Tasks buildTasks() {
        return new Tasks(
                orderRepository.countByStatus("PENDING"),
                orderRepository.countByStatus("CONFIRMED"),
                productVariantRepository.countByStatusAndStockQuantityLessThan("ACTIVE", LOW_STOCK_THRESHOLD),
                LOW_STOCK_THRESHOLD
        );
    }

    private List<RecentOrder> buildRecentOrders() {
        return orderRepository.findTop5ByOrderByCreatedAtDesc().stream()
                .map(o -> new RecentOrder(o.getOrderCode(), o.getCustomerName(), o.getCreatedAt(),
                        o.getTotalAmount(), o.getStatus()))
                .toList();
    }

    private List<TopProduct> buildTopProducts(LocalDateTime from, LocalDateTime to) {
        return orderItemRepository.findTopProducts(REVENUE_STATUSES, from, to, PageRequest.of(0, 5)).stream()
                .map(r -> new TopProduct(r.productId(), r.productName(), r.imageUrl(),
                        nz(r.soldQuantity()), nz(r.revenue())))
                .toList();
    }

    // ===================== Hàm phụ =====================

    static Metric metric(BigDecimal current, BigDecimal previous) {
        Double change = null;
        if (previous.signum() != 0) {
            change = current.subtract(previous)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(previous, 1, RoundingMode.HALF_UP)
                    .doubleValue();
        }
        return new Metric(current, previous, change);
    }

    static BigDecimal average(BigDecimal revenue, BigDecimal orders) {
        return orders.signum() == 0 ? BigDecimal.ZERO : revenue.divide(orders, 0, RoundingMode.HALF_UP);
    }

    /** Native query trả kiểu ngày tùy driver: java.sql.Date hoặc LocalDate. */
    private static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate d) return d;
        if (value instanceof java.sql.Date d) return d.toLocalDate();
        if (value instanceof LocalDateTime dt) return dt.toLocalDate();
        return LocalDate.parse(value.toString());
    }

    private static BigDecimal toBigDecimal(Object value) {
        if (value == null) return BigDecimal.ZERO;
        if (value instanceof BigDecimal b) return b;
        return new BigDecimal(value.toString());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
