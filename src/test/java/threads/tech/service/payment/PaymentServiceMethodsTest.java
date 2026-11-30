package threads.tech.service.payment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import threads.tech.dto.response.payment.PaymentMethodResponse;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.OrderStatusHistoryRepository;
import threads.tech.repository.PaymentRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.audit.AuditService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PaymentServiceMethodsTest {

    private final VnpayGateway vnpay = mock(VnpayGateway.class);
    private final MomoGateway momo = mock(MomoGateway.class);
    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(
                mock(OrderRepository.class),
                mock(PaymentRepository.class),
                mock(OrderStatusHistoryRepository.class),
                mock(UserRepository.class),
                vnpay,
                momo,
                mock(PlatformTransactionManager.class),
                mock(ApplicationEventPublisher.class),
                mock(AuditService.class)
        );
    }

    @Test
    void codLuonKhaDung() {
        assertTrue(service.isAvailable("COD"));
    }

    @Test
    void vnpayKhaDungKhiCoCauHinh() {
        when(vnpay.isConfigured()).thenReturn(false);
        assertFalse(service.isAvailable("VNPAY"));

        when(vnpay.isConfigured()).thenReturn(true);
        assertTrue(service.isAvailable("VNPAY"));
    }

    @Test
    void phuongThucLaThiKhongKhaDung() {
        assertFalse(service.isAvailable("PAYPAL"));
        assertFalse(service.isAvailable(null));
    }

    @Test
    void danhSachGom3PhuongThucVaTrangThaiDungTheoCauHinh() {
        when(vnpay.isConfigured()).thenReturn(true);
        when(momo.isConfigured()).thenReturn(false);

        List<PaymentMethodResponse> methods = service.getMethods();

        assertEquals(3, methods.size());
        assertEquals("COD", methods.get(0).getCode());
        assertTrue(methods.get(0).isEnabled());
        assertTrue(methods.get(1).isEnabled());
        assertFalse(methods.get(2).isEnabled());
    }
}