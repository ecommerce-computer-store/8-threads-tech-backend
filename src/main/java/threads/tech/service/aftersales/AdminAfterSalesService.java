
package threads.tech.service.aftersales;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.dto.request.aftersales.AdminCompleteExchangeRequest;
import threads.tech.dto.request.aftersales.AdminCompleteReturnInspectionRequest;
import threads.tech.dto.request.aftersales.AdminInspectReturnRequest;
import threads.tech.dto.request.aftersales.AdminReceiveReturnRequest;
import threads.tech.dto.response.aftersales.AdminAfterSalesRequestResponse;
import threads.tech.dto.response.aftersales.AdminExchangePricePreviewResponse;
import threads.tech.entity.*;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.*;
import threads.tech.service.EmailService;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminAfterSalesService {

    private final UserRepository userRepository;
    private final AfterSalesRequestRepository afterSalesRequestRepository;
    private final AfterSalesStatusHistoryRepository statusHistoryRepository;
    private final ProductVariantRepository productVariantRepository;
    private final AfterSalesExchangeRepository afterSalesExchangeRepository;

    private final EmailService emailService;

    // ==================== RETURN ====================

    // 1. Danh sách yêu cầu RETURN
    @Transactional(readOnly = true)
    public List<AdminAfterSalesRequestResponse> getReturnRequests(
            String status
    ) {
        List<AfterSalesRequest> requests;

        if (!StringUtils.hasText(status)) {
            requests = afterSalesRequestRepository
                    .findByTypeOrderByCreatedAtDesc(
                            AfterSalesConstants.Type.RETURN
                    );
        } else {
            AfterSalesConstants.RequestStatus requestStatus;

            try {
                requestStatus =
                        AfterSalesConstants.RequestStatus.valueOf(
                                status.trim().toUpperCase()
                        );
            } catch (IllegalArgumentException ex) {
                throw new BusinessException(
                        ErrorCode.INVALID_REQUEST,
                        "Trạng thái yêu cầu không hợp lệ"
                );
            }

            requests = afterSalesRequestRepository
                    .findByTypeAndStatusOrderByCreatedAtDesc(
                            AfterSalesConstants.Type.RETURN,
                            requestStatus
                    );
        }

        return requests.stream()
                .map(this::mapToResponse)
                .toList();
    }

    // 2. Chi tiết yêu cầu RETURN
    @Transactional(readOnly = true)
    public AdminAfterSalesRequestResponse getReturnDetail(Long id) {
        AfterSalesRequest request = afterSalesRequestRepository
                .findById(id)
                .filter(item ->
                        item.getType() == AfterSalesConstants.Type.RETURN
                )
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy yêu cầu RETURN"
                        )
                );

        return mapToResponse(request);
    }

    // 3. ADMIN chấp nhận RETURN
    @Transactional
    public AdminAfterSalesRequestResponse approveReturn(
            Long id,
            String adminEmail,
            String adminNote
    ) {
        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getRequestForUpdate(id);

        validatePending(request);

        AfterSalesConstants.RequestStatus oldStatus =
                request.getStatus();

        request.setStatus(
                AfterSalesConstants.RequestStatus.APPROVED
        );

        request.setApprovedBy(admin);
        request.setApprovedAt(LocalDateTime.now());

        if (StringUtils.hasText(adminNote)) {
            request.setAdminNote(adminNote.trim());
        }

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.APPROVED.name(),
                admin,
                StringUtils.hasText(adminNote)
                        ? adminNote.trim()
                        : "ADMIN chấp nhận yêu cầu RETURN"
        );

        AfterSalesRequest saved =
                afterSalesRequestRepository.save(request);

        sendAfterSalesEmailAfterCommit(saved, true);

        return mapToResponse(saved);
    }

    // 4. ADMIN từ chối RETURN
    @Transactional
    public AdminAfterSalesRequestResponse rejectReturn(
            Long id,
            String adminEmail,
            String rejectReason
    ) {
        if (!StringUtils.hasText(rejectReason)) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng nhập lý do từ chối"
            );
        }

        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getRequestForUpdate(id);

        validatePending(request);

        AfterSalesConstants.RequestStatus oldStatus =
                request.getStatus();

        request.setStatus(
                AfterSalesConstants.RequestStatus.REJECTED
        );

        request.setRejectReason(rejectReason.trim());

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.REJECTED.name(),
                admin,
                "ADMIN từ chối yêu cầu RETURN: " + rejectReason.trim()
        );

        AfterSalesRequest saved =
                afterSalesRequestRepository.save(request);

        sendAfterSalesEmailAfterCommit(saved, false);

        return mapToResponse(saved);
    }

    // ==================== COMMON ====================

    // Lấy ADMIN
    private User getAdminUser(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Không tìm thấy ADMIN"
                        )
                );
    }

    // Khóa yêu cầu RETURN để tránh hai ADMIN xử lý cùng lúc
    private AfterSalesRequest getRequestForUpdate(Long id) {
        return afterSalesRequestRepository
                .findByIdAndTypeForUpdate(
                        id,
                        AfterSalesConstants.Type.RETURN
                )
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy yêu cầu RETURN"
                        )
                );
    }

    // Khóa yêu cầu EXCHANGE để tránh hai ADMIN xử lý cùng lúc
    private AfterSalesRequest getExchangeRequestForUpdate(Long id) {
        return afterSalesRequestRepository
                .findByIdAndTypeForUpdate(
                        id,
                        AfterSalesConstants.Type.EXCHANGE
                )
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy yêu cầu EXCHANGE"
                        )
                );
    }

    // Chỉ cho phép xử lý yêu cầu PENDING
    private void validatePending(AfterSalesRequest request) {
        if (request.getStatus()
                != AfterSalesConstants.RequestStatus.PENDING) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Yêu cầu RETURN đã được xử lý, không thể thao tác lại"
            );
        }
    }

    // Lưu lịch sử
    private void saveHistory(
            AfterSalesRequest request,
            String oldStatus,
            String newStatus,
            User admin,
            String note
    ) {
        statusHistoryRepository.save(
                AfterSalesStatusHistory.builder()
                        .request(request)
                        .oldStatus(oldStatus)
                        .newStatus(newStatus)
                        .changedBy(admin)
                        .note(note)
                        .build()
        );
    }

    // ==================== EXCHANGE ====================

    // 1. Danh sách yêu cầu EXCHANGE
    @Transactional(readOnly = true)
    public List<AdminAfterSalesRequestResponse> getExchangeRequests(
            String status
    ) {
        List<AfterSalesRequest> requests;

        if (!StringUtils.hasText(status)) {
            requests = afterSalesRequestRepository
                    .findByTypeOrderByCreatedAtDesc(
                            AfterSalesConstants.Type.EXCHANGE
                    );
        } else {
            AfterSalesConstants.RequestStatus requestStatus;

            try {
                requestStatus = AfterSalesConstants.RequestStatus.valueOf(
                        status.trim().toUpperCase()
                );
            } catch (IllegalArgumentException ex) {
                throw new BusinessException(
                        ErrorCode.INVALID_REQUEST,
                        "Trạng thái yêu cầu không hợp lệ"
                );
            }

            requests = afterSalesRequestRepository
                    .findByTypeAndStatusOrderByCreatedAtDesc(
                            AfterSalesConstants.Type.EXCHANGE,
                            requestStatus
                    );
        }

        return requests.stream()
                .map(this::mapToResponse)
                .toList();
    }

    // 2. Chi tiết yêu cầu EXCHANGE
    @Transactional(readOnly = true)
    public AdminAfterSalesRequestResponse getExchangeDetail(Long id) {
        AfterSalesRequest request = afterSalesRequestRepository
                .findById(id)
                .filter(item ->
                        item.getType() == AfterSalesConstants.Type.EXCHANGE
                )
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy yêu cầu EXCHANGE"
                        )
                );

        return mapToResponse(request);
    }

    // 3. ADMIN duyệt EXCHANGE
    @Transactional
    public AdminAfterSalesRequestResponse approveExchange(
            Long id,
            String adminEmail,
            String adminNote
    ) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getExchangeRequestForUpdate(id);

        if (request.getStatus() != AfterSalesConstants.RequestStatus.PENDING) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Yêu cầu EXCHANGE không ở trạng thái PENDING"
            );
        }

        AfterSalesConstants.RequestStatus oldStatus = request.getStatus();

        request.setStatus(AfterSalesConstants.RequestStatus.APPROVED);
        request.setApprovedBy(admin);
        request.setApprovedAt(LocalDateTime.now());

        if (StringUtils.hasText(adminNote)) {
            request.setAdminNote(adminNote.trim());
        }

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.APPROVED.name(),
                admin,
                StringUtils.hasText(adminNote)
                        ? adminNote.trim()
                        : "ADMIN chấp nhận yêu cầu EXCHANGE"
        );

        AfterSalesRequest saved =
                afterSalesRequestRepository.save(request);

        sendAfterSalesEmailAfterCommit(saved, true);

        return mapToResponse(saved);
    }

    // 4. ADMIN từ chối EXCHANGE
    @Transactional
    public AdminAfterSalesRequestResponse rejectExchange(
            Long id,
            String adminEmail,
            String rejectReason
    ) {
        if (!StringUtils.hasText(rejectReason)) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng nhập lý do từ chối"
            );
        }

        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getExchangeRequestForUpdate(id);

        if (request.getStatus() != AfterSalesConstants.RequestStatus.PENDING) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Yêu cầu EXCHANGE không ở trạng thái PENDING"
            );
        }

        AfterSalesConstants.RequestStatus oldStatus = request.getStatus();

        request.setStatus(AfterSalesConstants.RequestStatus.REJECTED);
        request.setRejectReason(rejectReason.trim());

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.REJECTED.name(),
                admin,
                "ADMIN từ chối yêu cầu EXCHANGE: " + rejectReason.trim()
        );

        AfterSalesRequest saved =
                afterSalesRequestRepository.save(request);

        sendAfterSalesEmailAfterCommit(saved, false);

        return mapToResponse(saved);
    }

    // 5. ADMIN xác nhận đã nhận sản phẩm khách gửi về
    @Transactional
    public AdminAfterSalesRequestResponse receiveExchange(
            Long id,
            String adminEmail,
            AdminReceiveReturnRequest receiveRequest
    ) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getExchangeRequestForUpdate(id);

        if (request.getStatus() != AfterSalesConstants.RequestStatus.APPROVED) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được xác nhận nhận hàng khi yêu cầu ở trạng thái APPROVED"
            );
        }

        AfterSalesConstants.RequestStatus oldStatus = request.getStatus();

        request.setReceivedBy(admin);
        request.setReceivedAt(LocalDateTime.now());

        if (receiveRequest != null
                && StringUtils.hasText(receiveRequest.getReturnTrackingCode())) {
            request.setReturnTrackingCode(
                    receiveRequest.getReturnTrackingCode().trim()
            );
        }

        if (receiveRequest != null
                && StringUtils.hasText(receiveRequest.getAdminNote())) {
            String newNote = "Tiếp nhận hàng đổi: "
                    + receiveRequest.getAdminNote().trim();

            String currentNote = request.getAdminNote();

            request.setAdminNote(
                    StringUtils.hasText(currentNote)
                            ? currentNote + "\n" + newNote
                            : newNote
            );
        }

        request.setStatus(AfterSalesConstants.RequestStatus.RECEIVED);

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.RECEIVED.name(),
                admin,
                receiveRequest != null
                        && StringUtils.hasText(receiveRequest.getAdminNote())
                        ? receiveRequest.getAdminNote().trim()
                        : "ADMIN xác nhận đã nhận sản phẩm đổi"
        );

        return mapToResponse(afterSalesRequestRepository.save(request));
    }

    // 6. ADMIN bắt đầu kiểm tra sản phẩm EXCHANGE
    @Transactional
    public AdminAfterSalesRequestResponse inspectExchange(
            Long id,
            String adminEmail,
            AdminInspectReturnRequest inspectRequest
    ) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getExchangeRequestForUpdate(id);

        if (request.getStatus() != AfterSalesConstants.RequestStatus.RECEIVED) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được kiểm tra khi yêu cầu ở trạng thái RECEIVED"
            );
        }

        AfterSalesConstants.RequestStatus oldStatus = request.getStatus();

        request.setStatus(AfterSalesConstants.RequestStatus.INSPECTING);
        request.setInspectedBy(admin);
        request.setInspectedAt(LocalDateTime.now());

        if (inspectRequest != null
                && StringUtils.hasText(inspectRequest.getInspectionNote())) {
            request.setInspectionNote(inspectRequest.getInspectionNote().trim());
        }

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.INSPECTING.name(),
                admin,
                inspectRequest != null
                        && StringUtils.hasText(inspectRequest.getInspectionNote())
                        ? inspectRequest.getInspectionNote().trim()
                        : "ADMIN bắt đầu kiểm tra sản phẩm đổi"
        );

        return mapToResponse(afterSalesRequestRepository.save(request));
    }

    // 7. ADMIN hoàn tất kiểm tra và tính tiền chênh lệch
    @Transactional
    public AdminAfterSalesRequestResponse completeExchangeInspection(
            Long id,
            String adminEmail,
            @Valid AdminCompleteReturnInspectionRequest inspectRequest
    ) {
        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getExchangeRequestForUpdate(id);

        if (request.getStatus() != AfterSalesConstants.RequestStatus.INSPECTING) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được hoàn tất kiểm tra khi yêu cầu ở trạng thái INSPECTING"
            );
        }

        if (inspectRequest == null
                || !StringUtils.hasText(inspectRequest.getInspectionNote())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng nhập kết luận kiểm tra sản phẩm"
            );
        }

        Integer acceptedQuantity = inspectRequest.getAcceptedQuantity();

        if (acceptedQuantity == null
                || acceptedQuantity <= 0
                || acceptedQuantity > request.getQuantity()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số lượng được chấp nhận phải lớn hơn 0 và không vượt quá số lượng yêu cầu"
            );
        }

        // Kiểm tra tổng số lượng RETURN + EXCHANGE đã sử dụng
        validateAcceptedAfterSalesQuantity(request, acceptedQuantity);

        // ADMIN bắt buộc phải chọn variant muốn đổi
        if (inspectRequest.getTargetVariantId() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng chọn phiên bản sản phẩm muốn đổi"
            );
        }

        // Tìm và khóa variant
        ProductVariant targetVariant = productVariantRepository
                .findByIdForUpdate(inspectRequest.getTargetVariantId())
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy phiên bản sản phẩm đổi"
                        )
                );

        if (!"ACTIVE".equalsIgnoreCase(targetVariant.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Variant đổi hàng hiện không hoạt động"
            );
        }

        if (targetVariant.getPrice() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Phiên bản sản phẩm đổi chưa có giá"
            );
        }

        // Tạm thời miễn phí vận chuyển.
        // Cần thay bằng chính sách phí vận chuyển thực tế nếu có.
        BigDecimal shippingFee = BigDecimal.ZERO;

        // Tính tiền chênh lệch
        AdminExchangePricePreviewResponse preview = calculateExchangePrice(
                request,
                acceptedQuantity,
                targetVariant,
                shippingFee
        );

        BigDecimal priceDifference = preview.getPriceDifference();

        // Tạo thông tin EXCHANGE vì CUSTOMER chưa tạo entity này
        AfterSalesExchange exchange = AfterSalesExchange.builder()
                .request(request)
                .targetVariant(targetVariant)
                .shippingFee(shippingFee)
                .oldProductAmount(preview.getOldProductAmount())
                .oldVoucherDiscount(preview.getOldVoucherDiscount())
                .oldNetAmount(preview.getOldNetAmount())
                .newProductAmount(preview.getNewProductAmount())
                .priceDifference(priceDifference)
                .paymentStatus(
                        priceDifference.compareTo(BigDecimal.ZERO) > 0
                                ? "PENDING"
                                : "NOT_REQUIRED"
                )
                .build();

        // Lưu entity EXCHANGE
        afterSalesExchangeRepository.save(exchange);

        // Cập nhật yêu cầu
        request.setAcceptedQuantity(acceptedQuantity);
        request.setInspectedBy(admin);
        request.setInspectedAt(LocalDateTime.now());
        request.setInspectionNote(inspectRequest.getInspectionNote().trim());
        request.setStatus(AfterSalesConstants.RequestStatus.WAITING_EXCHANGE);

        saveHistory(
                request,
                AfterSalesConstants.RequestStatus.INSPECTING.name(),
                AfterSalesConstants.RequestStatus.WAITING_EXCHANGE.name(),
                admin,
                inspectRequest.getInspectionNote().trim()
        );

        return mapToResponse(afterSalesRequestRepository.save(request));
    }

    // 8. ADMIN xác nhận khách đã thanh toán tiền chênh lệch qua Zalo
    @Transactional
    public AdminAfterSalesRequestResponse confirmExchangePayment(
            Long id,
            String adminEmail
    ) {
        User admin = getAdminUser(adminEmail);
        AfterSalesRequest request = getExchangeRequestForUpdate(id);

        if (request.getStatus() != AfterSalesConstants.RequestStatus.WAITING_EXCHANGE) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Yêu cầu EXCHANGE không ở trạng thái WAITING_EXCHANGE"
            );
        }

        AfterSalesExchange exchange = request.getExchange();

        if (exchange == null || exchange.getPriceDifference() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Không tìm thấy thông tin thanh toán đổi hàng"
            );
        }

        if (exchange.getPriceDifference().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Yêu cầu này không cần thanh toán thêm"
            );
        }

        if ("PAID".equals(exchange.getPaymentStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Khoản chênh lệch đã được xác nhận thanh toán"
            );
        }

        exchange.setPaymentStatus("PAID");
        exchange.setPaymentConfirmedAt(LocalDateTime.now());

        saveHistory(
                request,
                request.getStatus().name(),
                request.getStatus().name(),
                admin,
                "ADMIN xác nhận khách đã thanh toán tiền chênh lệch qua Zalo"
        );

        return mapToResponse(afterSalesRequestRepository.save(request));
    }

    // ==================== COMMON EXCHANGE PRICE ====================

    // Dùng chung công thức tính tiền cho preview và hoàn tất kiểm tra
    private AdminExchangePricePreviewResponse calculateExchangePrice(
            AfterSalesRequest request,
            Integer acceptedQuantity,
            ProductVariant targetVariant,
            BigDecimal shippingFee
    ) {
        BigDecimal oldUnitPrice = request.getOrderItem().getUnitPrice();

        BigDecimal oldProductAmount = oldUnitPrice
                .multiply(BigDecimal.valueOf(acceptedQuantity));

        BigDecimal oldVoucherDiscount = BigDecimal.ZERO;

        Order order = request.getOrder();

        if (order.getSubtotalAmount() != null
                && order.getSubtotalAmount().compareTo(BigDecimal.ZERO) > 0
                && order.getDiscountAmount() != null) {

            oldVoucherDiscount = order.getDiscountAmount()
                    .multiply(oldProductAmount)
                    .divide(
                            order.getSubtotalAmount(),
                            2,
                            RoundingMode.HALF_UP
                    );
        }

        BigDecimal oldNetAmount = oldProductAmount.subtract(oldVoucherDiscount);

        BigDecimal newUnitPrice = targetVariant.getPrice();

        BigDecimal newProductAmount = newUnitPrice
                .multiply(BigDecimal.valueOf(acceptedQuantity));

        BigDecimal priceDifference = newProductAmount
                .subtract(oldNetAmount)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        return AdminExchangePricePreviewResponse.builder()
                .targetVariantId(targetVariant.getId())
                .targetVariantName(targetVariant.getName())
                .targetVariantSku(targetVariant.getSku())
                .acceptedQuantity(acceptedQuantity)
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

    // API xem trước giá đổi hàng, không lưu dữ liệu và không trừ kho

    @Transactional(readOnly = true)
    public AdminExchangePricePreviewResponse previewExchangePrice(
            Long id,
            Integer acceptedQuantity,
            Long targetVariantId
    ) {
        // 1. Tìm yêu cầu EXCHANGE
        AfterSalesRequest request = afterSalesRequestRepository
                .findById(id)
                .filter(item ->
                        item.getType() == AfterSalesConstants.Type.EXCHANGE
                )
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy yêu cầu EXCHANGE"
                        )
                );

        // 2. Chỉ preview khi đang kiểm tra
        if (request.getStatus() != AfterSalesConstants.RequestStatus.INSPECTING) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được xem trước giá khi yêu cầu ở trạng thái INSPECTING"
            );
        }

        // 3. Kiểm tra số lượng
        if (acceptedQuantity == null
                || acceptedQuantity <= 0
                || acceptedQuantity > request.getQuantity()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số lượng được chấp nhận không hợp lệ"
            );
        }

        // 4. Kiểm tra tổng số lượng RETURN + EXCHANGE đã sử dụng
        validateAcceptedAfterSalesQuantity(request, acceptedQuantity);

        // 5. Kiểm tra variant ADMIN chọn
        if (targetVariantId == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng chọn variant muốn đổi"
            );
        }

        ProductVariant targetVariant = productVariantRepository
                .findById(targetVariantId)
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.ITEM_UNAVAILABLE,
                                "Không tìm thấy sản phẩm/phiên bản muốn đổi"
                        )
                );

        // 6. Kiểm tra variant hoạt động
        if (!"ACTIVE".equals(targetVariant.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Variant đổi hàng hiện không hoạt động"
            );
        }

        // 7. Kiểm tra giá
        if (targetVariant.getPrice() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Phiên bản sản phẩm đổi chưa có giá"
            );
        }

        // 8. Tính giá đổi hàng
        BigDecimal shippingFee = BigDecimal.ZERO;

        return calculateExchangePrice(
                request,
                acceptedQuantity,
                targetVariant,
                shippingFee
        );
    }

    // ==================== RESPONSE MAPPING ====================

    private AdminAfterSalesRequestResponse mapToResponse(
            AfterSalesRequest request
    ) {
        User customer = request.getUser();

        List<String> imageUrls = request.getAttachments()
                .stream()
                .map(AfterSalesAttachment::getUrl)
                .toList();

        AfterSalesRefund refund = request.getRefund();
        AfterSalesExchange exchange = request.getExchange();

        return AdminAfterSalesRequestResponse.builder()
                .id(request.getId())
                .requestCode(request.getRequestCode())
                .type(request.getType().name())

                .orderCode(request.getOrder().getOrderCode())
                .orderItemId(request.getOrderItem().getId())
                .productName(request.getOrderItem().getProductName())

                .quantity(request.getQuantity())
                .acceptedQuantity(request.getAcceptedQuantity())

                .reasonCode(
                        request.getReasonCode() != null
                                ? request.getReasonCode().name()
                                : null
                )
                .description(request.getDescription())
                .status(request.getStatus().name())

                .customerName(customer.getFullName())
                .customerEmail(customer.getEmail())
                .customerPhone(request.getOrder().getCustomerPhone())

                .imageUrls(imageUrls)

                .rejectReason(request.getRejectReason())
                .adminNote(request.getAdminNote())
                .inspectionNote(request.getInspectionNote())

                .approvedByName(
                        request.getApprovedBy() != null
                                ? request.getApprovedBy().getFullName()
                                : null
                )
                .approvedAt(request.getApprovedAt())

                // Thông tin hoàn tiền
                .refundCode(refund != null ? refund.getRefundCode() : null)
                .originalAmount(refund != null ? refund.getOriginalAmount() : null)
                .discountAmount(refund != null ? refund.getDiscountAmount() : null)
                .shippingRefundAmount(
                        refund != null ? refund.getShippingRefundAmount() : null
                )
                .shippingDeductionAmount(
                        refund != null ? refund.getShippingDeductionAmount() : null
                )
                .refundAmount(refund != null ? refund.getAmount() : null)
                .refundMethod(
                        refund != null && refund.getMethod() != null
                                ? refund.getMethod().name()
                                : null
                )
                .refundStatus(
                        refund != null && refund.getStatus() != null
                                ? refund.getStatus().name()
                                : null
                )

                .bankName(refund != null ? refund.getBankName() : null)
                .bankAccountNumber(
                        refund != null ? refund.getBankAccountNumber() : null
                )
                .bankAccountName(
                        refund != null ? refund.getBankAccountName() : null
                )

                // Thông tin đổi hàng
                .targetVariantId(
                        exchange != null && exchange.getTargetVariant() != null
                                ? exchange.getTargetVariant().getId()
                                : null
                )
                .targetVariantName(
                        exchange != null && exchange.getTargetVariant() != null
                                ? exchange.getTargetVariant().getName()
                                : null
                )
                .targetVariantSku(
                        exchange != null && exchange.getTargetVariant() != null
                                ? exchange.getTargetVariant().getSku()
                                : null
                )

                .oldProductAmount(
                        exchange != null ? exchange.getOldProductAmount() : null
                )
                .oldVoucherDiscount(
                        exchange != null ? exchange.getOldVoucherDiscount() : null
                )
                .oldNetAmount(
                        exchange != null ? exchange.getOldNetAmount() : null
                )
                .newProductAmount(
                        exchange != null ? exchange.getNewProductAmount() : null
                )
                .priceDifference(
                        exchange != null ? exchange.getPriceDifference() : null
                )
                .shippingFee(
                        exchange != null ? exchange.getShippingFee() : null
                )
                .paymentStatus(
                        exchange != null ? exchange.getPaymentStatus() : null
                )
                .paymentConfirmedAt(
                        exchange != null ? exchange.getPaymentConfirmedAt() : null
                )
                .outboundTrackingCode(
                        exchange != null ? exchange.getOutboundTrackingCode() : null
                )

                .createdAt(request.getCreatedAt())
                .build();
    }

    // ==================== RETURN PROCESSING ====================

    // 5. ADMIN xác nhận đã nhận hàng hoàn trả
    @Transactional
    public AdminAfterSalesRequestResponse receiveReturn(
            Long id,
            String adminEmail,
            AdminReceiveReturnRequest receiveRequest
    ) {
        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getRequestForUpdate(id);

        if (request.getStatus()
                != AfterSalesConstants.RequestStatus.APPROVED) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được xác nhận nhận hàng khi yêu cầu ở trạng thái APPROVED"
            );
        }

        AfterSalesConstants.RequestStatus oldStatus =
                request.getStatus();

        request.setReceivedBy(admin);
        request.setReceivedAt(LocalDateTime.now());

        if (receiveRequest != null
                && StringUtils.hasText(receiveRequest.getReturnTrackingCode())) {
            request.setReturnTrackingCode(
                    receiveRequest.getReturnTrackingCode().trim()
            );
        }

        if (receiveRequest != null
                && StringUtils.hasText(receiveRequest.getAdminNote())) {
            String newNote = "Tiếp nhận hàng: "
                    + receiveRequest.getAdminNote().trim();

            String currentNote = request.getAdminNote();

            request.setAdminNote(
                    StringUtils.hasText(currentNote)
                            ? currentNote + "\n" + newNote
                            : newNote
            );
        }

        request.setStatus(
                AfterSalesConstants.RequestStatus.RECEIVED
        );

        String historyNote = receiveRequest != null
                && StringUtils.hasText(receiveRequest.getAdminNote())
                ? receiveRequest.getAdminNote().trim()
                : "ADMIN xác nhận đã nhận hàng hoàn trả";

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.RECEIVED.name(),
                admin,
                historyNote
        );

        return mapToResponse(
                afterSalesRequestRepository.save(request)
        );
    }

    // ADMIN bắt đầu kiểm tra sản phẩm hoàn trả
    @Transactional
    public AdminAfterSalesRequestResponse inspectReturn(
            Long id,
            String adminEmail,
            AdminInspectReturnRequest inspectRequest
    ) {
        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getRequestForUpdate(id);

        if (request.getStatus()
                != AfterSalesConstants.RequestStatus.RECEIVED) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được kiểm tra khi yêu cầu ở trạng thái RECEIVED"
            );
        }

        AfterSalesConstants.RequestStatus oldStatus =
                request.getStatus();

        request.setStatus(
                AfterSalesConstants.RequestStatus.INSPECTING
        );

        request.setInspectedBy(admin);
        request.setInspectedAt(LocalDateTime.now());

        if (inspectRequest != null
                && StringUtils.hasText(inspectRequest.getInspectionNote())) {

            request.setInspectionNote(
                    inspectRequest.getInspectionNote().trim()
            );
        }

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.INSPECTING.name(),
                admin,
                inspectRequest != null
                        && StringUtils.hasText(inspectRequest.getInspectionNote())
                        ? inspectRequest.getInspectionNote().trim()
                        : "ADMIN bắt đầu kiểm tra sản phẩm hoàn trả"
        );

        return mapToResponse(
                afterSalesRequestRepository.save(request)
        );
    }

    @Transactional
    public AdminAfterSalesRequestResponse completeInspection(
            Long id,
            String adminEmail,
            @Valid AdminCompleteReturnInspectionRequest inspectRequest
    ) {
        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getRequestForUpdate(id);

        if (request.getStatus() != AfterSalesConstants.RequestStatus.INSPECTING) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được hoàn tất kiểm tra khi yêu cầu ở trạng thái INSPECTING"
            );
        }

        if (inspectRequest == null
                || !StringUtils.hasText(inspectRequest.getInspectionNote())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng nhập kết luận kiểm tra sản phẩm"
            );
        }

        Integer acceptedQuantity = inspectRequest.getAcceptedQuantity();

        if (acceptedQuantity == null
                || acceptedQuantity <= 0
                || acceptedQuantity > request.getQuantity()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số lượng được chấp nhận phải lớn hơn 0 và không vượt quá số lượng yêu cầu"
            );
        }

        // Kiểm tra tổng số lượng RETURN + EXCHANGE đã sử dụng
        validateAcceptedAfterSalesQuantity(request, acceptedQuantity);

        AfterSalesConstants.RequestStatus oldStatus = request.getStatus();

        request.setAcceptedQuantity(acceptedQuantity);
        request.setInspectedBy(admin);
        request.setInspectedAt(LocalDateTime.now());
        request.setInspectionNote(inspectRequest.getInspectionNote().trim());

        // Bước tiếp theo: ADMIN nhập thông tin chuyển khoản (RefundApprovalService)
        request.setStatus(
                AfterSalesConstants.RequestStatus.WAITING_REFUND_INFO
        );

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.WAITING_REFUND_INFO.name(),
                admin,
                inspectRequest.getInspectionNote().trim()
        );

        return mapToResponse(afterSalesRequestRepository.save(request));
    }

    // ==================== VALIDATION ====================

    private void validateAcceptedAfterSalesQuantity(
            AfterSalesRequest currentRequest,
            Integer acceptedQuantity
    ) {
        List<AfterSalesRequest> existingRequests =
                afterSalesRequestRepository.findByOrderItem_Id(
                        currentRequest.getOrderItem().getId()
                );

        int usedQuantity = existingRequests.stream()
                .filter(item -> !item.getId().equals(currentRequest.getId()))
                .filter(item ->
                        item.getType() == AfterSalesConstants.Type.RETURN
                                || item.getType() == AfterSalesConstants.Type.EXCHANGE
                )
                .filter(item ->
                        item.getStatus() != AfterSalesConstants.RequestStatus.REJECTED
                                && item.getStatus() != AfterSalesConstants.RequestStatus.CANCELLED
                )
                .mapToInt(item ->
                        item.getAcceptedQuantity() != null
                                ? item.getAcceptedQuantity()
                                : item.getQuantity()
                )
                .sum();

        int totalQuantity = usedQuantity + acceptedQuantity;

        if (totalQuantity > currentRequest.getOrderItem().getQuantity()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Tổng số lượng RETURN và EXCHANGE vượt quá số lượng đã mua"
            );
        }
    }

    // ==================== COMPLETE EXCHANGE ====================

    // ADMIN hoàn tất đổi hàng và xuất kho sản phẩm mới
    @Transactional
    public AdminAfterSalesRequestResponse completeExchange(
            Long id,
            String adminEmail,
            @Valid AdminCompleteExchangeRequest completeRequest
    ) {
        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getExchangeRequestForUpdate(id);

        if (request.getStatus()
                != AfterSalesConstants.RequestStatus.WAITING_EXCHANGE) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Yêu cầu EXCHANGE không ở trạng thái WAITING_EXCHANGE"
            );
        }

        if (completeRequest == null
                || !StringUtils.hasText(
                completeRequest.getOutboundTrackingCode()
        )) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng nhập mã vận đơn giao sản phẩm mới"
            );
        }

        AfterSalesExchange exchange = request.getExchange();

        if (exchange == null || exchange.getTargetVariant() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Không tìm thấy thông tin sản phẩm đổi"
            );
        }

        Integer acceptedQuantity = request.getAcceptedQuantity();

        if (acceptedQuantity == null || acceptedQuantity <= 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số lượng sản phẩm đổi không hợp lệ"
            );
        }

        // Kiểm tra khách đã thanh toán tiền chênh lệch chưa
        BigDecimal priceDifference = exchange.getPriceDifference();

        if (priceDifference == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chưa có thông tin tiền chênh lệch"
            );
        }

        if (priceDifference.compareTo(BigDecimal.ZERO) > 0
                && !"PAID".equals(exchange.getPaymentStatus())) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Khách hàng chưa thanh toán tiền chênh lệch"
            );
        }

        if (priceDifference.compareTo(BigDecimal.ZERO) == 0
                && !"NOT_REQUIRED".equals(exchange.getPaymentStatus())) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Trạng thái thanh toán không hợp lệ"
            );
        }

        // Khóa variant để tránh hai giao dịch cùng xuất kho
        ProductVariant targetVariant = productVariantRepository
                .findByIdForUpdate(exchange.getTargetVariant().getId())
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy phiên bản sản phẩm đổi"
                        )
                );

        // Kiểm tra trạng thái sản phẩm
        if (!"ACTIVE".equalsIgnoreCase(targetVariant.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Sản phẩm đổi hiện không còn kinh doanh"
            );
        }

        // Kiểm tra tồn kho
        if (targetVariant.getStockQuantity() == null
                || targetVariant.getStockQuantity() < acceptedQuantity) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Sản phẩm đổi không đủ số lượng tồn kho"
            );
        }

        // Trừ tồn kho
        targetVariant.setStockQuantity(
                targetVariant.getStockQuantity() - acceptedQuantity
        );

        productVariantRepository.save(targetVariant);

        // Lưu mã vận đơn giao sản phẩm mới
        exchange.setOutboundTrackingCode(
                completeRequest.getOutboundTrackingCode().trim()
        );

        // Hoàn tất yêu cầu
        AfterSalesConstants.RequestStatus oldStatus = request.getStatus();

        request.setStatus(AfterSalesConstants.RequestStatus.COMPLETED);
        request.setCompletedAt(LocalDateTime.now());

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.COMPLETED.name(),
                admin,
                "ADMIN hoàn tất đổi hàng. Mã vận đơn: "
                        + completeRequest.getOutboundTrackingCode().trim()
        );

        return mapToResponse(afterSalesRequestRepository.save(request));
    }

    // Gửi email sau khi database commit thành công
    private void sendAfterSalesEmailAfterCommit(
            AfterSalesRequest request,
            boolean approved
    ) {
        String email = request.getUser().getEmail();
        String requestCode = request.getRequestCode();
        String requestType = request.getType().name();
        String rejectReason = request.getRejectReason();

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            if (approved) {
                                emailService.sendAfterSalesApproved(
                                        email,
                                        requestCode,
                                        requestType
                                );
                            } else {
                                emailService.sendAfterSalesRejected(
                                        email,
                                        requestCode,
                                        requestType,
                                        rejectReason
                                );
                            }
                        } catch (Exception ex) {
                            // Database đã commit, không làm API thất bại
                            // chỉ vì gửi email không thành công.
                            log.error(
                                    "Không thể gửi email hậu mãi cho request {}",
                                    requestCode,
                                    ex
                            );
                        }
                    }
                }
        );
    }
}
