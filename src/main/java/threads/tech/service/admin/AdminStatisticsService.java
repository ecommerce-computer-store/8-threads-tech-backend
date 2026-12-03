package threads.tech.service.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.common.constant.RevenueMetrics;
import threads.tech.dto.response.admin.OrderSummaryRow;
import threads.tech.dto.response.admin.StatisticsResponse;
import threads.tech.dto.response.admin.StatisticsResponse.*;
import threads.tech.entity.Category;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.AfterSalesExchangeRepository;
import threads.tech.repository.AfterSalesRefundRepository;
import threads.tech.repository.AfterSalesRequestRepository;
import threads.tech.repository.CategoryRepository;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AdminStatisticsService {

    static final List<String> REVENUE_STATUSES = RevenueMetrics.REVENUE_STATUSES;
    private static final int MAX_DAYS = 365;

    private static final Set<AfterSalesConstants.RequestStatus> REJECTED_OR_CANCELLED_STATUSES = Set.of(
            AfterSalesConstants.RequestStatus.REJECTED,
            AfterSalesConstants.RequestStatus.REFUND_REJECTED,
            AfterSalesConstants.RequestStatus.CANCELLED
    );

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CategoryRepository categoryRepository;
    private final AfterSalesRequestRepository afterSalesRequestRepository;
    private final AfterSalesRefundRepository afterSalesRefundRepository;
    private final AfterSalesExchangeRepository afterSalesExchangeRepository;

    @Transactional(readOnly = true)
    public StatisticsResponse getStatistics(int days, LocalDate fromDateParam, LocalDate toDateParam, Long categoryId) {
        LocalDate toDate;
        LocalDate fromDate;
        int actualDays;

        if (fromDateParam != null && toDateParam != null) {
            if (fromDateParam.isAfter(toDateParam)) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "Ngày bắt đầu không được lớn hơn ngày kết thúc");
            }
            actualDays = (int) (ChronoUnit.DAYS.between(fromDateParam, toDateParam) + 1);
            if (actualDays > MAX_DAYS) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "Khoảng thời gian thống kê tối đa là " + MAX_DAYS + " ngày");
            }
            fromDate = fromDateParam;
            toDate = toDateParam;
        } else {
            if (days < 1 || days > MAX_DAYS) {
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "Số ngày thống kê phải từ 1 đến " + MAX_DAYS);
            }
            actualDays = days;
            toDate = LocalDate.now();
            fromDate = toDate.minusDays(days - 1L);
        }

        LocalDate prevToDate = fromDate.minusDays(1);
        LocalDate prevFromDate = fromDate.minusDays(actualDays);

        LocalDateTime from = fromDate.atStartOfDay();
        LocalDateTime to = toDate.plusDays(1).atStartOfDay();
        LocalDateTime prevFrom = prevFromDate.atStartOfDay();

        OrderSummaryRow current = orderRepository.summarize(REVENUE_STATUSES, from, to);
        OrderSummaryRow previous = orderRepository.summarize(REVENUE_STATUSES, prevFrom, from);

        BigDecimal curGrossRevenue = nz(current == null ? null : current.revenue());
        BigDecimal prevGrossRevenue = nz(previous == null ? null : previous.revenue());
        long curOrderCount = nz(current == null ? null : current.orderCount());
        long prevOrderCount = nz(previous == null ? null : previous.orderCount());

        List<Object[]> curRefundRows = afterSalesRefundRepository.summarizeByStatusBetween(from, to);
        BigDecimal curRefunded = extractSuccessRefundAmount(curRefundRows);
        BigDecimal prevRefunded = extractSuccessRefundAmount(
                afterSalesRefundRepository.summarizeByStatusBetween(prevFrom, from));

        BigDecimal curNetRevenue = curGrossRevenue.subtract(curRefunded).max(BigDecimal.ZERO);
        BigDecimal prevNetRevenue = prevGrossRevenue.subtract(prevRefunded).max(BigDecimal.ZERO);

        BigDecimal curOrdersBd = BigDecimal.valueOf(curOrderCount);
        BigDecimal prevOrdersBd = BigDecimal.valueOf(prevOrderCount);

        BigDecimal curItems = BigDecimal.valueOf(nz(orderItemRepository.sumQuantity(REVENUE_STATUSES, from, to)));
        BigDecimal prevItems = BigDecimal.valueOf(nz(orderItemRepository.sumQuantity(REVENUE_STATUSES, prevFrom, from)));

        BigDecimal curAov = RevenueMetrics.averageOrderValue(curGrossRevenue, curOrdersBd);
        BigDecimal prevAov = RevenueMetrics.averageOrderValue(prevGrossRevenue, prevOrdersBd);

        List<Object[]> curBreakdownRows = orderRepository.summarizeBreakdown(REVENUE_STATUSES, from, to);
        List<Object[]> prevBreakdownRows = orderRepository.summarizeBreakdown(REVENUE_STATUSES, prevFrom, from);
        BigDecimal curShippingFee = extractShippingFee(curBreakdownRows);
        BigDecimal prevShippingFee = extractShippingFee(prevBreakdownRows);
        BigDecimal curRevenueExclShipping = curGrossRevenue.subtract(curShippingFee).max(BigDecimal.ZERO);
        BigDecimal prevRevenueExclShipping = prevGrossRevenue.subtract(prevShippingFee).max(BigDecimal.ZERO);

        List<Object[]> curExchangeRows = afterSalesExchangeRepository.summarizeBetween(from, to);
        List<Object[]> prevExchangeRows = afterSalesExchangeRepository.summarizeBetween(prevFrom, from);
        BigDecimal curExchangePriceDiff = extractExchangePriceDiff(curExchangeRows);
        BigDecimal prevExchangePriceDiff = extractExchangePriceDiff(prevExchangeRows);

        BigDecimal curReturnedOrders = BigDecimal.valueOf(
                afterSalesRequestRepository.countDistinctOrdersByTypeAndStatusNotInBetween(
                        AfterSalesConstants.Type.RETURN, REJECTED_OR_CANCELLED_STATUSES, from, to));
        BigDecimal prevReturnedOrders = BigDecimal.valueOf(
                afterSalesRequestRepository.countDistinctOrdersByTypeAndStatusNotInBetween(
                        AfterSalesConstants.Type.RETURN, REJECTED_OR_CANCELLED_STATUSES, prevFrom, from));

        RevenueBreakdown revenueBreakdown = buildRevenueBreakdown(curBreakdownRows, curGrossRevenue, curRefunded, curNetRevenue);
        OrderStatusSummary orderStatusSummary = buildOrderStatusSummary(from, to);
        List<DailyStat> dailyStats = buildDailyStats(fromDate, toDate, from, to);
        List<CategoryStat> categories = buildCategoryStats(from, to);
        List<PaymentMethodStat> paymentMethods = buildPaymentMethodStats(from, to);
        List<TopProductStat> topProducts = buildTopProducts(from, to, prevFrom, categoryId);
        AfterSalesStats afterSales = buildAfterSalesStats(from, to, curOrderCount, curRefundRows, curExchangeRows);

        return new StatisticsResponse(
                fromDate,
                toDate,
                prevFromDate,
                prevToDate,
                actualDays,
                metric(curGrossRevenue, prevGrossRevenue),
                metric(curNetRevenue, prevNetRevenue),
                metric(curRevenueExclShipping, prevRevenueExclShipping),
                metric(curShippingFee, prevShippingFee),
                metric(curRefunded, prevRefunded),
                metric(curExchangePriceDiff, prevExchangePriceDiff),
                metric(curReturnedOrders, prevReturnedOrders),
                metric(curOrdersBd, prevOrdersBd),
                metric(curItems, prevItems),
                metric(curAov, prevAov),
                revenueBreakdown,
                orderStatusSummary,
                dailyStats,
                categories,
                paymentMethods,
                topProducts,
                afterSales,
                LocalDateTime.now()
        );
    }

    private static Metric metric(BigDecimal current, BigDecimal previous) {
        RevenueMetrics.MetricValues mv = RevenueMetrics.computeMetric(current, previous);
        return new Metric(mv.current(), mv.previous(), mv.changePercent());
    }

    private BigDecimal extractShippingFee(List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return toBigDecimal(rows.get(0)[2]);
    }

    private BigDecimal extractExchangePriceDiff(List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return toBigDecimal(rows.get(0)[2]);
    }

    private RevenueBreakdown buildRevenueBreakdown(List<Object[]> rows,
                                                   BigDecimal grossRevenue, BigDecimal refunded, BigDecimal netRevenue) {
        if (rows == null || rows.isEmpty()) {
            return new RevenueBreakdown(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    grossRevenue, refunded, netRevenue);
        }
        Object[] row = rows.get(0);
        return new RevenueBreakdown(
                toBigDecimal(row[0]),
                toBigDecimal(row[1]),
                toBigDecimal(row[2]),
                grossRevenue,
                refunded,
                netRevenue
        );
    }

    private BigDecimal extractSuccessRefundAmount(List<Object[]> rows) {
        BigDecimal total = BigDecimal.ZERO;
        for (Object[] row : rows) {
            if (row[0] == AfterSalesConstants.RefundStatus.SUCCESS) {
                total = total.add(toBigDecimal(row[2]));
            }
        }
        return total;
    }

    private OrderStatusSummary buildOrderStatusSummary(LocalDateTime from, LocalDateTime to) {
        Map<String, Long> counts = new HashMap<>();
        long total = 0;
        for (Object[] row : orderRepository.countByStatusBetween(from, to)) {
            String status = String.valueOf(row[0]);
            long count = toLong(row[1]);
            counts.put(status, count);
            total += count;
        }
        long cancelled = counts.getOrDefault("CANCELLED", 0L);
        double cancelRate = total == 0 ? 0.0 : round1(cancelled * 100.0 / total);

        return new OrderStatusSummary(
                total,
                counts.getOrDefault("PENDING_PAYMENT", 0L),
                counts.getOrDefault("PENDING", 0L),
                counts.getOrDefault("CONFIRMED", 0L),
                counts.getOrDefault("SHIPPING", 0L),
                counts.getOrDefault("DELIVERED", 0L),
                cancelled,
                cancelRate
        );
    }

    private List<DailyStat> buildDailyStats(LocalDate fromDate, LocalDate toDate,
                                            LocalDateTime from, LocalDateTime to) {
        Map<LocalDate, BigDecimal> revenueByDay = new HashMap<>();
        Map<LocalDate, Long> ordersByDay = new HashMap<>();
        for (Object[] row : orderRepository.dailyRevenue(REVENUE_STATUSES, from, to)) {
            LocalDate day = toLocalDate(row[0]);
            revenueByDay.put(day, toBigDecimal(row[1]));
            ordersByDay.put(day, toLong(row[2]));
        }

        Map<LocalDate, BigDecimal> refundByDay = new HashMap<>();
        for (Object[] row : afterSalesRefundRepository.dailyRefundAmount(
                AfterSalesConstants.RefundStatus.SUCCESS.name(), from, to)) {
            refundByDay.put(toLocalDate(row[0]), toBigDecimal(row[1]));
        }

        Map<LocalDate, Long> afterSalesByDay = new HashMap<>();
        for (Object[] row : afterSalesRequestRepository.dailyRequestCount(from, to)) {
            afterSalesByDay.put(toLocalDate(row[0]), toLong(row[1]));
        }

        List<DailyStat> result = new ArrayList<>();
        for (LocalDate day = fromDate; !day.isAfter(toDate); day = day.plusDays(1)) {
            result.add(new DailyStat(
                    day,
                    revenueByDay.getOrDefault(day, BigDecimal.ZERO),
                    ordersByDay.getOrDefault(day, 0L),
                    refundByDay.getOrDefault(day, BigDecimal.ZERO),
                    afterSalesByDay.getOrDefault(day, 0L)
            ));
        }
        return result;
    }

    private List<CategoryStat> buildCategoryStats(LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = orderItemRepository.summarizeByCategory(REVENUE_STATUSES, from, to);
        Map<Long, Object[]> statsByCategoryId = new LinkedHashMap<>();
        BigDecimal totalRevenue = BigDecimal.ZERO;
        for (Object[] row : rows) {
            Long catId = toLong(row[0]);
            statsByCategoryId.put(catId, row);
            totalRevenue = totalRevenue.add(toBigDecimal(row[3]));
        }

        List<CategoryStat> result = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();

        for (Category category : categoryRepository.findAll()) {
            Long catId = category.getId();
            seenIds.add(catId);
            Object[] row = statsByCategoryId.get(catId);
            long unitsSold = row == null ? 0L : toLong(row[2]);
            BigDecimal rev = row == null ? BigDecimal.ZERO : toBigDecimal(row[3]);
            double share = (totalRevenue.signum() == 0 || rev.signum() == 0) ? 0.0
                    : rev.multiply(BigDecimal.valueOf(100))
                    .divide(totalRevenue, 1, RoundingMode.HALF_UP)
                    .doubleValue();
            result.add(new CategoryStat(catId, category.getName(), unitsSold, rev, share));
        }

        for (Object[] row : rows) {
            Long catId = toLong(row[0]);
            if (seenIds.contains(catId)) {
                continue;
            }
            BigDecimal rev = toBigDecimal(row[3]);
            double share = totalRevenue.signum() == 0 ? 0.0
                    : rev.multiply(BigDecimal.valueOf(100))
                    .divide(totalRevenue, 1, RoundingMode.HALF_UP)
                    .doubleValue();
            result.add(new CategoryStat(catId, String.valueOf(row[1]), toLong(row[2]), rev, share));
        }

        result.sort(Comparator.comparing(CategoryStat::revenue).reversed()
                .thenComparing(CategoryStat::categoryName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private List<PaymentMethodStat> buildPaymentMethodStats(LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = orderRepository.summarizeByPaymentMethod(REVENUE_STATUSES, from, to);
        BigDecimal totalRevenue = rows.stream()
                .map(r -> toBigDecimal(r[2]))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<PaymentMethodStat> result = new ArrayList<>();
        for (Object[] row : rows) {
            BigDecimal rev = toBigDecimal(row[2]);
            double share = totalRevenue.signum() == 0 ? 0.0
                    : rev.multiply(BigDecimal.valueOf(100))
                    .divide(totalRevenue, 1, RoundingMode.HALF_UP)
                    .doubleValue();
            result.add(new PaymentMethodStat(
                    String.valueOf(row[0]),
                    toLong(row[1]),
                    rev,
                    share
            ));
        }
        return result;
    }

    private List<TopProductStat> buildTopProducts(LocalDateTime from, LocalDateTime to,
                                                  LocalDateTime prevFrom, Long categoryId) {
        List<Object[]> rows = orderItemRepository.findTopProductsDetailed(
                REVENUE_STATUSES, from, to, categoryId, PageRequest.of(0, 10));
        if (rows.isEmpty()) {
            return List.of();
        }

        List<Long> productIds = rows.stream().map(r -> toLong(r[0])).toList();
        Map<Long, BigDecimal> prevRevMap = new HashMap<>();
        for (Object[] prevRow : orderItemRepository.sumRevenueByProductIds(REVENUE_STATUSES, prevFrom, from, productIds)) {
            prevRevMap.put(toLong(prevRow[0]), toBigDecimal(prevRow[1]));
        }

        BigDecimal totalTopRevenue = rows.stream()
                .map(r -> toBigDecimal(r[6]))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<TopProductStat> result = new ArrayList<>();
        for (Object[] row : rows) {
            Long productId = toLong(row[0]);
            String name = row[1] == null ? "" : String.valueOf(row[1]);
            String imageUrl = row[2] == null ? null : String.valueOf(row[2]);
            Long catId = toLong(row[3]);
            String catName = row[4] == null ? "" : String.valueOf(row[4]);
            long units = toLong(row[5]);
            BigDecimal revenue = toBigDecimal(row[6]);
            BigDecimal avgPrice = units == 0 ? BigDecimal.ZERO
                    : revenue.divide(BigDecimal.valueOf(units), 0, RoundingMode.HALF_UP);
            double share = totalTopRevenue.signum() == 0 ? 0.0
                    : revenue.multiply(BigDecimal.valueOf(100))
                    .divide(totalTopRevenue, 1, RoundingMode.HALF_UP)
                    .doubleValue();

            BigDecimal prevRev = prevRevMap.getOrDefault(productId, BigDecimal.ZERO);
            Double growth = null;
            if (prevRev.signum() != 0) {
                growth = revenue.subtract(prevRev)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(prevRev, 1, RoundingMode.HALF_UP)
                        .doubleValue();
            }

            result.add(new TopProductStat(
                    productId, name, imageUrl, catId, catName,
                    units, avgPrice, revenue, share, growth
            ));
        }
        return result;
    }

    private AfterSalesStats buildAfterSalesStats(LocalDateTime from, LocalDateTime to, long validOrders,
                                                 List<Object[]> refundStatusRows,
                                                 List<Object[]> exchangeRows) {
        long total = 0;
        long returns = 0;
        long exchanges = 0;
        long warranties = 0;
        long pending = 0;
        long completed = 0;
        long rejectedOrCancelled = 0;

        for (Object[] row : afterSalesRequestRepository.countByTypeAndStatusBetween(from, to)) {
            AfterSalesConstants.Type type = (AfterSalesConstants.Type) row[0];
            AfterSalesConstants.RequestStatus status = (AfterSalesConstants.RequestStatus) row[1];
            long count = toLong(row[2]);

            total += count;
            if (type == AfterSalesConstants.Type.RETURN) returns += count;
            else if (type == AfterSalesConstants.Type.EXCHANGE) exchanges += count;
            else if (type == AfterSalesConstants.Type.WARRANTY) warranties += count;

            if (status == AfterSalesConstants.RequestStatus.COMPLETED) {
                completed += count;
            } else if (REJECTED_OR_CANCELLED_STATUSES.contains(status)) {
                rejectedOrCancelled += count;
            } else {
                pending += count;
            }
        }

        double returnRate = validOrders == 0 ? 0.0 : round2((returns + exchanges) * 100.0 / validOrders);
        long decided = completed + rejectedOrCancelled;
        double approvalRate = decided == 0 ? 0.0 : round1(completed * 100.0 / decided);

        RefundStats refundStats = buildRefundStats(from, to, refundStatusRows);
        ExchangeStats exchangeStats = buildExchangeStats(exchangeRows);
        List<ReasonStat> reasons = buildReasonStats(from, to);
        List<AfterSalesProductStat> topAfterSalesProducts = buildTopAfterSalesProducts(from, to);

        return new AfterSalesStats(
                total,
                returns,
                exchanges,
                warranties,
                pending,
                completed,
                rejectedOrCancelled,
                returnRate,
                approvalRate,
                refundStats,
                exchangeStats,
                reasons,
                topAfterSalesProducts
        );
    }

    private RefundStats buildRefundStats(LocalDateTime from, LocalDateTime to, List<Object[]> statusRows) {
        BigDecimal totalRefunded = BigDecimal.ZERO;
        BigDecimal pendingRefund = BigDecimal.ZERO;
        long successCount = 0;
        long pendingCount = 0;
        long failedCount = 0;

        for (Object[] row : statusRows) {
            AfterSalesConstants.RefundStatus status = (AfterSalesConstants.RefundStatus) row[0];
            long count = toLong(row[1]);
            BigDecimal amount = toBigDecimal(row[2]);

            if (status == AfterSalesConstants.RefundStatus.SUCCESS) {
                successCount += count;
                totalRefunded = totalRefunded.add(amount);
            } else if (status == AfterSalesConstants.RefundStatus.PENDING
                    || status == AfterSalesConstants.RefundStatus.PROCESSING) {
                pendingCount += count;
                pendingRefund = pendingRefund.add(amount);
            } else if (status == AfterSalesConstants.RefundStatus.FAILED) {
                failedCount += count;
            }
        }

        List<RefundMethodStat> byMethod = afterSalesRefundRepository
                .summarizeByMethodAndStatusBetween(AfterSalesConstants.RefundStatus.SUCCESS, from, to)
                .stream()
                .map(r -> new RefundMethodStat(
                        String.valueOf(r[0]),
                        toLong(r[1]),
                        toBigDecimal(r[2])
                ))
                .toList();

        return new RefundStats(
                totalRefunded,
                pendingRefund,
                successCount,
                pendingCount,
                failedCount,
                byMethod
        );
    }

    private ExchangeStats buildExchangeStats(List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return new ExchangeStats(0, 0, BigDecimal.ZERO, BigDecimal.ZERO);
        }
        Object[] row = rows.get(0);
        return new ExchangeStats(
                toLong(row[0]),
                toLong(row[1]),
                toBigDecimal(row[2]),
                toBigDecimal(row[3])
        );
    }

    private List<ReasonStat> buildReasonStats(LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = afterSalesRequestRepository.countByReasonBetween(from, to);
        long total = rows.stream().mapToLong(r -> toLong(r[1])).sum();
        return rows.stream()
                .map(r -> {
                    long count = toLong(r[1]);
                    double share = total == 0 ? 0.0 : round1(count * 100.0 / total);
                    return new ReasonStat(String.valueOf(r[0]), count, share);
                })
                .toList();
    }

    private List<AfterSalesProductStat> buildTopAfterSalesProducts(LocalDateTime from, LocalDateTime to) {
        List<Object[]> rows = afterSalesRequestRepository.findTopAfterSalesProducts(from, to, PageRequest.of(0, 5));
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> productIds = rows.stream().map(r -> toLong(r[0])).toList();
        Map<Long, Long> soldMap = new HashMap<>();
        for (Object[] soldRow : orderItemRepository.sumQuantityByProductIds(REVENUE_STATUSES, from, to, productIds)) {
            soldMap.put(toLong(soldRow[0]), toLong(soldRow[1]));
        }

        return rows.stream()
                .map(r -> {
                    Long productId = toLong(r[0]);
                    long totalQty = toLong(r[5]);
                    long unitsSold = soldMap.getOrDefault(productId, 0L);
                    Double issueRate = unitsSold == 0 ? null : round1(totalQty * 100.0 / unitsSold);
                    return new AfterSalesProductStat(
                            productId,
                            r[1] == null ? "" : String.valueOf(r[1]),
                            r[2] == null ? null : String.valueOf(r[2]),
                            toLong(r[3]),
                            toLong(r[4]),
                            totalQty,
                            unitsSold,
                            issueRate,
                            toBigDecimal(r[6])
                    );
                })
                .toList();
    }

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

    private static long toLong(Object value) {
        if (value == null) return 0L;
        if (value instanceof Number n) return n.longValue();
        return Long.parseLong(value.toString());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    private static double round1(double val) {
        return RevenueMetrics.round1(val);
    }

    private static double round2(double val) {
        return RevenueMetrics.round2(val);
    }
}
