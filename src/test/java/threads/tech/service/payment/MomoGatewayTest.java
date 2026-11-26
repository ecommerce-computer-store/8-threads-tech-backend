package threads.tech.service.payment;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MomoGatewayTest {

    private final MomoGateway gateway = new MomoGateway(
            "PC", "AK", "SK",
            "https://test-payment.momo.vn/v2/gateway/api/create",
            "captureWallet",
            "http://localhost:5173/thanh-toan/ket-qua",
            "http://localhost:8080"
    );

    /** Giả lập dữ liệu MoMo gửi về: có chữ ký hợp lệ tính bằng đúng khóa của ta. */
    private Map<String, String> signedCallback() {
        Map<String, String> callback = new HashMap<>();
        callback.put("amount", "50000");
        callback.put("extraData", "");
        callback.put("message", "Successful.");
        callback.put("orderId", "ord1");
        callback.put("orderInfo", "info");
        callback.put("orderType", "momo_wallet");
        callback.put("partnerCode", "PC");
        callback.put("payType", "qr");
        callback.put("requestId", "ord1");
        callback.put("responseTime", "1700000000000");
        callback.put("resultCode", "0");
        callback.put("transId", "999");
        callback.put("signature", MomoSignature.forCallback("SK", "AK", callback));
        return callback;
    }

    @Test
    void duKhoaThiDuocBat() {
        assertTrue(gateway.isConfigured());
    }

    @Test
    void thieuKhoaThiTat() {
        MomoGateway off = new MomoGateway("", "", "", "x", "captureWallet", "y", "http://localhost:8080");

        assertFalse(off.isConfigured());
        assertFalse(off.verify(signedCallback()));
    }

    @Test
    void ketQuaDungChuKyDuocChapNhan() {
        assertTrue(gateway.verify(signedCallback()));
    }

    @Test
    void suaSoTienThiChuKySai() {
        Map<String, String> callback = signedCallback();
        callback.put("amount", "1");

        assertFalse(gateway.verify(callback));
    }

    @Test
    void khongCoChuKyThiBiTuChoi() {
        Map<String, String> callback = signedCallback();
        callback.remove("signature");

        assertFalse(gateway.verify(callback));
    }
}