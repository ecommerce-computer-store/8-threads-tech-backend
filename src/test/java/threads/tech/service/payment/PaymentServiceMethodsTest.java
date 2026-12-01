
package threads.tech.service.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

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
                mock(AuditService.class),
                new JsonUtil(new ObjectMapper())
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
    void momoKhaDungKhiCoCauHinh() {
        when(momo.isConfigured()).thenReturn(false);

        assertFalse(service.isAvailable("MOMO"));

        when(momo.isConfigured()).thenReturn(true);

        assertTrue(service.isAvailable("MOMO"));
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

        assertEquals("VNPAY", methods.get(1).getCode());
        assertTrue(methods.get(1).isEnabled());

        assertEquals("MOMO", methods.get(2).getCode());
        assertFalse(methods.get(2).isEnabled());
    }

    @Test
    void danhSachCaHaiCongThanhToanDeuKhaDung() {
        when(vnpay.isConfigured()).thenReturn(true);
        when(momo.isConfigured()).thenReturn(true);

        List<PaymentMethodResponse> methods = service.getMethods();

        assertEquals(3, methods.size());
        assertTrue(methods.get(0).isEnabled());
        assertTrue(methods.get(1).isEnabled());
        assertTrue(methods.get(2).isEnabled());
    }

    @Test
    void danhSachCaHaiCongThanhToanChuaCauHinh() {
        when(vnpay.isConfigured()).thenReturn(false);
        when(momo.isConfigured()).thenReturn(false);

        List<PaymentMethodResponse> methods = service.getMethods();

        assertEquals(3, methods.size());
        assertTrue(methods.get(0).isEnabled());
        assertFalse(methods.get(1).isEnabled());
        assertFalse(methods.get(2).isEnabled());
    }
}
