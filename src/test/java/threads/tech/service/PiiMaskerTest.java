package threads.tech.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PiiMaskerTest {

    private final PiiMasker piiMasker = new PiiMasker();

    @Test
    void masksEmailsAndVietnamesePhoneFormats() {
        assertEquals("[email đã ẩn]", piiMasker.mask("user@example.com"));
        assertEquals("[số điện thoại đã ẩn]", piiMasker.mask("0912345678"));
        assertEquals("[số điện thoại đã ẩn]", piiMasker.mask("0912 345 678"));
        assertEquals("[số điện thoại đã ẩn]", piiMasker.mask("+84912345678"));
        assertEquals("[số điện thoại đã ẩn]", piiMasker.mask("091-234-5678"));
        assertEquals("[số điện thoại đã ẩn]", piiMasker.mask("84912345678"));
    }

    @Test
    void masksAccountNumbersButPreservesOrderCodesAndPlainText() {
        assertEquals("[số tài khoản đã ẩn]", piiMasker.mask("123456789012"));
        assertEquals("Mã đơn DH240101001 đang xử lý", piiMasker.mask("Mã đơn DH240101001 đang xử lý"));
        assertEquals("Xin chào bạn", piiMasker.mask("Xin chào bạn"));
        assertEquals("", piiMasker.mask(null));
    }

    @Test
    void masksMultipleKindsOfPiiInSameMessage() {
        assertEquals("Gọi [số điện thoại đã ẩn] hoặc [email đã ẩn]",
                piiMasker.mask("Gọi 0912 345 678 hoặc user@example.com"));
    }
}
