package threads.tech.service.aftersales;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import threads.tech.common.constant.AfterSalesConstants.RequestStatus;
import threads.tech.common.constant.AfterSalesConstants.Type;
import threads.tech.dto.request.aftersales.AdminCompleteExchangeRequest;
import threads.tech.dto.request.aftersales.AdminCompleteReturnInspectionRequest;
import threads.tech.dto.request.aftersales.AdminInspectReturnRequest;
import threads.tech.dto.request.aftersales.AdminReceiveReturnRequest;
import threads.tech.dto.response.aftersales.AdminAfterSalesRequestResponse;
import threads.tech.dto.response.aftersales.AdminExchangePricePreviewResponse;
import threads.tech.entity.*;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.mapper.AfterSalesMapper;
import threads.tech.repository.*;
import threads.tech.service.EmailService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Xử lý yêu cầu hậu mãi phía ADMIN.
 *
 * Luồng chung của RETURN và EXCHANGE:
 *   PENDING -> APPROVED -> RECEIVED -> INSPECTING -> (bước riêng của từng loại)
 *
 *   RETURN  : INSPECTING -> WAITING_REFUND_INFO   (tiếp theo ở RefundApprovalService)
 *   EXCHANGE: INSPECTING -> WAITING_EXCHANGE -> COMPLETED
 *
 * Các bước giống nhau được viết MỘT lần trong phần "DÙNG CHUNG", hàm public
 * của từng loại chỉ gọi lại với Type tương ứng, nên controller không phải đổi.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminAfterSalesService {

    private final AfterSalesMapper afterSalesMapper;
    private final UserRepository userRepository;
    private final AfterSalesRequestRepository afterSalesRequestRepository;
    private final AfterSalesStatusHistoryRepository statusHistoryRepository;
    private final ProductVariantRepository productVariantRepository;
    private final AfterSalesExchangeRepository afterSalesExchangeRepository;
    private final EmailService emailService;

    // ==================== RETURN ====================

    @Transactional(readOnly = true)
    public List<AdminAfterSalesRequestResponse> getReturnRequests(String status) {
        return listRequests(Type.RETURN, status);
    }

    @Transactional(readOnly = true)
    public AdminAfterSalesRequestResponse getReturnDetail(Long id) {
        return getDetail(Type.RETURN, id);
    }

    @Transactional
    public AdminAfterSalesRequestResponse approveReturn(Long id, String adminEmail, String adminNote) {
        return approve(Type.RETURN, id, adminEmail, adminNote);
    }

    @Transactional
    public AdminAfterSalesRequestResponse rejectReturn(Long id, String adminEmail, String rejectReason) {
        return reject(Type.RETURN, id, adminEmail, rejectReason);
    }

    @Transactional
    public AdminAfterSalesRequestResponse receiveReturn(
            Long id, String adminEmail, AdminReceiveReturnRequest receiveRequest) {
        return receive(Type.RETURN, id, adminEmail, receiveRequest);
    }

    @Transactional
    public AdminAfterSalesRequestResponse inspectReturn(
            Long id, String adminEmail, AdminInspectReturnRequest inspectRequest) {
        return startInspection(Type.RETURN, id, adminEmail, inspectRequest);
    }

    // Hoàn tất kiểm tra RETURN -> chờ ADMIN nhập thông tin chuyển khoản (RefundApprovalService)
    @Transactional
    public AdminAfterSalesRequestResponse completeInspection(
            Long id, String adminEmail, @Valid AdminCompleteReturnInspectionRequest inspectRequest) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(Type.RETURN, id);

        requireStatus(request, RequestStatus.INSPECTING, "hoàn tất kiểm tra");
        int acceptedQuantity = validateInspectionResult(request, inspectRequest);
        String note = inspectRequest.getInspectionNote().trim();

        markInspected(request, admin, acceptedQuantity, note);
        changeStatus(request, RequestStatus.WAITING_REFUND_INFO, admin, note);

        return save(request);
    }

    // ==================== EXCHANGE ====================

    @Transactional(readOnly = true)
    public List<AdminAfterSalesRequestResponse> getExchangeRequests(String status) {
        return listRequests(Type.EXCHANGE, status);
    }

    @Transactional(readOnly = true)
    public AdminAfterSalesRequestResponse getExchangeDetail(Long id) {
        return getDetail(Type.EXCHANGE, id);
    }

    @Transactional
    public AdminAfterSalesRequestResponse approveExchange(Long id, String adminEmail, String adminNote) {
        return approve(Type.EXCHANGE, id, adminEmail, adminNote);
    }

    @Transactional
    public AdminAfterSalesRequestResponse rejectExchange(Long id, String adminEmail, String rejectReason) {
        return reject(Type.EXCHANGE, id, adminEmail, rejectReason);
    }

    @Transactional
    public AdminAfterSalesRequestResponse receiveExchange(
            Long id, String adminEmail, AdminReceiveReturnRequest receiveRequest) {
        return receive(Type.EXCHANGE, id, adminEmail, receiveRequest);
    }

    @Transactional
    public AdminAfterSalesRequestResponse inspectExchange(
            Long id, String adminEmail, AdminInspectReturnRequest inspectRequest) {
        return startInspection(Type.EXCHANGE, id, adminEmail, inspectRequest);
    }

    // Xem trước tiền chênh lệch: không lưu dữ liệu, không trừ kho
    @Transactional(readOnly = true)
    public AdminExchangePricePreviewResponse previewExchangePrice(
            Long id, Integer acceptedQuantity, Long targetVariantId) {
        AfterSalesRequest request = findRequest(Type.EXCHANGE, id);

        requireStatus(request, RequestStatus.INSPECTING, "xem trước giá");
        validateAcceptedQuantity(request, acceptedQuantity);

        if (targetVariantId == null) {
            throw error("Vui lòng chọn variant muốn đổi");
        }
        ProductVariant targetVariant = productVariantRepository.findById(targetVariantId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.ITEM_UNAVAILABLE, "Không tìm thấy sản phẩm/phiên bản muốn đổi"));
        requireSellable(targetVariant);

        return calculateExchangePrice(request, acceptedQuantity, targetVariant, BigDecimal.ZERO);
    }

    // Hoàn tất kiểm tra EXCHANGE: chốt sản phẩm mới + tiền chênh lệch -> WAITING_EXCHANGE
    @Transactional
    public AdminAfterSalesRequestResponse completeExchangeInspection(
            Long id, String adminEmail, @Valid AdminCompleteReturnInspectionRequest inspectRequest) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(Type.EXCHANGE, id);

        requireStatus(request, RequestStatus.INSPECTING, "hoàn tất kiểm tra");
        int acceptedQuantity = validateInspectionResult(request, inspectRequest);

        if (inspectRequest.getTargetVariantId() == null) {
            throw error("Vui lòng chọn phiên bản sản phẩm muốn đổi");
        }
        // Khóa variant để giá/trạng thái không đổi giữa chừng
        ProductVariant targetVariant = productVariantRepository
                .findByIdForUpdate(inspectRequest.getTargetVariantId())
                .orElseThrow(() -> error("Không tìm thấy phiên bản sản phẩm đổi"));
        requireSellable(targetVariant);

        // Tạm thời miễn phí vận chuyển
        BigDecimal shippingFee = BigDecimal.ZERO;
        AdminExchangePricePreviewResponse price =
                calculateExchangePrice(request, acceptedQuantity, targetVariant, shippingFee);
        boolean mustPay = price.getPriceDifference().compareTo(BigDecimal.ZERO) > 0;

        afterSalesExchangeRepository.save(AfterSalesExchange.builder()
                .request(request)
                .targetVariant(targetVariant)
                .shippingFee(shippingFee)
                .oldProductAmount(price.getOldProductAmount())
                .oldVoucherDiscount(price.getOldVoucherDiscount())
                .oldNetAmount(price.getOldNetAmount())
                .newProductAmount(price.getNewProductAmount())
                .priceDifference(price.getPriceDifference())
                .paymentStatus(mustPay ? "PENDING" : "NOT_REQUIRED")
                .build());

        String note = inspectRequest.getInspectionNote().trim();
        markInspected(request, admin, acceptedQuantity, note);
        changeStatus(request, RequestStatus.WAITING_EXCHANGE, admin, note);

        return save(request);
    }

    // ADMIN xác nhận khách đã chuyển tiền chênh lệch (qua Zalo)
    @Transactional
    public AdminAfterSalesRequestResponse confirmExchangePayment(Long id, String adminEmail) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(Type.EXCHANGE, id);

        requireStatus(request, RequestStatus.WAITING_EXCHANGE, "xác nhận thanh toán");

        AfterSalesExchange exchange = request.getExchange();
        if (exchange == null || exchange.getPriceDifference() == null) {
            throw error("Không tìm thấy thông tin thanh toán đổi hàng");
        }
        if (exchange.getPriceDifference().compareTo(BigDecimal.ZERO) <= 0) {
            throw error("Yêu cầu này không cần thanh toán thêm");
        }
        if ("PAID".equals(exchange.getPaymentStatus())) {
            throw error("Khoản chênh lệch đã được xác nhận thanh toán");
        }

        exchange.setPaymentStatus("PAID");
        exchange.setPaymentConfirmedAt(LocalDateTime.now());

        // Trạng thái yêu cầu không đổi, chỉ ghi lịch sử
        saveHistory(request, request.getStatus(), request.getStatus(), admin,
                "ADMIN xác nhận khách đã thanh toán tiền chênh lệch qua Zalo");

        return save(request);
    }

    // Hoàn tất đổi hàng: trừ kho sản phẩm mới, lưu mã vận đơn -> COMPLETED
    @Transactional
    public AdminAfterSalesRequestResponse completeExchange(
            Long id, String adminEmail, @Valid AdminCompleteExchangeRequest completeRequest) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(Type.EXCHANGE, id);

        requireStatus(request, RequestStatus.WAITING_EXCHANGE, "hoàn tất đổi hàng");

        if (completeRequest == null || !StringUtils.hasText(completeRequest.getOutboundTrackingCode())) {
            throw error("Vui lòng nhập mã vận đơn giao sản phẩm mới");
        }
        String trackingCode = completeRequest.getOutboundTrackingCode().trim();

        AfterSalesExchange exchange = request.getExchange();
        if (exchange == null || exchange.getTargetVariant() == null) {
            throw error("Không tìm thấy thông tin sản phẩm đổi");
        }

        Integer quantity = request.getAcceptedQuantity();
        if (quantity == null || quantity <= 0) {
            throw error("Số lượng sản phẩm đổi không hợp lệ");
        }

        // Phải trả thêm thì phải PAID; không phải trả thì phải NOT_REQUIRED
        BigDecimal difference = exchange.getPriceDifference();
        if (difference == null) {
            throw error("Chưa có thông tin tiền chênh lệch");
        }
        boolean mustPay = difference.compareTo(BigDecimal.ZERO) > 0;
        if (mustPay && !"PAID".equals(exchange.getPaymentStatus())) {
            throw error("Khách hàng chưa thanh toán tiền chênh lệch");
        }
        if (!mustPay && !"NOT_REQUIRED".equals(exchange.getPaymentStatus())) {
            throw error("Trạng thái thanh toán không hợp lệ");
        }

        // Khóa variant để hai giao dịch không cùng xuất kho
        ProductVariant targetVariant = productVariantRepository
                .findByIdForUpdate(exchange.getTargetVariant().getId())
                .orElseThrow(() -> error("Không tìm thấy phiên bản sản phẩm đổi"));

        if (!"ACTIVE".equalsIgnoreCase(targetVariant.getStatus())) {
            throw error("Sản phẩm đổi hiện không còn kinh doanh");
        }
        if (targetVariant.getStockQuantity() == null || targetVariant.getStockQuantity() < quantity) {
            throw error("Sản phẩm đổi không đủ số lượng tồn kho");
        }

        targetVariant.setStockQuantity(targetVariant.getStockQuantity() - quantity);
        productVariantRepository.save(targetVariant);

        exchange.setOutboundTrackingCode(trackingCode);
        request.setCompletedAt(LocalDateTime.now());
        changeStatus(request, RequestStatus.COMPLETED, admin,
                "ADMIN hoàn tất đổi hàng. Mã vận đơn: " + trackingCode);

        return save(request);
    }

    // ==================== DÙNG CHUNG CHO RETURN VÀ EXCHANGE ====================

    // Danh sách theo loại, lọc thêm theo trạng thái nếu có
    private List<AdminAfterSalesRequestResponse> listRequests(Type type, String status) {
        List<AfterSalesRequest> requests = StringUtils.hasText(status)
                ? afterSalesRequestRepository.findByTypeAndStatusOrderByCreatedAtDesc(type, parseStatus(status))
                : afterSalesRequestRepository.findByTypeOrderByCreatedAtDesc(type);

        return requests.stream().map(afterSalesMapper::toAdminResponse).toList();
    }

    private AdminAfterSalesRequestResponse getDetail(Type type, Long id) {
        return afterSalesMapper.toAdminResponse(findRequest(type, id));
    }

    // PENDING -> APPROVED, gửi email cho khách
    private AdminAfterSalesRequestResponse approve(Type type, Long id, String adminEmail, String adminNote) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(type, id);

        requireStatus(request, RequestStatus.PENDING, "duyệt");

        request.setApprovedBy(admin);
        request.setApprovedAt(LocalDateTime.now());
        if (StringUtils.hasText(adminNote)) {
            request.setAdminNote(adminNote.trim());
        }

        changeStatus(request, RequestStatus.APPROVED, admin,
                StringUtils.hasText(adminNote) ? adminNote.trim() : "ADMIN chấp nhận yêu cầu " + type);

        AfterSalesRequest saved = afterSalesRequestRepository.save(request);
        sendAfterSalesEmailAfterCommit(saved, true);
        return afterSalesMapper.toAdminResponse(saved);
    }

    // PENDING -> REJECTED (bắt buộc có lý do), gửi email cho khách
    private AdminAfterSalesRequestResponse reject(Type type, Long id, String adminEmail, String rejectReason) {
        if (!StringUtils.hasText(rejectReason)) {
            throw error("Vui lòng nhập lý do từ chối");
        }
        String reason = rejectReason.trim();

        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(type, id);

        requireStatus(request, RequestStatus.PENDING, "từ chối");

        request.setRejectReason(reason);
        changeStatus(request, RequestStatus.REJECTED, admin,
                "ADMIN từ chối yêu cầu " + type + ": " + reason);

        AfterSalesRequest saved = afterSalesRequestRepository.save(request);
        sendAfterSalesEmailAfterCommit(saved, false);
        return afterSalesMapper.toAdminResponse(saved);
    }

    // APPROVED -> RECEIVED: đã nhận hàng khách gửi về
    private AdminAfterSalesRequestResponse receive(
            Type type, Long id, String adminEmail, AdminReceiveReturnRequest body) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(type, id);

        requireStatus(request, RequestStatus.APPROVED, "xác nhận nhận hàng");

        request.setReceivedBy(admin);
        request.setReceivedAt(LocalDateTime.now());

        String trackingCode = body != null ? body.getReturnTrackingCode() : null;
        if (StringUtils.hasText(trackingCode)) {
            request.setReturnTrackingCode(trackingCode.trim());
        }

        String note = body != null ? body.getAdminNote() : null;
        if (StringUtils.hasText(note)) {
            appendAdminNote(request, "Tiếp nhận " + itemLabel(type) + ": " + note.trim());
        }

        changeStatus(request, RequestStatus.RECEIVED, admin,
                StringUtils.hasText(note) ? note.trim() : "ADMIN xác nhận đã nhận " + itemLabel(type));

        return save(request);
    }

    // RECEIVED -> INSPECTING: bắt đầu kiểm tra hàng
    private AdminAfterSalesRequestResponse startInspection(
            Type type, Long id, String adminEmail, AdminInspectReturnRequest body) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getRequestForUpdate(type, id);

        requireStatus(request, RequestStatus.RECEIVED, "kiểm tra");

        request.setInspectedBy(admin);
        request.setInspectedAt(LocalDateTime.now());

        String note = body != null ? body.getInspectionNote() : null;
        if (StringUtils.hasText(note)) {
            request.setInspectionNote(note.trim());
        }

        changeStatus(request, RequestStatus.INSPECTING, admin,
                StringUtils.hasText(note) ? note.trim() : "ADMIN bắt đầu kiểm tra " + itemLabel(type));

        return save(request);
    }

    // Ghi kết quả kiểm tra (dùng cho cả RETURN và EXCHANGE)
    private void markInspected(AfterSalesRequest request, User admin, int acceptedQuantity, String note) {
        request.setAcceptedQuantity(acceptedQuantity);
        request.setInspectedBy(admin);
        request.setInspectedAt(LocalDateTime.now());
        request.setInspectionNote(note);
    }

    // ==================== TÍNH TIỀN ĐỔI HÀNG ====================

    /**
     * Chênh lệch = giá mới - (giá cũ - phần voucher phân bổ cho món cũ), không âm.
     * Dùng chung cho xem trước và hoàn tất kiểm tra để hai nơi luôn ra cùng một số.
     */
    private AdminExchangePricePreviewResponse calculateExchangePrice(
            AfterSalesRequest request, Integer quantity, ProductVariant targetVariant, BigDecimal shippingFee) {
        BigDecimal qty = BigDecimal.valueOf(quantity);

        BigDecimal oldUnitPrice = request.getOrderItem().getUnitPrice();
        BigDecimal oldProductAmount = oldUnitPrice.multiply(qty);

        // Voucher của đơn chia theo tỷ lệ giá trị món này trên tạm tính
        BigDecimal oldVoucherDiscount = BigDecimal.ZERO;
        Order order = request.getOrder();
        if (order.getSubtotalAmount() != null
                && order.getSubtotalAmount().compareTo(BigDecimal.ZERO) > 0
                && order.getDiscountAmount() != null) {
            oldVoucherDiscount = order.getDiscountAmount()
                    .multiply(oldProductAmount)
                    .divide(order.getSubtotalAmount(), 2, RoundingMode.HALF_UP);
        }
        BigDecimal oldNetAmount = oldProductAmount.subtract(oldVoucherDiscount);

        BigDecimal newUnitPrice = targetVariant.getPrice();
        BigDecimal newProductAmount = newUnitPrice.multiply(qty);

        BigDecimal priceDifference = newProductAmount.subtract(oldNetAmount)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        return AdminExchangePricePreviewResponse.builder()
                .targetVariantId(targetVariant.getId())
                .targetVariantName(targetVariant.getName())
                .targetVariantSku(targetVariant.getSku())
                .acceptedQuantity(quantity)
                .oldUnitPrice(oldUnitPrice)
                .oldProductAmount(oldProductAmount)
                .oldVoucherDiscount(oldVoucherDiscount)
                .oldNetAmount(oldNetAmount)
                .newUnitPrice(newUnitPrice)
                .newProductAmount(newProductAmount)
                .priceDifference(priceDifference)
                .shippingFee(shippingFee)
                .availableStock(targetVariant.getStockQuantity())
                .targetVariantStatus(targetVariant.getStatus())
                .build();
    }

    // Variant đổi sang phải đang bán và có giá
    private void requireSellable(ProductVariant variant) {
        if (!"ACTIVE".equalsIgnoreCase(variant.getStatus())) {
            throw error("Variant đổi hàng hiện không hoạt động");
        }
        if (variant.getPrice() == null) {
            throw error("Phiên bản sản phẩm đổi chưa có giá");
        }
    }

    // ==================== KIỂM TRA DỮ LIỆU ====================

    // Kết quả kiểm tra phải có kết luận và số lượng hợp lệ; trả về số lượng chấp nhận
    private int validateInspectionResult(AfterSalesRequest request,
                                         AdminCompleteReturnInspectionRequest body) {
        if (body == null || !StringUtils.hasText(body.getInspectionNote())) {
            throw error("Vui lòng nhập kết luận kiểm tra sản phẩm");
        }
        validateAcceptedQuantity(request, body.getAcceptedQuantity());
        return body.getAcceptedQuantity();
    }

    /**
     * 1 <= số lượng chấp nhận <= số lượng khách yêu cầu, và tổng số lượng
     * RETURN + EXCHANGE (còn hiệu lực) của cùng món hàng không vượt số đã mua.
     */
    private void validateAcceptedQuantity(AfterSalesRequest request, Integer acceptedQuantity) {
        if (acceptedQuantity == null || acceptedQuantity <= 0 || acceptedQuantity > request.getQuantity()) {
            throw error("Số lượng được chấp nhận phải lớn hơn 0 và không vượt quá số lượng yêu cầu");
        }

        int usedByOthers = afterSalesRequestRepository.findByOrderItem_Id(request.getOrderItem().getId())
                .stream()
                .filter(other -> !other.getId().equals(request.getId()))
                .filter(other -> other.getType() == Type.RETURN || other.getType() == Type.EXCHANGE)
                .filter(other -> other.getStatus() != RequestStatus.REJECTED
                        && other.getStatus() != RequestStatus.CANCELLED)
                .mapToInt(other -> other.getAcceptedQuantity() != null
                        ? other.getAcceptedQuantity()
                        : other.getQuantity())
                .sum();

        if (usedByOthers + acceptedQuantity > request.getOrderItem().getQuantity()) {
            throw error("Tổng số lượng RETURN và EXCHANGE vượt quá số lượng đã mua");
        }
    }

    // Đúng trạng thái mới cho thao tác, ví dụ: "Chỉ được kiểm tra khi yêu cầu ở trạng thái RECEIVED"
    private void requireStatus(AfterSalesRequest request, RequestStatus expected, String action) {
        if (request.getStatus() != expected) {
            throw error("Chỉ được " + action + " khi yêu cầu ở trạng thái " + expected
                    + " (hiện tại: " + request.getStatus() + ")");
        }
    }

    private RequestStatus parseStatus(String status) {
        try {
            return RequestStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw error("Trạng thái yêu cầu không hợp lệ");
        }
    }

    // ==================== TIỆN ÍCH ====================

    private User getAdminUser(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy ADMIN"));
    }

    // Đọc thường (không khóa), dùng cho xem danh sách / chi tiết / xem trước giá
    private AfterSalesRequest findRequest(Type type, Long id) {
        return afterSalesRequestRepository.findById(id)
                .filter(item -> item.getType() == type)
                .orElseThrow(() -> error("Không tìm thấy yêu cầu " + type));
    }

    // Đọc có khóa (SELECT ... FOR UPDATE) để hai ADMIN không xử lý cùng lúc
    private AfterSalesRequest getRequestForUpdate(Type type, Long id) {
        return afterSalesRequestRepository.findByIdAndTypeForUpdate(id, type)
                .orElseThrow(() -> error("Không tìm thấy yêu cầu " + type));
    }

    // Đổi trạng thái + ghi một dòng lịch sử (khách xem được ở trang tiến độ)
    private void changeStatus(AfterSalesRequest request, RequestStatus newStatus, User admin, String note) {
        RequestStatus oldStatus = request.getStatus();
        request.setStatus(newStatus);
        saveHistory(request, oldStatus, newStatus, admin, note);
    }

    private void saveHistory(AfterSalesRequest request, RequestStatus oldStatus,
                             RequestStatus newStatus, User admin, String note) {
        statusHistoryRepository.save(AfterSalesStatusHistory.builder()
                .request(request)
                .oldStatus(oldStatus.name())
                .newStatus(newStatus.name())
                .changedBy(admin)
                .note(note)
                .build());
    }

    private AdminAfterSalesRequestResponse save(AfterSalesRequest request) {
        return afterSalesMapper.toAdminResponse(afterSalesRequestRepository.save(request));
    }

    // Nối thêm ghi chú, không ghi đè ghi chú cũ
    private void appendAdminNote(AfterSalesRequest request, String newNote) {
        String current = request.getAdminNote();
        request.setAdminNote(StringUtils.hasText(current) ? current + "\n" + newNote : newNote);
    }

    // "hàng hoàn trả" / "sản phẩm đổi" cho câu ghi chú
    private String itemLabel(Type type) {
        return type == Type.EXCHANGE ? "sản phẩm đổi" : "hàng hoàn trả";
    }

    private BusinessException error(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }

    // Gửi email SAU khi DB commit: email lỗi cũng không làm hỏng thao tác của ADMIN
    private void sendAfterSalesEmailAfterCommit(AfterSalesRequest request, boolean approved) {
        String email = request.getUser().getEmail();
        String requestCode = request.getRequestCode();
        String requestType = request.getType().name();
        String rejectReason = request.getRejectReason();

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    if (approved) {
                        emailService.sendAfterSalesApproved(email, requestCode, requestType);
                    } else {
                        emailService.sendAfterSalesRejected(email, requestCode, requestType, rejectReason);
                    }
                } catch (Exception ex) {
                    log.error("Không thể gửi email hậu mãi cho request {}", requestCode, ex);
                }
            }
        });
    }
}
