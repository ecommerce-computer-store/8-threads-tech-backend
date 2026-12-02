package threads.tech.service.payment;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import threads.tech.dto.response.payment.PaymentMethodResponse;
import threads.tech.dto.response.payment.PaymentStatusResponse;
import threads.tech.entity.Order;
import threads.tech.entity.OrderStatusHistory;
import threads.tech.entity.Payment;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.OrderStatusHistoryRepository;
import threads.tech.repository.PaymentRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.audit.AuditService;
import threads.tech.service.order.OrderEmailEvent;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import lombok.RequiredArgsConstructor;

@Slf4j
@Service
public class PaymentService {

    public static final String PAYMENT_PENDING = "PENDING";
    public static final String PAYMENT_PAID = "PAID";
    public static final String PAYMENT_FAILED = "FAILED";
    public static final String PAYMENT_EXPIRED = "EXPIRED";

    static final String ORDER_PENDING_PAYMENT = "PENDING_PAYMENT";
    static final String ORDER_PENDING = "PENDING";

    /** Dữ liệu mang ra khỏi transaction (giá trị thuần, không phải entity). */
    private record PendingPayment(
            Long paymentId,
            String ref,
            String orderCode,
            String method,
            BigDecimal amount,
            LocalDateTime deadline
    ) {
    }

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final VnpayGateway vnpayGateway;
    private final MomoGateway momoGateway;
    private final TransactionTemplate tx;

    private final ApplicationEventPublisher eventPublisher;
    private final AuditService auditService;

    private final JsonUtil jsonUtil;

