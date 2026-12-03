package threads.tech.dto.response.admin;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Dữ liệu thống kê kinh doanh & chính sách đổi trả / hoàn tiền cho trang Admin Statistics.
 */
public record StatisticsResponse(
        LocalDate fromDate,
        LocalDate toDate,
        LocalDate prevFromDate,
        LocalDate prevToDate,
        int days,
        Metric grossRevenue,
        Metric netRevenue,
        Metric totalRevenueExclShipping,
        Metric totalShippingFee,
        Metric refundedAmount,
        Metric exchangePriceDifference,
        Metric returnedOrderCount,
        Metric completedOrders,
        Metric itemsSold,
        Metric averageOrderValue,
        RevenueBreakdown revenueBreakdown,
        OrderStatusSummary orderStatusSummary,
        List<DailyStat> dailyStats,
        List<CategoryStat> categories,
        List<PaymentMethodStat> paymentMethods,
        List<TopProductStat> topProducts,
        AfterSalesStats afterSales,
        LocalDateTime generatedAt
) {

    public record Metric(BigDecimal value, BigDecimal previous, Double changePercent) {}

    public record RevenueBreakdown(
            BigDecimal subtotalAmount,
            BigDecimal discountAmount,
            BigDecimal shippingFee,
            BigDecimal grossRevenue,
            BigDecimal refundedAmount,
            BigDecimal netRevenue
    ) {}

    public record OrderStatusSummary(
            long total,
            long pendingPayment,
            long pending,
            long confirmed,
            long shipping,
            long delivered,
            long cancelled,
            double cancellationRatePercent
    ) {}

    public record DailyStat(
            LocalDate date,
            BigDecimal revenue,
            long orderCount,
            BigDecimal refundAmount,
            long afterSalesCount
    ) {}

    public record CategoryStat(
            Long categoryId,
            String categoryName,
            long unitsSold,
            BigDecimal revenue,
            double sharePercent
    ) {}

    public record PaymentMethodStat(
            String method,
            long orderCount,
            BigDecimal revenue,
            double sharePercent
    ) {}

    public record TopProductStat(
            Long productId,
            String name,
            String imageUrl,
            Long categoryId,
            String categoryName,
            long unitsSold,
            BigDecimal avgPrice,
            BigDecimal revenue,
            double sharePercent,
            Double growthPercent
    ) {}

    public record AfterSalesStats(
            long totalRequests,
            long returnRequests,
            long exchangeRequests,
            long warrantyRequests,
            long pendingRequests,
            long completedRequests,
            long rejectedOrCancelledRequests,
            double returnRatePercent,
            double approvalRatePercent,
            RefundStats refunds,
            ExchangeStats exchanges,
            List<ReasonStat> reasons,
            List<AfterSalesProductStat> topProducts
    ) {}

    public record RefundStats(
            BigDecimal totalRefundedAmount,
            BigDecimal pendingRefundAmount,
            long successCount,
            long pendingCount,
            long failedCount,
            List<RefundMethodStat> byMethod
    ) {}

    public record RefundMethodStat(
            String method,
            long count,
            BigDecimal amount
    ) {}

    public record ExchangeStats(
            long totalExchanges,
            long completedExchanges,
            BigDecimal totalPriceDifference,
            BigDecimal totalShippingFee
    ) {}

    public record ReasonStat(
            String reasonCode,
            long count,
            double sharePercent
    ) {}

    public record AfterSalesProductStat(
            Long productId,
            String productName,
            String imageUrl,
            long returnCount,
            long exchangeCount,
            long totalQuantity,
            long unitsSold,
            Double issueRatePercent,
            BigDecimal refundedAmount
    ) {}
}
