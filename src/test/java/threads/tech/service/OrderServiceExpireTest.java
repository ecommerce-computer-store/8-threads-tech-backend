package threads.tech.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;
import threads.tech.entity.OrderStatusHistory;
import threads.tech.entity.ProductVariant;
import threads.tech.exception.AuthenticationRequiredException;
import threads.tech.repository.*;
import threads.tech.service.coupon.CouponService;
import threads.tech.service.order.OrderService;
import threads.tech.service.payment.PaymentService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceExpireTest {

    // @InjectMocks tự đưa các mock dưới đây vào constructor của OrderService theo kiểu dữ liệu
    @Mock UserRepository userRepository;
    @Mock CartRepository cartRepository;
    @Mock CartItemRepository cartItemRepository;
    @Mock ProductVariantRepository productVariantRepository;
    @Mock ProductImageRepository productImageRepository;
    @Mock ShippingMethodRepository shippingMethodRepository;
    @Mock OrderRepository orderRepository;
    @Mock OrderItemRepository orderItemRepository;
    @Mock OrderStatusHistoryRepository orderStatusHistoryRepository;
    @Mock PaymentRepository paymentRepository;
    @Mock CacheManager cacheManager;
    @Mock PaymentService paymentService;
    @Mock CouponService couponService;
    @Mock ApplicationEventPublisher eventPublisher;

    @InjectMocks
    OrderService orderService;

    private Order order;
    private ProductVariant variant;

    @BeforeEach
    void setUp() {
        order = Order.builder()
                .orderCode("ORD-1")
                .status("PENDING_PAYMENT")
                .paymentStatus("UNPAID")
                .paymentDeadline(LocalDateTime.now().minusMinutes(30))
                .build();
        order.setId(9L);

        variant = ProductVariant.builder().stockQuantity(3).build();
        variant.setId(100L);

        OrderItem item = OrderItem.builder().productVariant(variant).quantity(2).build();

        when(orderRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrder_Id(9L)).thenReturn(List.of(item));
        when(productVariantRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(variant));
    }

    @Test
    void donQuaHanThiHuyVaHoanKho() {
        assertTrue(orderService.expireUnpaidOrder(9L));

        assertEquals("CANCELLED", order.getStatus());
        assertEquals(5, variant.getStockQuantity());          // 3 + 2 được trả lại
        assertNotNull(order.getStockReleasedAt());
        verify(paymentRepository).markPendingAs(9L, "CANCELLED");
        verify(orderStatusHistoryRepository).save(any(OrderStatusHistory.class));
    }

    @Test
    void ipnVuaGhiNhanThanhToanThiKhongHuy() {
        order.setStatus("PENDING");   // IPN chạy trước, đã chuyển đơn sang PENDING

        assertFalse(orderService.expireUnpaidOrder(9L));
        assertEquals("PENDING", order.getStatus());
        verifyNoInteractions(productVariantRepository);
    }

    @Test
    void chuaToiHanThiKhongHuy() {
        order.setPaymentDeadline(LocalDateTime.now().plusMinutes(10));

        assertFalse(orderService.expireUnpaidOrder(9L));
        assertEquals(3, variant.getStockQuantity());
    }

    @Test
    void chayHaiLanThiChiHoanKhoMotLan() {
        orderService.expireUnpaidOrder(9L);
        orderService.expireUnpaidOrder(9L);   // lần 2: đơn đã CANCELLED

        assertEquals(5, variant.getStockQuantity());
    }

    @Test
    void chatbotOrderLookupRequiresUserId() {
        assertThrows(AuthenticationRequiredException.class,
                () -> orderService.findByCodeOfUser("ORD-1", null));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void chatbotOrderLookupIsScopedToUser() {
        when(orderRepository.findByOrderCodeAndUser_Id("ORD-OTHER", 7L))
                .thenReturn(Optional.empty());

        assertTrue(orderService.findByCodeOfUser("ORD-OTHER", 7L).isEmpty());
        verify(orderRepository).findByOrderCodeAndUser_Id("ORD-OTHER", 7L);
    }

}