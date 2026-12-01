
package threads.tech.service.aftersales;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.dto.request.aftersales.AdminInspectReturnRequest;
import threads.tech.dto.request.aftersales.AdminReceiveReturnRequest;
import threads.tech.dto.response.aftersales.AdminAfterSalesRequestResponse;
import threads.tech.entity.*;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.AfterSalesRequestRepository;
import threads.tech.repository.AfterSalesStatusHistoryRepository;
import threads.tech.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminAfterSalesService {

    private final UserRepository userRepository;
    private final AfterSalesRequestRepository afterSalesRequestRepository;
    private final AfterSalesStatusHistoryRepository statusHistoryRepository;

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

        return mapToResponse(
                afterSalesRequestRepository.save(request)
        );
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

        return mapToResponse(
                afterSalesRequestRepository.save(request)
        );
    }

    // Lấy ADMIN
    private User getAdminUser(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Không tìm thấy ADMIN"
                        )
                );
    }

    // Khóa yêu cầu để tránh hai ADMIN xử lý cùng lúc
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

    // Chuyển Entity sang DTO
    private AdminAfterSalesRequestResponse mapToResponse(
            AfterSalesRequest request
    ) {
        User customer = request.getUser();

        List<String> imageUrls = request.getAttachments()
                .stream()
                .map(AfterSalesAttachment::getUrl)
                .toList();

        return AdminAfterSalesRequestResponse.builder()
                .id(request.getId())
                .requestCode(request.getRequestCode())
                .type(request.getType().name())
                .orderCode(request.getOrder().getOrderCode())
                .orderItemId(request.getOrderItem().getId())
                .productName(request.getOrderItem().getProductName())
                .quantity(request.getQuantity())
                .reasonCode(request.getReasonCode().name())
                .description(request.getDescription())
                .status(request.getStatus().name())
                .customerName(customer.getFullName())
                .customerEmail(customer.getEmail())
                .customerPhone(request.getOrder().getCustomerPhone())
                .imageUrls(imageUrls)
                .rejectReason(request.getRejectReason())
                .adminNote(request.getAdminNote())
                .approvedByName(
                        request.getApprovedBy() != null
                                ? request.getApprovedBy().getFullName()
                                : null
                )
                .approvedAt(request.getApprovedAt())
                .createdAt(request.getCreatedAt())
                .build();
    }


    // 5. ADMIN xác nhận đã nhận hàng hoàn trả
    @Transactional
    public AdminAfterSalesRequestResponse receiveReturn(
            Long id,
            String adminEmail,
            AdminReceiveReturnRequest receiveRequest
    ) {
        User admin = getAdminUser(adminEmail);

        AfterSalesRequest request = getRequestForUpdate(id);

        // Chỉ nhận hàng khi yêu cầu đã được ADMIN chấp nhận
        if (request.getStatus()
                != AfterSalesConstants.RequestStatus.APPROVED) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ được xác nhận nhận hàng khi yêu cầu ở trạng thái APPROVED"
            );
        }

        AfterSalesConstants.RequestStatus oldStatus =
                request.getStatus();

        // Lưu thông tin ADMIN nhận hàng
        request.setReceivedBy(admin);
        request.setReceivedAt(LocalDateTime.now());

        // Lưu mã vận đơn nếu có
        if (StringUtils.hasText(receiveRequest.getReturnTrackingCode())) {
            request.setReturnTrackingCode(
                    receiveRequest.getReturnTrackingCode().trim()
            );
        }

        // Giữ lại ghi chú cũ, bổ sung ghi chú tiếp nhận nếu có
        if (StringUtils.hasText(receiveRequest.getAdminNote())) {
            String newNote = "Tiếp nhận hàng: "
                    + receiveRequest.getAdminNote().trim();

            String currentNote = request.getAdminNote();

            request.setAdminNote(
                    StringUtils.hasText(currentNote)
                            ? currentNote + "\n" + newNote
                            : newNote
            );
        }

        // Chuyển trạng thái APPROVED -> RECEIVED
        request.setStatus(
                AfterSalesConstants.RequestStatus.RECEIVED
        );

        String historyNote = StringUtils.hasText(receiveRequest.getAdminNote())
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

        // Chỉ được kiểm tra khi đã nhận hàng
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
            AdminInspectReturnRequest inspectRequest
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

        AfterSalesConstants.RequestStatus oldStatus = request.getStatus();

        request.setInspectedBy(admin);
        request.setInspectedAt(LocalDateTime.now());
        request.setInspectionNote(inspectRequest.getInspectionNote().trim());

        request.setStatus(
                AfterSalesConstants.RequestStatus.WAITING_REFUND_APPROVAL
        );

        saveHistory(
                request,
                oldStatus.name(),
                AfterSalesConstants.RequestStatus.WAITING_REFUND_APPROVAL.name(),
                admin,
                inspectRequest.getInspectionNote().trim()
        );

        return mapToResponse(afterSalesRequestRepository.save(request));
    }
}
