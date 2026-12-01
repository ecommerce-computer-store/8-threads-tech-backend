
package threads.tech.service.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;

import threads.tech.entity.Order;
import threads.tech.entity.Payment;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.OrderStatusHistoryRepository;
import threads.tech.repository.PaymentRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.audit.AuditService;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentServiceStartPaymentTest {

    private static final String EMAIL = "a@x.com";
    private static final String ORDER_CODE = "ORD-TEST";

    private final OrderRepository orderRepository =
            mock(OrderRepository.class);

    private final PaymentRepository paymentRepository =
            mock(PaymentRepository.class);

    private final UserRepository userRepository =
            mock(UserRepository.class);

    private final VnpayGateway vnpay =
            mock(VnpayGateway.class);

    private final MomoGateway momo =
            mock(MomoGateway.class);

    private final User user = mock(User.class);

    private final JsonUtil jsonUtil =
            new JsonUtil(new ObjectMapper());

    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(
                orderRepository,
                paymentRepository,
                mock(OrderStatusHistoryRepository.class),
                userRepository,
                vnpay,
                momo,
                mock(PlatformTransactionManager.class),
                mock(ApplicationEventPublisher.class),
                mock(AuditService.class),
                jsonUtil
        );

        when(user.getId()).thenReturn(1L);

        when(userRepository.findByEmailIgnoreCase(EMAIL))
                .thenReturn(Optional.of(user));

        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Order givenOrder(
            String method,
            String status,
            LocalDateTime deadline
    ) {
        Order order = mock(Order.class);

        when(order.getId()).thenReturn(5L);
        when(order.getOrderCode()).thenReturn(ORDER_CODE);
        when(order.getPaymentMethod()).thenReturn(method);
        when(order.getStatus()).thenReturn(status);
        when(order.getPaymentDeadline()).thenReturn(deadline);
        when(order.getTotalAmount())
                .thenReturn(new BigDecimal("100000.00"));

        when(orderRepository.findByOrderCodeAndUserIdForUpdate(
                ORDER_CODE,
                1L
        )).thenReturn(Optional.of(order));

        return order;
    }

    @Test
    void donKhongTonTaiThiBaoKhongTimThay() {
        assertThrows(
                ResourceNotFoundException.class,
                () -> service.startPayment(
                        EMAIL,
                        "ORD-KHONG-CO",
                        "127.0.0.1"
                )
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void donCodKhongThanhToanOnline() {
        givenOrder("COD", "PENDING", null);

        assertThrows(
                BusinessException.class,
                () -> service.startPayment(
                        EMAIL,
                        ORDER_CODE,
                        "127.0.0.1"
                )
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void donKhongConChoThanhToanThiTuChoi() {
        givenOrder(
                "VNPAY",
                "CANCELLED",
                LocalDateTime.now().plusMinutes(10)
        );

        assertThrows(
                BusinessException.class,
                () -> service.startPayment(
                        EMAIL,
                        ORDER_CODE,
                        "127.0.0.1"
                )
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void donQuaHanThiTuChoi() {
        givenOrder(
                "VNPAY",
                "PENDING_PAYMENT",
                LocalDateTime.now().minusMinutes(1)
        );

        assertThrows(
                BusinessException.class,
                () -> service.startPayment(
                        EMAIL,
                        ORDER_CODE,
                        "127.0.0.1"
                )
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void congChuaCauHinhThiTuChoi() {
        givenOrder(
                "VNPAY",
                "PENDING_PAYMENT",
                LocalDateTime.now().plusMinutes(10)
        );

        when(vnpay.isConfigured()).thenReturn(false);

        assertThrows(
                BusinessException.class,
                () -> service.startPayment(
                        EMAIL,
                        ORDER_CODE,
                        "127.0.0.1"
                )
        );

        verify(paymentRepository, never()).save(any(Payment.class));
    }

    @Test
    void vnpayTraVeUrlVaDongCacLinkCu() {
        givenOrder(
                "VNPAY",
                "PENDING_PAYMENT",
                LocalDateTime.now().plusMinutes(10)
        );

        when(vnpay.isConfigured()).thenReturn(true);

        when(vnpay.buildPaymentUrl(
                anyString(),
                any(BigDecimal.class),
                anyString(),
                anyString(),
                any(Duration.class)
        )).thenReturn("https://pay.test/abc");

        String url = service.startPayment(
                EMAIL,
                ORDER_CODE,
                "127.0.0.1"
        );

        assertEquals("https://pay.test/abc", url);

        verify(paymentRepository)
                .markPendingAs(5L, PaymentService.PAYMENT_EXPIRED);

        verify(paymentRepository).save(any(Payment.class));

    }

    @Test
    void vnpayTaoPaymentMoiVoiTrangThaiPending() {
        givenOrder(
                "VNPAY",
                "PENDING_PAYMENT",
                LocalDateTime.now().plusMinutes(10)
        );

        when(vnpay.isConfigured()).thenReturn(true);

        when(vnpay.buildPaymentUrl(
                anyString(),
                any(BigDecimal.class),
                anyString(),
                anyString(),
                any(Duration.class)
        )).thenReturn("https://pay.test/abc");

        service.startPayment(
                EMAIL,
                ORDER_CODE,
                "127.0.0.1"
        );

        verify(paymentRepository).save(argThat(payment ->
                PaymentService.PAYMENT_PENDING.equals(payment.getStatus())
                        && PaymentMethods.VNPAY.equals(payment.getMethod())
                        && new BigDecimal("100000.00")
                        .compareTo(payment.getAmount()) == 0
        ));
    }

    @Test
    void congLoiThiNemLaiLoi() {
        givenOrder(
                "MOMO",
                "PENDING_PAYMENT",
                LocalDateTime.now().plusMinutes(10)
        );

        when(momo.isConfigured()).thenReturn(true);

        when(momo.createPayment(
                anyString(),
                any(BigDecimal.class),
                anyString()
        )).thenThrow(new IllegalStateException("MoMo sập"));

        assertThrows(
                IllegalStateException.class,
                () -> service.startPayment(
                        EMAIL,
                        ORDER_CODE,
                        "127.0.0.1"
                )
        );
    }
}
