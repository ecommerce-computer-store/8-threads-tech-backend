package threads.tech.service.aftersales;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import threads.tech.common.constant.AfterSalesConstants;
import threads.tech.common.service.CloudinaryUploadService;
import threads.tech.dto.request.aftersales.CreateReturnRequest;
import threads.tech.dto.response.aftersales.AfterSalesRequestResponse;
import threads.tech.dto.response.product.ProductImageUploadResponse;
import threads.tech.entity.*;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.repository.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AfterSalesService {

    private static final int DEFAULT_MAX_IMAGES = 5;
    private static final long DEFAULT_MAX_IMAGE_SIZE = 5 * 1024 * 1024L;

    private static final Set<AfterSalesConstants.RequestStatus> EXCLUDED_STATUSES =
            Set.of(
                    AfterSalesConstants.RequestStatus.REJECTED,
                    AfterSalesConstants.RequestStatus.CANCELLED
            );

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final AfterSalesRequestRepository afterSalesRequestRepository;
    private final AfterSalesStatusHistoryRepository statusHistoryRepository;
    private final CloudinaryUploadService cloudinaryUploadService;

    @Value("${after-sales.return.max-images:5}")
    private int maxImages;

    @Value("${after-sales.return.max-image-size:5242880}")
    private long maxImageSize;

    @Value("${after-sales.return.upload-folder:8threadtech/after-sales/returns}")
    private String uploadFolder;

    @Transactional
    public AfterSalesRequestResponse createReturnRequest(
            String email,
            CreateReturnRequest request
    ) {
        // 1. Kiểm tra dữ liệu đầu vào
        validateRequest(request);

        // 2. Lấy người dùng
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("Không tìm thấy người dùng"));

        // 3. Khóa đơn hàng và kiểm tra quyền sở hữu
        Order order = orderRepository
                .findByOrderCodeAndUserIdForUpdate(
                        request.getOrderCode().trim(),
                        user.getId()
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException(ErrorCode.ORDER_NOT_FOUND));

        // 4. Chỉ nhận yêu cầu với đơn đã giao
        if (!"DELIVERED".equals(order.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ có thể tạo yêu cầu RETURN cho đơn hàng đã giao"
            );
        }

        // 5. Khóa sản phẩm trong đơn hàng
        OrderItem orderItem = orderItemRepository
                .findByIdForUpdate(request.getOrderItemId())
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.ITEM_UNAVAILABLE,
                                "Không tìm thấy sản phẩm trong đơn hàng"
                        ));

        if (!orderItem.getOrder().getId().equals(order.getId())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Sản phẩm không thuộc đơn hàng này"
            );
        }

        // 6. Kiểm tra số lượng còn được yêu cầu
        validateRequestedQuantity(orderItem, request.getQuantity());

        // 7. Kiểm tra lý do
        AfterSalesConstants.ReasonCode reasonCode =
                parseReasonCode(request.getReasonCode());

        // 8. Tạo yêu cầu
        AfterSalesRequest afterSalesRequest = AfterSalesRequest.builder()
                .requestCode(generateRequestCode())
                .type(AfterSalesConstants.Type.RETURN)
                .order(order)
                .orderItem(orderItem)
                .user(user)
                .quantity(request.getQuantity())
                .reasonCode(reasonCode)
                .description(request.getDescription().trim())
                .status(AfterSalesConstants.RequestStatus.PENDING)
                .restocked(false)
                .attachments(new ArrayList<>())
                .build();

        afterSalesRequestRepository.save(afterSalesRequest);

        // 9. Upload ảnh và lưu attachment
        for (MultipartFile image : request.getImages()) {
            ProductImageUploadResponse uploaded =
                    cloudinaryUploadService.uploadImage(
                            image,
                            uploadFolder,
                            maxImageSize
                    );

            AfterSalesAttachment attachment = AfterSalesAttachment.builder()
                    .request(afterSalesRequest)
                    .url(uploaded.getImageUrl())
                    .publicId(uploaded.getPublicId())
                    .fileType(AfterSalesConstants.AttachmentFileType.IMAGE.name())
                    .purpose(
                            AfterSalesConstants.AttachmentPurpose.CUSTOMER_EVIDENCE.name()
                    )
                    .uploadedBy(user)
                    .build();

            afterSalesRequest.getAttachments().add(attachment);
        }

        // 10. Lưu lịch sử trạng thái đầu tiên
        statusHistoryRepository.save(
                AfterSalesStatusHistory.builder()
                        .request(afterSalesRequest)
                        .oldStatus(null)
                        .newStatus(
                                AfterSalesConstants.RequestStatus.PENDING.name()
                        )
                        .changedBy(user)
                        .note("Khách hàng tạo yêu cầu RETURN")
                        .build()
        );

        // 11. Trả kết quả
        return mapToResponse(afterSalesRequest);
    }

    private void validateRequest(CreateReturnRequest request) {
        if (request == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Dữ liệu yêu cầu không hợp lệ"
            );
        }

        if (!StringUtils.hasText(request.getOrderCode())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng nhập mã đơn hàng"
            );
        }

        if (request.getOrderItemId() == null) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng chọn sản phẩm cần RETURN"
            );
        }

        if (request.getQuantity() == null || request.getQuantity() <= 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số lượng RETURN phải lớn hơn 0"
            );
        }

        if (!StringUtils.hasText(request.getReasonCode())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng chọn lý do RETURN"
            );
        }

        if (!StringUtils.hasText(request.getDescription())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng mô tả lý do RETURN"
            );
        }

        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng tải lên ít nhất một ảnh minh chứng"
            );
        }

        if (maxImages <= 0 || request.getImages().size() > maxImages) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số lượng ảnh vượt quá giới hạn cho phép"
            );
        }
    }

    private void validateRequestedQuantity(
            OrderItem orderItem,
            Integer requestedQuantity
    ) {
        List<AfterSalesRequest> existingRequests =
                afterSalesRequestRepository.findByOrderItem_Id(orderItem.getId());

        int usedQuantity = existingRequests.stream()
                .filter(item ->
                        item.getType() == AfterSalesConstants.Type.RETURN)
                .filter(item ->
                        !EXCLUDED_STATUSES.contains(item.getStatus()))
                .mapToInt(AfterSalesRequest::getQuantity)
                .sum();

        int remainingQuantity = orderItem.getQuantity() - usedQuantity;

        if (requestedQuantity > remainingQuantity) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Số lượng RETURN vượt quá số lượng còn được yêu cầu. "
                            + "Bạn còn có thể yêu cầu: " + remainingQuantity
            );
        }
    }

    private AfterSalesConstants.ReasonCode parseReasonCode(String rawCode) {
        try {
            return AfterSalesConstants.ReasonCode.valueOf(
                    rawCode.trim().toUpperCase()
            );
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Lý do RETURN không hợp lệ"
            );
        }
    }

    private String generateRequestCode() {
        return "RET-" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 16)
                .toUpperCase();
    }

    private AfterSalesRequestResponse mapToResponse(
            AfterSalesRequest request
    ) {
        List<String> imageUrls = request.getAttachments()
                .stream()
                .map(AfterSalesAttachment::getUrl)
                .toList();

        return AfterSalesRequestResponse.builder()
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
                .createdAt(request.getCreatedAt())
                .imageUrls(imageUrls)
                .build();
    }

}