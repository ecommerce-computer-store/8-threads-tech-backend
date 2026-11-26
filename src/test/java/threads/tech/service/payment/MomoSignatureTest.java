package threads.tech.service.payment;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MomoSignatureTest {

    @Test
    void chuKyRequestTaoGiaoDich_khopGiaTriDaBiet() {
        String signature = MomoSignature.forCreateRequest(
                "SK", "AK", "50000", "", "https://x/ipn",
                "ord1", "info", "PC", "https://x/ret", "ord1", "captureWallet"
        );

        assertEquals(
                "395d79b0b0362f685dc23e3edb0beb10ea0e5482c09f3e7a18cad6b496e481bb",
                signature
        );
    }

    @Test
    void chuKyKetQuaMomoGuiVe_khopGiaTriDaBiet() {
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

        assertEquals(
                "4ec6cca2cc8e8eafdd951e3cf517dd1a12a8e812c097887d72bf8bb7c252538c",
                MomoSignature.forCallback("SK", "AK", callback)
        );
    }
}