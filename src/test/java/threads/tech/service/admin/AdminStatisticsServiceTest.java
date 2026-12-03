package threads.tech.service.admin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.dto.response.admin.OrderSummaryRow;
import threads.tech.dto.response.admin.StatisticsResponse;
import threads.tech.entity.Category;
import threads.tech.exception.BusinessException;
import threads.tech.repository.AfterSalesExchangeRepository;
import threads.tech.repository.AfterSalesRefundRepository;
import threads.tech.repository.AfterSalesRequestRepository;
import threads.tech.repository.CategoryRepository;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminStatisticsServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private AfterSalesRequestRepository afterSalesRequestRepository;
    @Mock
    private AfterSalesRefundRepository afterSalesRefundRepository;
    @Mock
    private AfterSalesExchangeRepository afterSalesExchangeRepository;

    @InjectMocks
    private AdminStatisticsService statisticsService;

    @Test
    void getStatistics_invalidDaysOrRange_throwsBusinessException() {
        assertThrows(BusinessException.class, () -> statisticsService.getStatistics(0, null, null, null));
        assertThrows(BusinessException.class, () -> statisticsService.getStatistics(366, null, null, null));

        LocalDate today = LocalDate.now();
        assertThrows(BusinessException.class,
                () -> statisticsService.getStatistics(7, today, today.minusDays(1), null));
    }

    @Test
    void getStatistics_emptyData_returnsZerosSafely() {
        when(orderRepository.summarize(anyList(), any(), any())).thenReturn(new OrderSummaryRow(0L, BigDecimal.ZERO));
        when(orderRepository.summarizeBreakdown(anyList(), any(), any())).thenReturn(Collections.emptyList());
        when(orderItemRepository.sumQuantity(anyList(), any(), any())).thenReturn(0L);
        when(orderRepository.countByStatusBetween(any(), any())).thenReturn(Collections.emptyList());
        when(orderRepository.dailyRevenue(anyList(), any(), any())).thenReturn(Collections.emptyList());
        when(categoryRepository.findAll()).thenReturn(Collections.emptyList());
        when(orderItemRepository.summarizeByCategory(anyList(), any(), any())).thenReturn(Collections.emptyList());
        when(orderRepository.summarizeByPaymentMethod(anyList(), any(), any())).thenReturn(Collections.emptyList());
        when(orderItemRepository.findTopProductsDetailed(anyList(), any(), any(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(afterSalesRequestRepository.countByTypeAndStatusBetween(any(), any()))
                .thenReturn(Collections.emptyList());
        when(afterSalesRequestRepository.countByReasonBetween(any(), any())).thenReturn(Collections.emptyList());
        when(afterSalesRequestRepository.dailyRequestCount(any(), any())).thenReturn(Collections.emptyList());
        when(afterSalesRequestRepository.findTopAfterSalesProducts(any(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(afterSalesRefundRepository.summarizeByStatusBetween(any(), any())).thenReturn(Collections.emptyList());
        when(afterSalesRefundRepository.summarizeByMethodAndStatusBetween(any(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(afterSalesRefundRepository.dailyRefundAmount(anyString(), any(), any()))
                .thenReturn(Collections.emptyList());
        when(afterSalesExchangeRepository.summarizeBetween(any(), any())).thenReturn(Collections.emptyList());
        when(afterSalesRequestRepository.countDistinctOrdersByTypeAndStatusNotInBetween(any(), anyCollection(), any(), any()))
                .thenReturn(0L);

        StatisticsResponse res = statisticsService.getStatistics(7, null, null, null);

        assertEquals(7, res.days());
        assertEquals(7, res.dailyStats().size());
        assertEquals(BigDecimal.ZERO, res.grossRevenue().value());
        assertEquals(BigDecimal.ZERO, res.netRevenue().value());
        assertEquals(BigDecimal.ZERO, res.totalRevenueExclShipping().value());
        assertEquals(BigDecimal.ZERO, res.totalShippingFee().value());
        assertEquals(BigDecimal.ZERO, res.refundedAmount().value());
        assertEquals(BigDecimal.ZERO, res.exchangePriceDifference().value());
        assertEquals(BigDecimal.ZERO, res.returnedOrderCount().value());
        assertEquals(0.0, res.afterSales().returnRatePercent());
        assertEquals(0.0, res.afterSales().approvalRatePercent());
        assertFalse(AdminStatisticsService.REVENUE_STATUSES.contains("PENDING"));
        assertFalse(AdminStatisticsService.REVENUE_STATUSES.contains("PENDING_PAYMENT"));
        assertEquals(List.of("CONFIRMED", "SHIPPING", "DELIVERED"), AdminStatisticsService.REVENUE_STATUSES);
    }

    @Test
    void getStatistics_withOrdersAndAfterSales_computesMetricsAndRatesCorrectly() {
        LocalDate from = LocalDate.of(2026, 10, 1);
        LocalDate to = LocalDate.of(2026, 10, 3);

        when(orderRepository.summarize(anyList(), any(), any()))
                .thenReturn(new OrderSummaryRow(10L, new BigDecimal("20000000")))
                .thenReturn(new OrderSummaryRow(8L, new BigDecimal("10000000")));
        when(orderRepository.summarizeBreakdown(anyList(), any(), any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{new BigDecimal("19800000"), new BigDecimal("100000"), new BigDecimal("300000"), new BigDecimal("20000000")}
                ))
                .thenReturn(List.<Object[]>of(
                        new Object[]{new BigDecimal("9900000"), new BigDecimal("100000"), new BigDecimal("200000"), new BigDecimal("10000000")}
                ));

        when(orderItemRepository.sumQuantity(anyList(), any(), any()))
                .thenReturn(15L)
                .thenReturn(10L);

        when(afterSalesRefundRepository.summarizeByStatusBetween(any(), any()))
                .thenReturn(List.of(
                        new Object[]{AfterSalesConstants.RefundStatus.SUCCESS, 2L, new BigDecimal("2000000")},
                        new Object[]{AfterSalesConstants.RefundStatus.PENDING, 1L, new BigDecimal("500000")}
                ))
                .thenReturn(List.<Object[]>of(
                        new Object[]{AfterSalesConstants.RefundStatus.SUCCESS, 1L, new BigDecimal("1000000")}
                ))
                .thenReturn(List.of(
                        new Object[]{AfterSalesConstants.RefundStatus.SUCCESS, 2L, new BigDecimal("2000000")},
                        new Object[]{AfterSalesConstants.RefundStatus.PENDING, 1L, new BigDecimal("500000")}
                ));

        when(orderRepository.countByStatusBetween(any(), any())).thenReturn(List.of(
                new Object[]{"DELIVERED", 8L},
                new Object[]{"PENDING", 2L},
                new Object[]{"CANCELLED", 2L}
        ));

        when(orderRepository.dailyRevenue(anyList(), any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{Date.valueOf(LocalDate.of(2026, 10, 2)), new BigDecimal("12000000"), 6L}
        ));

        when(afterSalesRefundRepository.dailyRefundAmount(anyString(), any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{Date.valueOf(LocalDate.of(2026, 10, 2)), new BigDecimal("2000000")}
        ));

        when(afterSalesRequestRepository.dailyRequestCount(any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{Date.valueOf(LocalDate.of(2026, 10, 2)), 3L}
        ));

        Category banPhim = Category.builder().name("Bàn phím").slug("ban-phim").status("ACTIVE").build();
        banPhim.setId(1L);
        Category keycap = Category.builder().name("Keycap").slug("keycap").status("ACTIVE").build();
        keycap.setId(2L);
        when(categoryRepository.findAll()).thenReturn(List.of(banPhim, keycap));

        when(orderItemRepository.summarizeByCategory(anyList(), any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{1L, "Bàn phím", 15L, new BigDecimal("20000000")}
        ));

        when(orderRepository.summarizeByPaymentMethod(anyList(), any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{"VNPAY", 6L, new BigDecimal("14000000")},
                new Object[]{"COD", 4L, new BigDecimal("6000000")}
        ));

        when(orderItemRepository.findTopProductsDetailed(anyList(), any(), any(), any(), any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, "THREAD 75", "/img/75.png", 1L, "Bàn phím", 10L, new BigDecimal("20000000")}
                ));
        when(orderItemRepository.sumRevenueByProductIds(anyList(), any(), any(), anyList()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, new BigDecimal("10000000")}
                ));

        when(afterSalesRequestRepository.countByTypeAndStatusBetween(any(), any())).thenReturn(List.of(
                new Object[]{AfterSalesConstants.Type.RETURN, AfterSalesConstants.RequestStatus.COMPLETED, 2L},
                new Object[]{AfterSalesConstants.Type.EXCHANGE, AfterSalesConstants.RequestStatus.REJECTED, 1L}
        ));
        when(afterSalesRequestRepository.countByReasonBetween(any(), any())).thenReturn(List.<Object[]>of(
                new Object[]{AfterSalesConstants.ReasonCode.DEFECTIVE, 2L},
                new Object[]{AfterSalesConstants.ReasonCode.WRONG_ITEM, 1L}
        ));
        when(afterSalesRequestRepository.findTopAfterSalesProducts(any(), any(), any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, "THREAD 75", "/img/75.png", 2L, 1L, 3L, new BigDecimal("2000000")}
                ));
        when(orderItemRepository.sumQuantityByProductIds(anyList(), any(), any(), anyList()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, 10L}
                ));
        when(afterSalesRefundRepository.summarizeByMethodAndStatusBetween(any(), any(), any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{AfterSalesConstants.RefundMethod.BANK_TRANSFER, 2L, new BigDecimal("2000000")}
                ));
        when(afterSalesExchangeRepository.summarizeBetween(any(), any()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{1L, 1L, new BigDecimal("300000"), new BigDecimal("30000")}
                ))
                .thenReturn(List.<Object[]>of(
                        new Object[]{1L, 1L, new BigDecimal("150000"), new BigDecimal("30000")}
                ));
        when(afterSalesRequestRepository.countDistinctOrdersByTypeAndStatusNotInBetween(any(), anyCollection(), any(), any()))
                .thenReturn(2L)
                .thenReturn(1L);

        StatisticsResponse res = statisticsService.getStatistics(7, from, to, null);

        assertEquals(3, res.days());
        assertEquals(new BigDecimal("20000000"), res.grossRevenue().value());
        assertEquals(new BigDecimal("2000000"), res.refundedAmount().value());
        assertEquals(new BigDecimal("18000000"), res.netRevenue().value());
        assertEquals(new BigDecimal("19700000"), res.totalRevenueExclShipping().value());
        assertEquals(new BigDecimal("9800000"), res.totalRevenueExclShipping().previous());
        assertEquals(new BigDecimal("300000"), res.totalShippingFee().value());
        assertEquals(new BigDecimal("200000"), res.totalShippingFee().previous());
        assertEquals(50.0, res.totalShippingFee().changePercent());
        assertEquals(new BigDecimal("300000"), res.exchangePriceDifference().value());
        assertEquals(100.0, res.exchangePriceDifference().changePercent());
        assertEquals(new BigDecimal("2"), res.returnedOrderCount().value());
        assertEquals(100.0, res.returnedOrderCount().changePercent());
        assertEquals(100.0, res.grossRevenue().changePercent());
        assertEquals(100.0, res.topProducts().get(0).growthPercent());

        // 3 after-sales requests (2 returns + 1 exchange) / 10 valid orders = 30.0%
        assertEquals(30.0, res.afterSales().returnRatePercent());
        // 2 completed / (2 completed + 1 rejected) = 66.7%
        assertEquals(66.7, res.afterSales().approvalRatePercent());
        assertEquals(new BigDecimal("500000"), res.afterSales().refunds().pendingRefundAmount());
        assertEquals(1L, res.afterSales().exchanges().totalExchanges());
        assertEquals(3, res.dailyStats().size());
        assertEquals(new BigDecimal("2000000"), res.dailyStats().get(1).refundAmount());
        assertEquals(2, res.categories().size());
        assertEquals("Bàn phím", res.categories().get(0).categoryName());
        assertEquals(100.0, res.categories().get(0).sharePercent());
        assertEquals("Keycap", res.categories().get(1).categoryName());
        assertEquals(BigDecimal.ZERO, res.categories().get(1).revenue());
        assertEquals(0.0, res.categories().get(1).sharePercent());
        assertEquals(new BigDecimal("19800000"), res.revenueBreakdown().subtotalAmount());
        assertEquals(new BigDecimal("100000"), res.revenueBreakdown().discountAmount());
        assertEquals(new BigDecimal("300000"), res.revenueBreakdown().shippingFee());
        assertEquals(10L, res.afterSales().topProducts().get(0).unitsSold());
        assertEquals(30.0, res.afterSales().topProducts().get(0).issueRatePercent());
    }
}
