package threads.tech.service.aftersales;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.common.constant.AfterSalesConstants.RefundMethod;
import threads.tech.common.constant.AfterSalesConstants.RefundStatus;
import threads.tech.common.constant.AfterSalesConstants.RequestStatus;
import threads.tech.dto.request.aftersales.AdminSubmitRefundInfoRequest;
import threads.tech.dto.response.aftersales.AdminRefundPreviewResponse;
import threads.tech.entity.AfterSalesRefund;
import threads.tech.entity.AfterSalesRequest;
import threads.tech.entity.AfterSalesStatusHistory;
import threads.tech.entity.Order;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.AfterSalesRequestRepository;
import threads.tech.repository.AfterSalesStatusHistoryRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.TelegramService;
import threads.tech.service.TelegramService.InlineButton;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * Bước cuối của trả hàng: duyệt hoàn tiền qua Telegram.
 *
 * WAITING_REFUND_INFO      ADMIN nhập số tiền + tài khoản nhận
 *   -> WAITING_REFUND_APPROVAL  gửi tin Telegram có nút cho quản lý
 *   -> COMPLETED (hoàn tiền SUCCESS) | REFUND_REJECTED (hoàn tiền FAILED)
 *
 * Mọi lệnh gọi Telegram nằm ở controller / poller, không nằm trong transaction
 * quyết định, để Telegram lỗi không làm rollback dữ liệu đã duyệt.
 */
@Slf4j
@Service
public class RefundApprovalService {

    // callback_data: "rf:<action>:<requestId>" (Telegram giới hạn 64 byte)
    public static final String CALLBACK_PREFIX = "rf:";
    public static final String ASK_APPROVE = "ask_a";
    public static final String ASK_REJECT = "ask_r";
    public static final String CONFIRM_APPROVE = "ok_a";
    public static final String CONFIRM_REJECT = "ok_r";
    public static final String BACK = "back";

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    private final AfterSalesRequestRepository requestRepository;
    private final AfterSalesStatusHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final TelegramService telegramService;

    public RefundApprovalService(
            AfterSalesRequestRepository requestRepository,
            AfterSalesStatusHistoryRepository historyRepository,
            UserRepository userRepository,
            @Qualifier("refundTelegramService") TelegramService telegramService
    ) {
        this.requestRepository = requestRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.telegramService = telegramService;
    }

    // Nơi nhận tin duyệt: chat riêng của quản lý (hoặc group)
    @Value("${telegram.refund-approver-chat-id:}")
    private String approverChatId;

    // Telegram user id được phép bấm duyệt, cách nhau dấu phẩy.
    // Bỏ trống = chỉ người có id trùng approverChatId (chat riêng).
    @Value("${telegram.refund-approver-user-ids:}")
    private String approverUserIds;

    // ==================== 1. GỢI Ý SỐ TIỀN ====================

    @Transactional(readOnly = true)
    public AdminRefundPreviewResponse preview(Long id) {
        AfterSalesRequest request = getReturn(id);
        Amounts amounts = calculate(request);

        return new AdminRefundPreviewResponse(
                amounts.quantity(),
                amounts.unitPrice(),
                amounts.original(),
                amounts.discount(),
                amounts.max(),
                isTelegramReady()
        );
    }

    // ==================== 2. ADMIN NHẬP THÔNG TIN ====================

