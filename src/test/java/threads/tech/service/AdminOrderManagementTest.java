package threads.tech.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import threads.tech.entity.Order;
import threads.tech.entity.OrderStatusHistory;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.repository.*;
import threads.tech.service.order.OrderService;
import threads.tech.service.payment.PaymentService;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminOrderManagementTest {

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
    @Mock org.springframework.cache.CacheManager cacheManager;
    @Mock PaymentService paymentService;
    @Mock org.springframework.context.ApplicationEventPublisher eventPublisher;

    @InjectMocks
    OrderService orderService;

    private User admin;
    private Order order;

    @BeforeEach
    void setUp() {
        admin = User.builder()
                .fullName("Admin")
                .email("admin@example.com")
                .passwordHash("hash")
                .status("ACTIVE")
                .build();
        admin.setId(5L);

        order = Order.builder()
                .orderCode("ORD-100")
                .status("PENDING")
                .paymentMethod("COD")
                .paymentStatus("UNPAID")
                .customerName("Customer")
                .customerEmail("customer@example.com")
                .customerPhone("0900000000")
                .province("Hà Nội")
                .district("Ba Đình")
                .ward("Phúc Xá")
                .addressLine("1 Example")
                .build();
        order.setId(10L);

        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(admin));
        when(orderRepository.findByOrderCodeForUpdate("ORD-100")).thenReturn(Optional.of(order));
    }

    @Test
    void adminCanConfirmPendingOrderAndHistoryIsRecorded() {
        when(orderItemRepository.findByOrder_Id(10L)).thenReturn(List.of());

        orderService.updateAdminOrderStatus("admin@example.com", "ORD-100", "CONFIRMED", "Đã xác nhận");

        assertEquals("CONFIRMED", order.getStatus());
        verify(orderStatusHistoryRepository).save(any(OrderStatusHistory.class));
    }

    @Test
    void adminCannotSkipOrderWorkflowStates() {
        assertThrows(BusinessException.class, () ->
                orderService.updateAdminOrderStatus("admin@example.com", "ORD-100", "DELIVERED", null));

        assertEquals("PENDING", order.getStatus());
        verifyNoInteractions(orderStatusHistoryRepository);
    }

    @Test
    void adminCannotConfirmUnpaidOnlineOrder() {
        order.setStatus("PENDING_PAYMENT");

        assertThrows(BusinessException.class, () ->
                orderService.updateAdminOrderStatus("admin@example.com", "ORD-100", "CONFIRMED", null));

        assertEquals("PENDING_PAYMENT", order.getStatus());
        verifyNoInteractions(orderStatusHistoryRepository);
    }

    @Test
    void deliveringCodOrderMarksItPaid() {
        order.setStatus("SHIPPING");

        orderService.updateAdminOrderStatus("admin@example.com", "ORD-100", "DELIVERED", null);

        assertEquals("DELIVERED", order.getStatus());
        assertEquals("PAID", order.getPaymentStatus());
        org.junit.jupiter.api.Assertions.assertNotNull(order.getReceivedAt());
        verify(orderStatusHistoryRepository).save(any(OrderStatusHistory.class));
    }

    @Test
    void cannotDeliverUnpaidOnlineOrder() {
        order.setStatus("SHIPPING");
        order.setPaymentMethod("VNPAY");
        order.setPaymentStatus("UNPAID");

        assertThrows(BusinessException.class, () ->
                orderService.updateAdminOrderStatus("admin@example.com", "ORD-100", "DELIVERED", null));

        assertEquals("SHIPPING", order.getStatus());
        assertEquals("UNPAID", order.getPaymentStatus());
        verifyNoInteractions(orderStatusHistoryRepository);
    }
}
