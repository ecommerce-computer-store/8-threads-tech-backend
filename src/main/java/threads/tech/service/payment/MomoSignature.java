package threads.tech.service.payment;

import java.util.Map;

public final class MomoSignature {

    private MomoSignature() {
    }

    /** Chữ ký cho request tạo giao dịch gửi sang MoMo. */
    public static String forCreateRequest(
            String secretKey,
            String accessKey,
            String amount,
            String extraData,
            String ipnUrl,
            String orderId,
            String orderInfo,
            String partnerCode,
            String redirectUrl,
            String requestId,
            String requestType
    ) {
        String raw = "accessKey=" + accessKey
                + "&amount=" + amount
                + "&extraData=" + extraData
                + "&ipnUrl=" + ipnUrl
                + "&orderId=" + orderId
                + "&orderInfo=" + orderInfo
                + "&partnerCode=" + partnerCode
                + "&redirectUrl=" + redirectUrl
                + "&requestId=" + requestId
                + "&requestType=" + requestType;

        return PaymentSigner.hmacSha256Hex(secretKey, raw);
    }

    /** Chữ ký của kết quả MoMo gửi về (IPN và redirect có cùng định dạng). */
    public static String forCallback(
            String secretKey,
            String accessKey,
            Map<String, String> p
    ) {
        String raw = "accessKey=" + accessKey
                + "&amount=" + value(p, "amount")
                + "&extraData=" + value(p, "extraData")
                + "&message=" + value(p, "message")
                + "&orderId=" + value(p, "orderId")
                + "&orderInfo=" + value(p, "orderInfo")
                + "&orderType=" + value(p, "orderType")
                + "&partnerCode=" + value(p, "partnerCode")
                + "&payType=" + value(p, "payType")
                + "&requestId=" + value(p, "requestId")
                + "&responseTime=" + value(p, "responseTime")
                + "&resultCode=" + value(p, "resultCode")
                + "&transId=" + value(p, "transId");

        return PaymentSigner.hmacSha256Hex(secretKey, raw);
    }

    private static String value(Map<String, String> map, String key) {
        String v = map.get(key);
        return v == null ? "" : v;
    }
}