    /**
     * Lưu thông tin hoàn tiền và chuyển sang chờ quản lý duyệt.
     * Cho sửa lại khi đang chờ duyệt (ADMIN nhập nhầm số tài khoản):
     * tin Telegram cũ sẽ bị vô hiệu vì messageId thay đổi.
     */
    @Transactional
    public void submitRefundInfo(
            Long id,
            String adminEmail,
            AdminSubmitRefundInfoRequest form
    ) {
        User admin = userRepository.findByEmailIgnoreCase(adminEmail)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.INVALID_REQUEST, "Không tìm thấy ADMIN"));

        AfterSalesRequest request = requestRepository
                .findByIdAndTypeForUpdate(id, AfterSalesConstants.Type.RETURN)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.INVALID_REQUEST, "Không tìm thấy yêu cầu RETURN"));

        RequestStatus oldStatus = request.getStatus();

        if (oldStatus != RequestStatus.WAITING_REFUND_INFO
                && oldStatus != RequestStatus.WAITING_REFUND_APPROVAL) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ nhập thông tin hoàn tiền sau khi hoàn tất kiểm tra sản phẩm"
            );
        }

        Amounts amounts = calculate(request);
        BigDecimal amount = form.getAmount().setScale(2, RoundingMode.HALF_UP);

        if (amount.compareTo(amounts.max()) > 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số tiền hoàn không được vượt quá " + money(amounts.max())
            );
        }

        RefundMethod method = parseMethod(form.getMethod());

        AfterSalesRefund refund = request.getRefund();

        if (refund == null) {
            refund = AfterSalesRefund.builder()
                    .refundCode(newRefundCode())
                    .request(request)
                    .build();
            request.setRefund(refund);
        }

        refund.setOriginalAmount(amounts.original());
        refund.setDiscountAmount(amounts.discount());
        refund.setAmount(amount);
        refund.setMethod(method);
        refund.setBankName(form.getBankName().trim());
        refund.setBankAccountNumber(form.getBankAccountNumber().replace(" ", ""));
        refund.setBankAccountName(form.getBankAccountName().trim().toUpperCase(Locale.ROOT));
        refund.setAdminNote(StringUtils.hasText(form.getAdminNote()) ? form.getAdminNote().trim() : null);
        refund.setProcessedBy(admin);
        refund.setStatus(RefundStatus.PENDING);

        request.setAcceptedQuantity(amounts.quantity());
        request.setStatus(RequestStatus.WAITING_REFUND_APPROVAL);

        saveHistory(
                request,
                oldStatus,
                RequestStatus.WAITING_REFUND_APPROVAL,
                admin,
                (oldStatus == RequestStatus.WAITING_REFUND_APPROVAL
                        ? "ADMIN cập nhật thông tin hoàn tiền: "
                        : "ADMIN gửi đề nghị hoàn tiền: ")
                        + money(amount) + " qua " + methodLabel(method)
        );

        requestRepository.save(request);
    }

    // ==================== 3. GỬI TIN TELEGRAM ====================

    /** Thông tin tin nhắn cũ (nếu có) để controller gỡ nút sau khi gửi tin mới. */
    public record SentMessage(String chatId, Long messageId, String oldChatId, Long oldMessageId) {
    }

    /**
     * Gửi (hoặc gửi lại) tin duyệt cho quản lý, lưu messageId mới.
     * Ném lỗi nếu Telegram chưa cấu hình / gửi thất bại để ADMIN biết.
     */
    @Transactional
    public SentMessage sendApprovalMessage(Long id) {
        if (!isTelegramReady()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chưa cấu hình telegram.bot-token hoặc telegram.refund-approver-chat-id"
            );
        }

        AfterSalesRequest request = getReturn(id);

        if (request.getStatus() != RequestStatus.WAITING_REFUND_APPROVAL
                || request.getRefund() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Yêu cầu không ở trạng thái chờ quản lý duyệt hoàn tiền"
            );
        }

        String oldChatId = request.getTelegramChatId();
        Long oldMessageId = request.getTelegramMessageId();

        Long messageId = telegramService.sendHtmlWithButtons(
                approverChatId,
                buildMessage(request, LocalDateTime.now()),
                decisionButtons(request.getId())
        );

        request.setTelegramChatId(approverChatId.trim());
        request.setTelegramMessageId(messageId);
        requestRepository.save(request);

        return new SentMessage(approverChatId.trim(), messageId, oldChatId, oldMessageId);
    }

    // ==================== 4. QUẢN LÝ BẤM NÚT ====================

    /** Dữ liệu một lần bấm nút, lấy từ callback_query của Telegram. */
    public record Callback(
            String callbackId,
            String data,
            Long fromUserId,
            String fromName,
            String chatId,
            Long messageId
    ) {
    }

    /**
     * Việc poller cần làm với Telegram sau khi xử lý.
     * newText != null: sửa cả nội dung; buttons != null: đổi hàng nút.
     */
    public record CallbackResult(
            String toast,
            String newText,
            List<InlineButton> buttons,
            DecisionMail mail
    ) {
        static CallbackResult toast(String text) {
            return new CallbackResult(text, null, null, null);
        }
    }

    /** Thông tin để báo email cho khách sau khi có quyết định. */
    public record DecisionMail(
            String email,
            String customerName,
            String requestCode,
            boolean approved,
            BigDecimal amount
    ) {
    }

    @Transactional
    public CallbackResult handleCallback(Callback cb) {
        String[] parts = cb.data() == null ? new String[0] : cb.data().split(":");

        if (parts.length != 3 || !cb.data().startsWith(CALLBACK_PREFIX)) {
            return CallbackResult.toast("Nút không hợp lệ");
        }

        String action = parts[1];
        long requestId;

        try {
            requestId = Long.parseLong(parts[2]);
        } catch (NumberFormatException ex) {
            return CallbackResult.toast("Nút không hợp lệ");
        }

        // Chỉ chấp nhận bấm trong đúng chat đã cấu hình, bởi đúng người được phép
        if (!approverChatId.trim().equals(cb.chatId()) || !isAllowedApprover(cb.fromUserId())) {
            log.warn("Từ chối callback hoàn tiền từ user {} trong chat {}", cb.fromUserId(), cb.chatId());
            return CallbackResult.toast("Bạn không có quyền duyệt hoàn tiền");
        }

        AfterSalesRequest request = requestRepository
                .findByIdAndTypeForUpdate(requestId, AfterSalesConstants.Type.RETURN)
                .orElse(null);

        if (request == null) {
            return CallbackResult.toast("Không tìm thấy yêu cầu");
        }

        // Tin cũ (đã gửi lại / đã xử lý) không được dùng để duyệt nữa
        if (request.getTelegramMessageId() == null
                || !request.getTelegramMessageId().equals(cb.messageId())) {
            return new CallbackResult("Tin nhắn này đã cũ", null, List.of(), null);
        }

        if (request.getStatus() != RequestStatus.WAITING_REFUND_APPROVAL) {
            return new CallbackResult(
                    "Yêu cầu đã được xử lý trước đó",
                    buildMessage(request, submittedAt(request)) + decisionFooter(request),
                    List.of(),
                    null
            );
        }

        return switch (action) {
            case ASK_APPROVE -> new CallbackResult(
                    "Bấm xác nhận để duyệt " + money(request.getRefund().getAmount()),
                    null,
                    List.of(
                            new InlineButton("✅ Xác nhận CHẤP NHẬN", callback(CONFIRM_APPROVE, requestId)),
                            new InlineButton("↩ Quay lại", callback(BACK, requestId))
                    ),
                    null
            );
            case ASK_REJECT -> new CallbackResult(
                    "Bấm xác nhận để từ chối hoàn tiền",
                    null,
                    List.of(
                            new InlineButton("❌ Xác nhận TỪ CHỐI", callback(CONFIRM_REJECT, requestId)),
                            new InlineButton("↩ Quay lại", callback(BACK, requestId))
                    ),
                    null
            );
            case BACK -> new CallbackResult(null, null, decisionButtons(requestId), null);
            case CONFIRM_APPROVE -> decide(request, true, cb);
            case CONFIRM_REJECT -> decide(request, false, cb);
            default -> CallbackResult.toast("Nút không hợp lệ");
        };
    }

    private CallbackResult decide(AfterSalesRequest request, boolean approved, Callback cb) {
        LocalDateTime now = LocalDateTime.now();
        User approver = cb.fromUserId() == null
                ? null
                : userRepository.findByTelegramUserId(cb.fromUserId()).orElse(null);
        String approverName = approver != null && StringUtils.hasText(approver.getFullName())
                ? approver.getFullName()
                : cb.fromName();

        AfterSalesRefund refund = request.getRefund();
        RequestStatus newStatus = approved ? RequestStatus.COMPLETED : RequestStatus.REFUND_REJECTED;

        String note = (approved ? "Quản lý " + approverName + " duyệt hoàn tiền " + money(refund.getAmount())
                : "Quản lý " + approverName + " từ chối hoàn tiền")
                + " qua Telegram";

        // Hồ sơ hoàn tiền
        refund.setStatus(approved ? RefundStatus.SUCCESS : RefundStatus.FAILED);
        refund.setApprovedBy(approver);
        refund.setApprovedAt(now);
        refund.setRecordedAt(now);
        refund.setApprovalNote(note);

        // Yêu cầu trả hàng
        RequestStatus oldStatus = request.getStatus();
        request.setStatus(newStatus);
        request.setRefundDecidedBy(approver);
        request.setRefundDecidedAt(now);
        request.setRefundDecisionNote(note);

        if (approved) {
            request.setCompletedAt(now);
        }

        saveHistory(request, oldStatus, newStatus, approver, note);
        requestRepository.save(request);

        User customer = request.getUser();

        return new CallbackResult(
                approved ? "Đã duyệt hoàn tiền" : "Đã từ chối hoàn tiền",
                buildMessage(request, submittedAt(request)) + decisionFooter(request),
                List.of(),
                new DecisionMail(
                        customer.getEmail(),
                        customer.getFullName(),
                        request.getRequestCode(),
                        approved,
                        refund.getAmount()
                )
        );
    }

    // ==================== NỘI DUNG TIN NHẮN ====================

    private String buildMessage(AfterSalesRequest request, LocalDateTime sentAt) {
        AfterSalesRefund refund = request.getRefund();
        User customer = request.getUser();
        String processedBy = refund.getProcessedBy() != null
                ? refund.getProcessedBy().getFullName()
                : "ADMIN";
        int quantity = request.getAcceptedQuantity() != null
                ? request.getAcceptedQuantity()
                : request.getQuantity();

        StringBuilder sb = new StringBuilder();

        // Cùng kiểu với các thông báo khác của bot: tiêu đề in đậm + dòng thời gian
        sb.append("<b>[8ThreadsTech] Yêu cầu duyệt hoàn tiền</b>\n");
        sb.append("Gửi lúc ").append(sentAt.format(TIME_FORMAT)).append("\n\n");

        line(sb, "Mã yêu cầu", esc(request.getRequestCode()));
        line(sb, "Đơn hàng", esc(request.getOrder().getOrderCode()));
        line(sb, "Khách hàng", esc(customer.getFullName())
                + " (" + esc(customer.getEmail()) + ")"
                + (StringUtils.hasText(customer.getPhone()) ? " · " + esc(customer.getPhone()) : ""));
        line(sb, "Sản phẩm", esc(request.getOrderItem().getProductName()) + " × " + quantity);

        if (StringUtils.hasText(request.getInspectionNote())) {
            line(sb, "Kết luận kiểm tra", esc(request.getInspectionNote()));
        }

        sb.append('\n');
        line(sb, "Số tiền hoàn", "<b>" + money(refund.getAmount()) + "</b>");

        if (refund.getDiscountAmount() != null
                && refund.getDiscountAmount().compareTo(BigDecimal.ZERO) > 0) {
            line(sb, "Cách tính", money(refund.getOriginalAmount())
                    + " − voucher " + money(refund.getDiscountAmount()));
        }

        line(sb, "Phương thức", methodLabel(refund.getMethod()));
        line(sb, "Ngân hàng", esc(refund.getBankName()));
        line(sb, "Số tài khoản", "<code>" + esc(refund.getBankAccountNumber()) + "</code>");
        line(sb, "Chủ tài khoản", esc(refund.getBankAccountName()));

        if (StringUtils.hasText(refund.getAdminNote())) {
            line(sb, "Ghi chú", esc(refund.getAdminNote()));
        }

        sb.append('\n');
        line(sb, "Người lập", esc(processedBy));

        // Bỏ xuống dòng cuối
        return sb.toString().stripTrailing();
    }

    /** Lần gần nhất ADMIN gửi duyệt (chuyển sang WAITING_REFUND_APPROVAL), để giữ đúng dòng "Gửi lúc". */
    private LocalDateTime submittedAt(AfterSalesRequest request) {
        List<AfterSalesStatusHistory> histories =
                historyRepository.findByRequest_IdOrderByCreatedAtAscIdAsc(request.getId());

        for (int i = histories.size() - 1; i >= 0; i--) {
            AfterSalesStatusHistory item = histories.get(i);

            if (RequestStatus.WAITING_REFUND_APPROVAL.name().equals(item.getNewStatus())
                    && item.getCreatedAt() != null) {
                return item.getCreatedAt();
            }
        }

        return LocalDateTime.now();
    }

    /** Một dòng "<b>Nhãn:</b> giá trị" (giá trị đã được escape). */
    private static void line(StringBuilder sb, String label, String value) {
        sb.append("<b>").append(label).append(":</b> ").append(value).append('\n');
    }

    private String decisionFooter(AfterSalesRequest request) {
        boolean approved = request.getStatus() == RequestStatus.COMPLETED;
        String time = request.getRefundDecidedAt() != null
                ? request.getRefundDecidedAt().format(TIME_FORMAT)
                : "";
        String who = request.getRefundDecidedBy() != null
                && StringUtils.hasText(request.getRefundDecidedBy().getFullName())
                ? request.getRefundDecidedBy().getFullName()
                : null;

        StringBuilder sb = new StringBuilder("\n\n");
        line(sb, "Kết quả", approved ? "✅ <b>ĐÃ DUYỆT HOÀN TIỀN</b>" : "❌ <b>TỪ CHỐI HOÀN TIỀN</b>");

        if (who != null) {
            line(sb, "Người quyết định", esc(who));
        }

        line(sb, "Thời gian", time);
        return sb.toString().stripTrailing();
    }

    public static String supersededText() {
        return "<b>[8ThreadsTech] Yêu cầu duyệt hoàn tiền</b>\n\n"
                + "<i>Thông tin hoàn tiền đã được ADMIN cập nhật. Vui lòng duyệt ở tin nhắn mới.</i>";
    }

    private List<InlineButton> decisionButtons(Long requestId) {
        return List.of(
                new InlineButton("✅ Chấp nhận", callback(ASK_APPROVE, requestId)),
                new InlineButton("❌ Từ chối", callback(ASK_REJECT, requestId))
        );
    }

    private String callback(String action, Long requestId) {
        return CALLBACK_PREFIX + action + ":" + requestId;
    }

    // ==================== TÍNH TIỀN ====================

    private record Amounts(
            int quantity,
            BigDecimal unitPrice,
            BigDecimal original,
            BigDecimal discount,
            BigDecimal max
    ) {
    }

    /** Giá x số lượng được chấp nhận, trừ phần voucher phân bổ theo tỉ lệ (giống đổi hàng). */
    private Amounts calculate(AfterSalesRequest request) {
        int quantity = request.getAcceptedQuantity() != null
                ? request.getAcceptedQuantity()
                : request.getQuantity();

        BigDecimal unitPrice = request.getOrderItem().getUnitPrice();
        BigDecimal original = unitPrice.multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal discount = BigDecimal.ZERO.setScale(2);
        Order order = request.getOrder();

        if (order.getSubtotalAmount() != null
                && order.getSubtotalAmount().compareTo(BigDecimal.ZERO) > 0
                && order.getDiscountAmount() != null) {
            discount = order.getDiscountAmount()
                    .multiply(original)
                    .divide(order.getSubtotalAmount(), 2, RoundingMode.HALF_UP);
        }

        BigDecimal max = original.subtract(discount).max(BigDecimal.ZERO);
        return new Amounts(quantity, unitPrice, original, discount, max);
    }

    // ==================== TIỆN ÍCH ====================

    public boolean isTelegramReady() {
        return telegramService.isConfigured() && StringUtils.hasText(approverChatId);
    }

    private boolean isAllowedApprover(Long userId) {
        if (userId == null) {
            return false;
        }

        Set<String> allowed = StringUtils.hasText(approverUserIds)
                ? Arrays.stream(approverUserIds.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet())
                : Set.of(approverChatId.trim());

        return allowed.contains(String.valueOf(userId));
    }

    private AfterSalesRequest getReturn(Long id) {
        return requestRepository.findById(id)
                .filter(r -> r.getType() == AfterSalesConstants.Type.RETURN)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.INVALID_REQUEST, "Không tìm thấy yêu cầu RETURN"));
    }

    private void saveHistory(
            AfterSalesRequest request,
            RequestStatus oldStatus,
            RequestStatus newStatus,
            User changedBy,
            String note
    ) {
        historyRepository.save(
                AfterSalesStatusHistory.builder()
                        .request(request)
                        .oldStatus(oldStatus.name())
                        .newStatus(newStatus.name())
                        .changedBy(changedBy)
                        .note(note)
                        .build()
        );
    }

    private RefundMethod parseMethod(String value) {
        if (!StringUtils.hasText(value)) {
            return RefundMethod.BANK_TRANSFER;
        }

        try {
            return RefundMethod.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Phương thức hoàn tiền không hợp lệ");
        }
    }

    private String newRefundCode() {
        return "RF" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(100, 1000);
    }

    static String methodLabel(RefundMethod method) {
        if (method == null) {
            return "";
        }

        return switch (method) {
            case BANK_TRANSFER -> "Chuyển khoản ngân hàng";
            case MOMO -> "Ví MoMo";
            case VNPAY -> "VNPAY";
        };
    }

    static String money(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        format.setMaximumFractionDigits(0);
        return format.format(amount == null ? BigDecimal.ZERO : amount) + " ₫";
    }

    /** Telegram parse_mode=HTML: phải escape &, <, > trong dữ liệu người dùng nhập. */
    private static String esc(String value) {
        if (value == null) {
            return "";
        }

        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
