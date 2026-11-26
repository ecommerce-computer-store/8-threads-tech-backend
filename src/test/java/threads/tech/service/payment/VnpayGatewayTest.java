package threads.tech.service.payment;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VnpayGatewayTest {

    private final VnpayGateway gateway = new VnpayGateway(
            "TESTCODE",
            "HASHSECRET123",
            "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
            "http://localhost:5173/thanh-toan/ket-qua"
    );

    /** Tách URL thành tham số, giống việc VNPAY gọi lại với các tham số đó. */
    private Map<String, String> buildAndParse() {
        String url = gateway.buildPaymentUrl(
                "abc123",
                new BigDecimal("8220000.00"),
                "Thanh toan don hang ORD-1",
                "127.0.0.1",
                Duration.ofMinutes(15)
        );

        Map<String, String> params = new HashMap<>();

        for (String pair : URI.create(url).getRawQuery().split("&")) {
            String[] kv = pair.split("=", 2);
            params.put(kv[0], URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }

        return params;
    }

    @Test
    void soTienDuocNhan100() {
        assertEquals("822000000", buildAndParse().get("vnp_Amount"));
    }

    @Test
    void urlVuaTaoXacThucDuoc() {
        assertTrue(gateway.verify(buildAndParse()));
    }

    @Test
    void suaSoTienThiChuKySai() {
        Map<String, String> params = buildAndParse();
        params.put("vnp_Amount", "100");

        assertFalse(gateway.verify(params));
    }

    @Test
    void thieuChuKyBiTuChoi() {
        Map<String, String> params = buildAndParse();
        params.remove("vnp_SecureHash");

        assertFalse(gateway.verify(params));
    }

    @Test
    void chuaCauHinhKhoaThiTat() {
        VnpayGateway off = new VnpayGateway("", "", "x", "y");

        assertFalse(off.isConfigured());
        assertFalse(off.verify(buildAndParse()));
    }
}