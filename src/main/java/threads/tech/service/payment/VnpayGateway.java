package threads.tech.service.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

@Component
public class VnpayGateway {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;
    private final String returnUrl;

    public VnpayGateway(
            @Value("${payment.vnpay.tmn-code:}") String tmnCode,
            @Value("${payment.vnpay.hash-secret:}") String hashSecret,
            @Value("${payment.vnpay.pay-url:https://sandbox.vnpayment.vn/paymentv2/vpcpay.html}") String payUrl,
            @Value("${payment.return-url:http://localhost:5173/thanh-toan/ket-qua}") String returnUrl
    ) {
        this.tmnCode = tmnCode == null ? "" : tmnCode.trim();
        this.hashSecret = hashSecret == null ? "" : hashSecret.trim();
        this.payUrl = payUrl;
        this.returnUrl = returnUrl;
    }

    public boolean isConfigured() {
        return !tmnCode.isBlank() && !hashSecret.isBlank();
    }

    public String buildPaymentUrl(
            String txnRef,
            BigDecimal amountVnd,
            String orderInfo,
            String ipAddress,
            Duration ttl
    ) {
        ZonedDateTime now = ZonedDateTime.now(VIETNAM);
        Duration safeTtl = ttl.compareTo(Duration.ofMinutes(1)) < 0 ? Duration.ofMinutes(1) : ttl;

        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", tmnCode);
        params.put("vnp_Amount", amountVnd.movePointRight(2)
                .setScale(0, RoundingMode.HALF_UP).toPlainString());
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", ipAddress);
        params.put("vnp_CreateDate", now.format(DATE_FORMAT));
        params.put("vnp_ExpireDate", now.plus(safeTtl).format(DATE_FORMAT));

        String query = joinEncoded(params);
        String secureHash = PaymentSigner.hmacSha512Hex(hashSecret, query);

        return payUrl + "?" + query + "&vnp_SecureHash=" + secureHash;
    }

    /** Kiểm tra chữ ký của tham số VNPAY gửi về (IPN hoặc return URL). */
    public boolean verify(Map<String, String> params) {
        String receivedHash = params.get("vnp_SecureHash");

        if (!isConfigured() || receivedHash == null || receivedHash.isBlank()) {
            return false;
        }

        Map<String, String> signed = new TreeMap<>();

        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();

            if (key.startsWith("vnp_")
                    && !"vnp_SecureHash".equals(key)
                    && !"vnp_SecureHashType".equals(key)) {
                signed.put(key, entry.getValue());
            }
        }

        String expected = PaymentSigner.hmacSha512Hex(hashSecret, joinEncoded(signed));

        return PaymentSigner.signatureEquals(expected, receivedHash);
    }

    /** key=giá_trị_đã_mã_hóa nối bằng &, bỏ các giá trị rỗng, sắp xếp theo key. */
    private static String joinEncoded(Map<String, String> sortedParams) {
        StringBuilder out = new StringBuilder();

        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            String value = entry.getValue();

            if (value == null || value.isEmpty()) {
                continue;
            }

            if (out.length() > 0) {
                out.append('&');
            }

            out.append(entry.getKey())
                    .append('=')
                    .append(PaymentSigner.urlEncodeAscii(value));
        }

        return out.toString();
    }
}