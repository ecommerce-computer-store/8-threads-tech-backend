package threads.tech.service.admin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import threads.tech.dto.response.admin.DashboardResponse;
import threads.tech.dto.response.admin.OrderSummaryRow;
import threads.tech.exception.BusinessException;
import threads.tech.repository.OrderItemRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.ProductVariantRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminDashboardServiceTest {

    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock ProductVariantRepository productVariantRepository;

    @InjectMocks AdminDashboardService service;

    @Test
    void getDashboard_tinhChiSoVaDienNgayTrong() {
        // Kỳ này 1.000.000 / 4 đơn, kỳ trước 800.000 / 0 đơn
        when(orderRepository.summarize(anyList(), any(), any()))
                .thenReturn(new OrderSummaryRow(4L, new BigDecimal("1000000")),
                        new OrderSummaryRow(0L, new BigDecimal("800000")));
        when(orderItemRepository.sumQuantity(anyList(), any(), any())).thenReturn(6L, (Long) null);

        Object[] today = {java.sql.Date.valueOf(LocalDate.now()), new BigDecimal("500000"), 2L};
        when(orderRepository.dailyRevenue(anyList(), any(), any()))
                .thenReturn(Collections.singletonList(today));

        when(orderRepository.countByStatus("PENDING")).thenReturn(3L);
        when(orderRepository.countByStatus("CONFIRMED")).thenReturn(1L);
        when(productVariantRepository.countByStatusAndStockQuantityLessThan("ACTIVE", 10)).thenReturn(2L);
        when(orderRepository.findTop5ByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(orderItemRepository.findTopProducts(anyList(), any(), any(), any())).thenReturn(List.of());

        DashboardResponse res = service.getDashboard(7);

        // Doanh thu tăng 25%
        assertEquals(0, new BigDecimal("1000000").compareTo(res.revenue().value()));
        assertEquals(25.0, res.revenue().changePercent());

        // Kỳ trước 0 đơn -> không tính được %, trả null
        assertNull(res.orders().changePercent());

        // Giá trị đơn trung bình = 1.000.000 / 4
        assertEquals(0, new BigDecimal("250000").compareTo(res.averageOrderValue().value()));

        // sumQuantity trả null (không có đơn) -> 0
        assertEquals(0, BigDecimal.ZERO.compareTo(res.itemsSold().previous()));

        // Đủ 7 ngày, ngày không có đơn = 0, hôm nay = 500.000
        assertEquals(7, res.dailyRevenue().size());
        assertEquals(0, BigDecimal.ZERO.compareTo(res.dailyRevenue().get(0).revenue()));
        assertEquals(0, new BigDecimal("500000").compareTo(res.dailyRevenue().get(6).revenue()));
        assertEquals(2, res.dailyRevenue().get(6).orderCount());

        assertEquals(3, res.tasks().pendingConfirm());
        assertEquals(1, res.tasks().waitingShipment());
        assertEquals(2, res.tasks().lowStockVariants());
    }

    @Test
    void getDashboard_soNgayKhongHopLe_baoLoi() {
        assertThrows(BusinessException.class, () -> service.getDashboard(0));
        assertThrows(BusinessException.class, () -> service.getDashboard(91));
    }
}