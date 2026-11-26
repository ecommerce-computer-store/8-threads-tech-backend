package threads.tech.service.payment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class MomoGateway {

    public record CreateResult(String payUrl, Map<String, Object> raw) {
    }

    private final String partnerCode;
    private final String accessKey;
    private final String secretKey;
    private final String endpoint;
    private final String redirectUrl;
    private final String ipnUrl;
    private final String requestType;
    private final RestClient restClient;

    public MomoGateway(
            @Value("${payment.momo.partner-code:}") String partnerCode,
            @Value("${payment.momo.access-key:}") String accessKey,
            @Value("${payment.momo.secret-key:}") String secretKey,
            @Value("${payment.momo.endpoint:https://test-payment.momo.vn/v2/gateway/api/create}") String endpoint,
            @Value("${payment.momo.request-type:captureWallet}") String requestType,
            @Value("${payment.return-url:http://localhost:5173/thanh-toan/ket-qua}") String redirectUrl,
            @Value("${payment.ipn-base-url:http://localhost:8080}") String ipnBaseUrl
    ) {
        this.partnerCode = trim(partnerCode);
        this.accessKey = trim(accessKey);
        this.secretKey = trim(secretKey);
        this.endpoint = endpoint;
        this.requestType = requestType;
        this.redirectUrl = redirectUrl;
        this.ipnUrl = ipnBaseUrl.replaceAll("/+$", "") + "/api/payments/momo/ipn";

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(15));

        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean isConfigured() {
        return !partnerCode.isBlank() && !accessKey.isBlank() && !secretKey.isBlank();
    }

    /** requestId và orderId dùng cùng một mã giao dịch duy nhất cho mỗi lần thanh toán. */
    @SuppressWarnings("unchecked")
    public CreateResult createPayment(String txnRef, BigDecimal amountVnd, String orderInfo) {
        String amount = amountVnd.setScale(0, RoundingMode.HALF_UP).toPlainString();
        String extraData = "";

        String signature = MomoSignature.forCreateRequest(
                secretKey, accessKey, amount, extraData, ipnUrl,
                txnRef, orderInfo, partnerCode, redirectUrl, txnRef, requestType
        );

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("partnerCode", partnerCode);
        body.put("requestId", txnRef);
        body.put("amount", Long.parseLong(amount));
        body.put("orderId", txnRef);
        body.put("orderInfo", orderInfo);
        body.put("redirectUrl", redirectUrl);
        body.put("ipnUrl", ipnUrl);
        body.put("lang", "vi");
        body.put("requestType", requestType);
        body.put("autoCapture", true);
        body.put("extraData", extraData);
        body.put("signature", signature);

        Map<String, Object> response;

        try {
            response = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
        } catch (Exception e) {
            throw new BusinessException(
                    ErrorCode.PAYMENT_GATEWAY_ERROR,
                    "Không kết nối được cổng thanh toán MoMo. Vui lòng thử lại."
            );
        }

        if (response == null) {
            throw new BusinessException(
                    ErrorCode.PAYMENT_GATEWAY_ERROR,
                    "Cổng thanh toán MoMo không phản hồi."
            );
        }

        Object resultCode = response.get("resultCode");
        Object payUrl = response.get("payUrl");

        if (resultCode == null || !"0".equals(String.valueOf(resultCode))
                || payUrl == null || String.valueOf(payUrl).isBlank()) {
            Object message = response.get("message");
            throw new BusinessException(
                    ErrorCode.PAYMENT_GATEWAY_ERROR,
                    "MoMo từ chối tạo giao dịch" + (message == null ? "." : ": " + message)
            );
        }

        return new CreateResult(String.valueOf(payUrl), response);
    }

    /** Kiểm tra chữ ký kết quả MoMo gửi về (IPN hoặc redirect). */
    public boolean verify(Map<String, String> params) {
        String received = params.get("signature");

        if (!isConfigured() || received == null || received.isBlank()) {
            return false;
        }

        String expected = MomoSignature.forCallback(secretKey, accessKey, params);

        return PaymentSigner.signatureEquals(expected, received);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}