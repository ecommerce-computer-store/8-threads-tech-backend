package threads.tech.service.payment;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public final class PaymentSigner {

    private PaymentSigner() {
    }

    public static String hmacSha512Hex(String secret, String data) {
        return hmacHex("HmacSHA512", secret, data);
    }

    public static String hmacSha256Hex(String secret, String data) {
        return hmacHex("HmacSHA256", secret, data);
    }

    private static String hmacHex(String algorithm, String secret, String data) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), algorithm));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));

            StringBuilder hex = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Không thể tạo chữ ký thanh toán", e);
        }
    }

    /** So sánh chữ ký theo thời gian không đổi, không phân biệt hoa thường. */
    public static boolean signatureEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }

        return MessageDigest.isEqual(
                expected.toLowerCase().getBytes(StandardCharsets.UTF_8),
                actual.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    public static String urlEncodeAscii(String value) {
        return URLEncoder.encode(value, StandardCharsets.US_ASCII);
    }
}