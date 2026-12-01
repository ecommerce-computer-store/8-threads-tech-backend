package threads.tech.service.payment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import threads.tech.service.audit.AuditService;
import threads.tech.service.order.OrderEmailEvent;
import threads.tech.entity.Order;
import threads.tech.entity.OrderStatusHistory;
import threads.tech.entity.Payment;
import threads.tech.entity.User;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.dto.response.payment.PaymentStatusResponse;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.OrderStatusHistoryRepository;
import threads.tech.repository.PaymentRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.payment.PaymentService.IpnResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PaymentServiceIpnTest {

    private static final String REF = "abc123";

    private final OrderRepository orderRepository = mock(OrderRepository.class);
    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final OrderStatusHistoryRepository historyRepository = mock(OrderStatusHistoryRepository.class);
    private final VnpayGateway vnpay = mock(VnpayGateway.class);
    private final MomoGateway momo = mock(MomoGateway.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final AuditService auditService = mock(AuditService.class);
    private final JsonUtil jsonUtil = mock(JsonUtil.class);

    private PaymentService service;
    private Order order;
    private Payment payment;

    @BeforeEach
    void setUp() {
        service = new PaymentService(
                orderRepository,
                paymentRepository,
                historyRepository,
                userRepository,
                vnpay,
                momo,
                mock(PlatformTransactionManager.class),
                eventPublisher,
                auditService,
                jsonUtil
        );

        order = Order.builder()
                .orderCode("ORD-1")
                .status("PENDING_PAYMENT")
                .paymentStatus("UNPAID")
                .paymentDeadline(LocalDateTime.now().plusMinutes(10))
                .build();

        payment = Payment.builder()
                .method(PaymentMethods.VNPAY)
                .providerRequestId(REF)
                .amount(new BigDecimal("150000.00"))
                .status(PaymentService.PAYMENT_PENDING)
                .build();

        when(paymentRepository.findOrderIdByProviderRequestId(REF)).thenReturn(Optional.of(9L));
        when(orderRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(order));
        when(paymentRepository.findByProviderRequestId(REF)).thenReturn(Optional.of(payment));
    }

    private IpnResult pay(String amount, boolean success) {
        return service.applyGatewayResult(
                PaymentMethods.VNPAY, REF, new BigDecimal(amount), success, "TXN-1", "{}");
    }

    @Test
    void thanhToanThanhCongThiDonChuyenSangChoXacNhan() {
        assertEquals(IpnResult.SUCCESS, pay("150000", true));

        assertEquals(PaymentService.PAYMENT_PAID, payment.getStatus());
        assertEquals("TXN-1", payment.getProviderTransactionId());
        assertNotNull(payment.getPaidAt());
        assertEquals("PENDING", order.getStatus());
        assertEquals("PAID", order.getPaymentStatus());
        verify(historyRepository).save(any(OrderStatusHistory.class));
        verify(eventPublisher).publishEvent(any(OrderEmailEvent.class));   // email thanh toán thành công
    }

    @Test
    void ipnGuiLapThiKhongXuLyLan2() {
        pay("150000", true);
        assertEquals(IpnResult.ALREADY_PROCESSED, pay("150000", true));
        verify(historyRepository, times(1)).save(any(OrderStatusHistory.class));
        verify(eventPublisher, times(1)).publishEvent(any(OrderEmailEvent.class)); // không gửi email 2 lần
    }

    @Test
    void ipnThanhToanThanhCongNhungPaymentDaHetHanThiCanHoanTien() {
        payment.setStatus(PaymentService.PAYMENT_EXPIRED);

        assertEquals(IpnResult.SUCCESS, pay("150000", true));

        assertEquals(
                PaymentService.PAYMENT_REFUND_REQUIRED,
                payment.getStatus()
        );

        assertEquals("PENDING_PAYMENT", order.getStatus());
        assertEquals("UNPAID", order.getPaymentStatus());

        assertEquals("TXN-1", payment.getProviderTransactionId());
        assertNotNull(payment.getPaidAt());

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void ipnThanhToanThanhCongNhungDonDaQuaDeadlineThiCanHoanTien() {
        order.setPaymentDeadline(LocalDateTime.now().minusMinutes(1));

        assertEquals(IpnResult.SUCCESS, pay("150000", true));

        assertEquals(
                PaymentService.PAYMENT_REFUND_REQUIRED,
                payment.getStatus()
        );

        assertEquals("PENDING_PAYMENT", order.getStatus());
        assertEquals("UNPAID", order.getPaymentStatus());

        assertEquals("TXN-1", payment.getProviderTransactionId());
        assertNotNull(payment.getPaidAt());

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void saiSoTienThiTuChoiVaKhongDoiTrangThai() {
        assertEquals(IpnResult.AMOUNT_MISMATCH, pay("1000", true));
        assertEquals(PaymentService.PAYMENT_PENDING, payment.getStatus());
        assertEquals("PENDING_PAYMENT", order.getStatus());
    }

    @Test
    void thanhToanThatBaiThiDonVanChoThanhToan() {
        assertEquals(IpnResult.SUCCESS, pay("150000", false));
        assertEquals(PaymentService.PAYMENT_FAILED, payment.getStatus());
        assertEquals("PENDING_PAYMENT", order.getStatus());
        verifyNoInteractions(eventPublisher);                              // thất bại: không gửi email
    }

    @Test
    void donDaHuyMaVanNhanTienThiDanhDauCanHoanTien() {
        order.setStatus("CANCELLED");

        assertEquals(IpnResult.SUCCESS, pay("150000", true));
        assertEquals(PaymentService.PAYMENT_REFUND_REQUIRED, payment.getStatus());
        assertEquals("CANCELLED", order.getStatus());
    }

    @Test
    void khongTimThayMaGiaoDich() {
        assertEquals(IpnResult.NOT_FOUND, service.applyGatewayResult(
                PaymentMethods.VNPAY, "khong-co", BigDecimal.ONE, true, "X", "{}"));
    }

    @Test
    void saiChuKyThiKhongDongVaoDb() {
        when(vnpay.verify(any())).thenReturn(false);

        assertEquals(IpnResult.INVALID_SIGNATURE,
                service.handleVnpayIpn(Map.of("vnp_TxnRef", REF, "vnp_Amount", "15000000")));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void vnpayChiaSoTienCho100() {
        when(vnpay.verify(any())).thenReturn(true);

        IpnResult result = service.handleVnpayIpn(Map.of(
                "vnp_TxnRef", REF,
                "vnp_Amount", "15000000",
                "vnp_ResponseCode", "00",
                "vnp_TransactionStatus", "00",
                "vnp_TransactionNo", "TXN-1"
        ));

        assertEquals(IpnResult.SUCCESS, result);
        assertEquals(PaymentService.PAYMENT_PAID, payment.getStatus());
    }

    // ===================== BƯỚC 3: trang kết quả =====================

    private void givenUserOwnsOrder() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        when(userRepository.findByEmailIgnoreCase("a@x.com")).thenReturn(Optional.of(user));
        when(orderRepository.findByOrderCodeAndUser_Id("ORD-1", 1L)).thenReturn(Optional.of(order));
        when(paymentRepository.findFirstByOrder_IdOrderByIdDesc(any())).thenReturn(Optional.of(payment));
    }

    @Test
    void xemTrangThaiSauKhiIpnDaGhiNhan() {
        givenUserOwnsOrder();
        pay("150000", true);

        PaymentStatusResponse res = service.getStatus("a@x.com", "ORD-1");

        assertTrue(res.isPaid());
        assertEquals("PENDING", res.getOrderStatus());
        assertEquals(PaymentService.PAYMENT_PAID, res.getAttemptStatus());
    }

    @Test
    void khongXemDuocDonCuaNguoiKhac() {
        givenUserOwnsOrder();
        assertThrows(ResourceNotFoundException.class,
                () -> service.getStatus("a@x.com", "ORD-CUA-NGUOI-KHAC"));
    }

    @Test
    void redirectBiSuaThamSoThiKhongDuocTinhLaDaTra() {
        givenUserOwnsOrder();
        when(vnpay.verify(any())).thenReturn(false);   // chữ ký không khớp vì tham số bị sửa

        PaymentStatusResponse res = service.confirmReturn("a@x.com", "ORD-1", Map.of(
                "vnp_TxnRef", REF,
                "vnp_Amount", "15000000",
                "vnp_ResponseCode", "00",
                "vnp_TransactionStatus", "00"
        ));

        assertFalse(res.isPaid());
        assertEquals("PENDING_PAYMENT", res.getOrderStatus());
    }
}