package threads.tech.service.payment;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentSignerTest {

    @Test
    void hmacSha256_khopGiaTriDaBiet() {
        assertEquals(
                "6967319d0e20062203176d7a336e093c7cc82a5ae1389cc05f1590a1327de819",
                PaymentSigner.hmacSha256Hex("secret", "accessKey=abc&amount=50000")
        );
    }

    @Test
    void hmacSha512_khopGiaTriDaBiet() {
        assertEquals(
                "983e37f1f5a87b16892c3337c8c9ddc0b39bacc237c1af292c8440ea9a2cb30651bbb97048b32ace821c8d35d608a789a605f56403729c301ee722b1525cbf9b",
                PaymentSigner.hmacSha512Hex("secret", "vnp_Amount=100&vnp_TxnRef=X1")
        );
    }

    @Test
    void signatureEquals_khongPhanBietHoaThuong() {
        assertTrue(PaymentSigner.signatureEquals("ABC", "abc"));
        assertFalse(PaymentSigner.signatureEquals("abc", "abd"));
        assertFalse(PaymentSigner.signatureEquals(null, "abc"));
    }
}