    public PaymentService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            OrderStatusHistoryRepository historyRepository,
            UserRepository userRepository,
            VnpayGateway vnpayGateway,
            MomoGateway momoGateway,
            PlatformTransactionManager transactionManager,
            ApplicationEventPublisher eventPublisher,
            AuditService auditService, JsonUtil jsonUtil
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.vnpayGateway = vnpayGateway;
        this.momoGateway = momoGateway;
        this.tx = new TransactionTemplate(transactionManager);
        this.eventPublisher = eventPublisher;
        this.auditService = auditService;
        this.jsonUtil = jsonUtil;
    }

    public List<PaymentMethodResponse> getMethods() {
        return List.of(
                PaymentMethodResponse.builder()
                        .code(PaymentMethods.COD)
                        .name("Thanh toán khi nhận hàng (COD)")
                        .description("Thanh toán cho đơn vị vận chuyển khi nhận sản phẩm.")
                        .enabled(true)
                        .online(false)
                        .build(),
                PaymentMethodResponse.builder()
                        .code(PaymentMethods.VNPAY)
                        .name("Chuyển khoản ngân hàng / VNPAY")
                        .description("Thanh toán an toàn qua cổng VNPAY (thẻ ATM, QR, thẻ quốc tế).")
                        .enabled(vnpayGateway.isConfigured())
                        .online(true)
                        .build(),
                PaymentMethodResponse.builder()
                        .code(PaymentMethods.MOMO)
                        .name("Ví điện tử MoMo")
                        .description("Thanh toán nhanh bằng ví MoMo.")
                        .enabled(momoGateway.isConfigured())
                        .online(true)
                        .build()
        );
    }

    public boolean isAvailable(String method) {
        if (PaymentMethods.COD.equals(method)) {
            return true;
        }
        if (PaymentMethods.VNPAY.equals(method)) {
            return vnpayGateway.isConfigured();
        }
        if (PaymentMethods.MOMO.equals(method)) {
            return momoGateway.isConfigured();
        }
        return false;
    }

    public String startPayment(String email, String orderCode, String clientIp) {

        // Bước 1 (transaction ngắn): kiểm tra đơn và ghi bản ghi Payment PENDING
        PendingPayment pending = tx.execute(status -> {
            User user = userRepository.findByEmailIgnoreCase(email)
                    .orElseThrow(() ->
                            new IllegalArgumentException("Không tìm thấy người dùng"));

            Order order = orderRepository
                    .findByOrderCodeAndUserIdForUpdate(orderCode, user.getId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));

            if (!PaymentMethods.isOnline(order.getPaymentMethod())) {
                throw new BusinessException(
                        ErrorCode.ORDER_NOT_PAYABLE,
                        "Đơn hàng này thanh toán khi nhận hàng."
                );
            }

            if (!ORDER_PENDING_PAYMENT.equals(order.getStatus())) {
                throw new BusinessException(
                        ErrorCode.ORDER_NOT_PAYABLE,
                        "Đơn hàng không ở trạng thái chờ thanh toán."
                );
            }

            LocalDateTime deadline = order.getPaymentDeadline();

            if (deadline == null || !LocalDateTime.now().isBefore(deadline)) {
                throw new BusinessException(
                        ErrorCode.ORDER_NOT_PAYABLE,
                        "Đơn hàng đã hết hạn thanh toán."
                );
            }

            if (!isAvailable(order.getPaymentMethod())) {
                throw new BusinessException(
                        ErrorCode.PAYMENT_METHOD_NOT_SUPPORTED,
                        "Phương thức thanh toán này tạm thời không khả dụng."
                );
            }

            // Các link cũ chưa thanh toán không còn là lần thanh toán hiện tại
            paymentRepository.markPendingAs(order.getId(), PAYMENT_EXPIRED);

            Payment payment = paymentRepository.save(Payment.builder()
                    .order(order)
                    .method(order.getPaymentMethod())
                    .providerRequestId(UUID.randomUUID().toString().replace("-", ""))
                    .amount(order.getTotalAmount())
                    .status(PAYMENT_PENDING)
                    .expiredAt(deadline)
                    .build());

            return new PendingPayment(
                    payment.getId(),
                    payment.getProviderRequestId(),
                    order.getOrderCode(),
                    order.getPaymentMethod(),
                    order.getTotalAmount(),
                    deadline
            );
        });

        // Bước 2 (ngoài transaction): lấy URL từ cổng
        String paymentUrl;
        String requestJson;
        String responseJson = null;

        try {
            String orderInfo = "Thanh toan don hang " + pending.orderCode();

            Map<String, Object> requestInfo = new LinkedHashMap<>();
            requestInfo.put("method", pending.method());
            requestInfo.put("txnRef", pending.ref());
            requestInfo.put("amount", pending.amount().toPlainString());
            requestInfo.put("orderInfo", orderInfo);
            requestJson = jsonUtil.toJson(requestInfo);

            if (PaymentMethods.VNPAY.equals(pending.method())) {
                Duration ttl = Duration.between(LocalDateTime.now(), pending.deadline());

                paymentUrl = vnpayGateway.buildPaymentUrl(
                        pending.ref(),
                        pending.amount(),
                        orderInfo,
                        normalizeIp(clientIp),
                        ttl
                );
            } else {
                MomoGateway.CreateResult result = momoGateway.createPayment(
                        pending.ref(),
                        pending.amount(),
                        orderInfo
                );

                paymentUrl = result.payUrl();
                responseJson = jsonUtil.toJson(result.raw());
            }
        } catch (RuntimeException e) {
            log.warn("Không tạo được liên kết thanh toán {} cho đơn {}: {}",
                    pending.method(), pending.orderCode(), e.getMessage());

            markAttemptFailed(pending.paymentId(), e.getMessage());
            throw e;
        }

        // Bước 3 (transaction ngắn): lưu URL
        String finalRequestJson = requestJson;
        String finalResponseJson = responseJson;
        String finalUrl = paymentUrl;

        tx.executeWithoutResult(status ->
                paymentRepository.findById(pending.paymentId()).ifPresent(payment -> {
                    payment.setPaymentUrl(finalUrl);
                    payment.setProviderRequest(finalRequestJson);
                    payment.setProviderResponse(finalResponseJson);
                })
        );

        return paymentUrl;
    }

    private void markAttemptFailed(Long paymentId, String reason) {
        try {
            tx.executeWithoutResult(status ->
                    paymentRepository.findById(paymentId).ifPresent(payment -> {
                        payment.setStatus(PAYMENT_FAILED);

                        Map<String, Object> info = new LinkedHashMap<>();
                        info.put("error", reason == null ? "unknown" : reason);
                        payment.setProviderResponse(jsonUtil.toJson(info));
                    })
            );
        } catch (RuntimeException e) {
            log.error("Không ghi được trạng thái lỗi của lần thanh toán {}", paymentId, e);
        }
    }

    public static final String PAYMENT_REFUND_REQUIRED = "REFUND_REQUIRED";

    public enum IpnResult { SUCCESS, ALREADY_PROCESSED, NOT_FOUND, AMOUNT_MISMATCH, INVALID_SIGNATURE }

    public IpnResult handleVnpayIpn(Map<String, String> params) {
        if (!vnpayGateway.verify(params)) return IpnResult.INVALID_SIGNATURE;     // lớp 1

        BigDecimal amount = parseAmount(params.get("vnp_Amount"), 2);             // VNPAY gửi tiền × 100
        boolean success = "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.get("vnp_TransactionStatus"));

        return applyGatewayResult(PaymentMethods.VNPAY, params.get("vnp_TxnRef"), amount,
                success, params.get("vnp_TransactionNo"), jsonUtil.toJson(params));
    }

    public IpnResult handleMomoIpn(Map<String, String> params) {
        if (!momoGateway.verify(params)) return IpnResult.INVALID_SIGNATURE;

        boolean success = "0".equals(params.get("resultCode"));                   // autoCapture=true
        return applyGatewayResult(PaymentMethods.MOMO, params.get("orderId"),
                parseAmount(params.get("amount"), 0), success,
                params.get("transId"), jsonUtil.toJson(params));
    }

    IpnResult applyGatewayResult(String method, String ref, BigDecimal paidAmount,
                                 boolean success, String transactionId, String rawJson) {
        if (ref == null || ref.isBlank()) return IpnResult.NOT_FOUND;

        return tx.execute(status -> {
            Long orderId = paymentRepository.findOrderIdByProviderRequestId(ref).orElse(null);
            if (orderId == null) return IpnResult.NOT_FOUND;

            // Khóa đơn TRƯỚC, đọc payment SAU → luôn thấy dữ liệu mới nhất
            Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
            Payment payment = paymentRepository.findByProviderRequestId(ref).orElse(null);
            if (order == null || payment == null || !method.equals(payment.getMethod()))
                return IpnResult.NOT_FOUND;                                        // lớp 2

            if (paidAmount == null || paidAmount.compareTo(payment.getAmount()) != 0) {
                log.error("Sai số tiền: lần thanh toán {} tạo {} nhưng cổng báo {}",
                        ref, payment.getAmount(), paidAmount);
                return IpnResult.AMOUNT_MISMATCH;                                  // lớp 3
            }

            if (PAYMENT_PAID.equals(payment.getStatus()) || PAYMENT_FAILED.equals(payment.getStatus())
                    || PAYMENT_REFUND_REQUIRED.equals(payment.getStatus()))
                return IpnResult.ALREADY_PROCESSED;                                // lớp 4

            payment.setProviderResponse(rawJson);

            if (!success) {                         // đơn vẫn PENDING_PAYMENT, khách thử lại được
                payment.setStatus(PAYMENT_FAILED);
                auditService.log(order.getUser(), "PAYMENT", "PAYMENT_FAILED", "FAILED", true,
                        "payments", String.valueOf(payment.getId()),
                        "Thanh toán thất bại qua " + method + " cho đơn " + order.getOrderCode());
                return IpnResult.SUCCESS;
            }

            payment.setProviderTransactionId(transactionId);
            payment.setPaidAt(LocalDateTime.now());

            boolean paymentWindowOpen = order.getPaymentDeadline() != null
                    && LocalDateTime.now().isBefore(order.getPaymentDeadline());
            if (ORDER_PENDING_PAYMENT.equals(order.getStatus())
                    && !PAYMENT_EXPIRED.equals(payment.getStatus())
                    && paymentWindowOpen) {
                payment.setStatus(PAYMENT_PAID);
                order.setStatus(ORDER_PENDING);
                order.setPaymentStatus(PAYMENT_PAID);
                historyRepository.save(OrderStatusHistory.builder()
                        .order(order).oldStatus(ORDER_PENDING_PAYMENT).newStatus(ORDER_PENDING)
                        .note("Thanh toán thành công qua " + method + ", mã GD " + transactionId)
                        .build());
                eventPublisher.publishEvent(OrderEmailEvent.paid(order.getId()));
                auditService.log(order.getUser(), "PAYMENT", "PAYMENT_SUCCESS", "SUCCESS", false,
                        "payments", String.valueOf(payment.getId()),
                        "Thanh toán thành công qua " + method + " cho đơn " + order.getOrderCode());
            } else {                                // tiền đã trừ nhưng đơn đã hủy/hết hạn
                payment.setStatus(PAYMENT_REFUND_REQUIRED);
                log.error("Cần hoàn tiền: đơn {} ở trạng thái {} nhưng nhận được tiền từ {} (GD {})",
                        order.getOrderCode(), order.getStatus(), method, transactionId);
            }
            return IpnResult.SUCCESS;
        });
    }

    public PaymentStatusResponse getStatus(String email, String orderCode) {
        return tx.execute(status -> {
            User user = userRepository.findByEmailIgnoreCase(email)
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy người dùng"));

            // Tìm theo cả mã đơn lẫn userId: không xem được đơn của người khác
            Order order = orderRepository.findByOrderCodeAndUser_Id(orderCode, user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));

            String attemptStatus = paymentRepository.findFirstByOrder_IdOrderByIdDesc(order.getId())
                    .map(Payment::getStatus)
                    .orElse(null);

            return PaymentStatusResponse.builder()
                    .orderCode(order.getOrderCode())
                    .orderStatus(order.getStatus())
                    .paymentMethod(order.getPaymentMethod())
                    .paymentStatus(order.getPaymentStatus())
                    .attemptStatus(attemptStatus)
                    .paid(PAYMENT_PAID.equals(order.getPaymentStatus()))
                    .build();
        });
    }

    public PaymentStatusResponse confirmReturn(String email, String orderCode, Map<String, String> params) {
        IpnResult result;
        if (params.containsKey("vnp_TxnRef"))       result = handleVnpayIpn(params);
        else if (params.containsKey("partnerCode")) result = handleMomoIpn(params);
        else                                        result = IpnResult.NOT_FOUND;

        if (result != IpnResult.SUCCESS && result != IpnResult.ALREADY_PROCESSED) {
            log.warn("Tham số redirect không hợp lệ ({}) cho đơn {}", result, orderCode);
        }
        // Dù kết quả thế nào cũng trả trạng thái THẬT trong DB, không trả theo tham số
        return getStatus(email, orderCode);
    }

    private static BigDecimal parseAmount(String raw, int scaleShift) {
        try { return new BigDecimal(raw.trim()).movePointLeft(scaleShift); }
        catch (RuntimeException e) { return null; }
    }

    private static String normalizeIp(String ip) {
        if (ip == null || ip.isBlank() || ip.contains(":")) {
            return "127.0.0.1";
        }
        return ip.trim();
    }
}