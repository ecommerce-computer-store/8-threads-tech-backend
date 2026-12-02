package threads.tech.service.aftersales;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import threads.tech.common.constant.AfterSalesConstants.RequestStatus;
import threads.tech.common.constant.AfterSalesConstants.Type;
import threads.tech.dto.response.aftersales.AfterSalesTimelineResponse;
import threads.tech.dto.response.aftersales.CustomerAfterSalesSummaryResponse;
import threads.tech.entity.AfterSalesExchange;
import threads.tech.entity.AfterSalesRefund;
import threads.tech.entity.AfterSalesRequest;
import threads.tech.entity.AfterSalesStatusHistory;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.AfterSalesRequestRepository;
import threads.tech.repository.AfterSalesStatusHistoryRepository;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Cho CUSTOMER theo dõi tiến độ yêu cầu đổi/trả.
 *
 * Không cần thêm bảng mới: mỗi lần ADMIN chuyển bước (approve, receive,
 * inspect, complete-inspection, ...) AdminAfterSalesService đã ghi một dòng
 * vào after_sales_status_histories. Service này chỉ đọc trạng thái hiện tại
 * + lịch sử đó rồi quy đổi ra 5 bước cố định để FE vẽ thanh tiến độ.
 */
@Service
@RequiredArgsConstructor
public class CustomerAfterSalesTimelineService {

    private final AfterSalesRequestRepository requestRepository;
    private final AfterSalesStatusHistoryRepository historyRepository;

    // ==================== CÁC BƯỚC CỐ ĐỊNH ====================

    private static final int STEP_SUBMITTED = 0;
    private static final int STEP_APPROVED = 1;
    private static final int STEP_RECEIVED = 2;
    private static final int STEP_INSPECTED = 3;
    private static final int STEP_FINAL = 4;
    private static final int TOTAL_STEPS = 5;

    private static final String[] STEP_KEYS = {
            "SUBMITTED", "APPROVED", "RECEIVED", "INSPECTED", "FINAL"
    };

    // Trạng thái nào thì đánh dấu bước tương ứng đã XONG
    // (dùng để lấy thời điểm hoàn thành từ lịch sử)
    private static final List<Set<RequestStatus>> STEP_DONE_BY = List.of(
            EnumSet.of(RequestStatus.PENDING),
            EnumSet.of(RequestStatus.APPROVED, RequestStatus.WAITING_RETURN),
            EnumSet.of(RequestStatus.RECEIVED),
            EnumSet.of(
                    RequestStatus.WAITING_REFUND_INFO,
                    RequestStatus.WAITING_REFUND_APPROVAL,
                    RequestStatus.REFUND_REJECTED,
                    RequestStatus.WAITING_EXCHANGE
            ),
            EnumSet.of(RequestStatus.COMPLETED)
    );

    private static final Set<RequestStatus> FINISHED_STATUSES = EnumSet.of(
            RequestStatus.COMPLETED,
            RequestStatus.REJECTED,
            RequestStatus.REFUND_REJECTED,
            RequestStatus.CANCELLED
    );

    // ==================== API ====================

    // 1. Danh sách yêu cầu đổi/trả của tôi
    @Transactional(readOnly = true)
    public List<CustomerAfterSalesSummaryResponse> getMyRequests(
            String customerEmail
    ) {
        return requestRepository
                .findByUser_EmailIgnoreCaseOrderByCreatedAtDesc(customerEmail)
                .stream()
                .map(request -> {
                    // Danh sách chỉ cần % tiến độ nên không đọc lịch sử,
                    // trừ CANCELLED (cần biết bị hủy ở bước nào) — trường hợp hiếm.
                    List<AfterSalesStatusHistory> histories =
                            request.getStatus() == RequestStatus.CANCELLED
                                    ? historyRepository
                                    .findByRequest_IdOrderByCreatedAtAscIdAsc(
                                            request.getId()
                                    )
                                    : List.of();

                    List<AfterSalesTimelineResponse.Step> steps =
                            buildSteps(request, histories);

                    return new CustomerAfterSalesSummaryResponse(
                            request.getId(),
                            request.getRequestCode(),
                            request.getType().name(),
                            request.getOrder().getOrderCode(),
                            request.getOrderItem().getId(),
                            request.getOrderItem().getProductName(),
                            request.getOrderItem().getProductImageUrl(),
                            request.getQuantity(),
                            request.getStatus().name(),
                            getStatusLabel(request.getType(), request.getStatus()),
                            calcProgress(request.getStatus(), steps),
                            FINISHED_STATUSES.contains(request.getStatus()),
                            request.getCreatedAt(),
                            request.getUpdatedAt()
                    );
                })
                .toList();
    }

    // 2. Tiến độ chi tiết của một yêu cầu
    @Transactional(readOnly = true)
    public AfterSalesTimelineResponse getTimeline(
            Long requestId,
            String customerEmail
    ) {
        // Chỉ lấy yêu cầu thuộc CUSTOMER đang đăng nhập
        AfterSalesRequest request = requestRepository
                .findByIdAndUser_EmailIgnoreCase(requestId, customerEmail)
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.INVALID_REQUEST,
                                "Không tìm thấy yêu cầu đổi/trả"
                        )
                );

        List<AfterSalesStatusHistory> histories =
                historyRepository.findByRequest_IdOrderByCreatedAtAscIdAsc(
                        requestId
                );

        List<AfterSalesTimelineResponse.Step> steps =
                buildSteps(request, histories);

        List<AfterSalesTimelineResponse.HistoryItem> historyItems =
                histories.stream()
                        .map(item -> mapHistory(request.getType(), item))
                        .toList();

        return new AfterSalesTimelineResponse(
                request.getId(),
                request.getRequestCode(),
                request.getType().name(),
                request.getOrder().getOrderCode(),
                request.getOrderItem().getProductName(),
                request.getQuantity(),
                request.getStatus().name(),
                getStatusLabel(request.getType(), request.getStatus()),
                getNextAction(request),
                calcProgress(request.getStatus(), steps),
                FINISHED_STATUSES.contains(request.getStatus()),
                request.getRejectReason(),
                request.getCreatedAt(),
                steps,
                historyItems,
                mapRefund(request.getRefund())
        );
    }

    // ==================== DỰNG CÁC BƯỚC ====================

    private List<AfterSalesTimelineResponse.Step> buildSteps(
            AfterSalesRequest request,
            List<AfterSalesStatusHistory> histories
    ) {
        RequestStatus status = request.getStatus();

        // Bước bị dừng (FAILED/CANCELLED) — -1 nếu không bị dừng
        int stoppedAt = -1;
        String stoppedState = null;

        // Số thứ tự bước cuối cùng đã XONG
        int lastDone;

        switch (status) {
            case REJECTED -> {
                lastDone = STEP_SUBMITTED;
                stoppedAt = STEP_APPROVED;
                stoppedState = "FAILED";
            }
            case REFUND_REJECTED -> {
                lastDone = STEP_INSPECTED;
                stoppedAt = STEP_FINAL;
                stoppedState = "FAILED";
            }
            case CANCELLED -> {
                lastDone = lastDoneStep(findStatusBeforeCancel(histories));
                stoppedAt = Math.min(lastDone + 1, STEP_FINAL);
                stoppedState = "CANCELLED";
            }
            default -> lastDone = lastDoneStep(status);
        }

        List<AfterSalesTimelineResponse.Step> steps = new ArrayList<>();

        for (int i = 0; i < TOTAL_STEPS; i++) {
            String state;

            if (i <= lastDone) {
                state = "DONE";
            } else if (i == stoppedAt) {
                state = stoppedState;
            } else if (stoppedAt >= 0) {
                state = "SKIPPED";
            } else if (i == lastDone + 1) {
                state = "CURRENT";
            } else {
                state = "UPCOMING";
            }

            LocalDateTime completedAt = null;

            if ("DONE".equals(state)) {
                completedAt = i == STEP_SUBMITTED
                        ? request.getCreatedAt()
                        : findReachedAt(histories, STEP_DONE_BY.get(i));
            } else if (i == stoppedAt) {
                // Thời điểm bị từ chối / hủy
                completedAt = findReachedAt(histories, EnumSet.of(status));
            }

            steps.add(new AfterSalesTimelineResponse.Step(
                    STEP_KEYS[i],
                    getStepTitle(request.getType(), i),
                    getStepDescription(request.getType(), i, status),
                    state,
                    completedAt
            ));
        }

        return steps;
    }

    // Trạng thái -> bước cuối cùng đã xong
    private int lastDoneStep(RequestStatus status) {
        if (status == null) {
            return STEP_SUBMITTED;
        }

        return switch (status) {
            case PENDING -> STEP_SUBMITTED;
            case APPROVED, WAITING_RETURN -> STEP_APPROVED;
            // INSPECTING: đã nhận hàng, bước kiểm tra đang diễn ra
            case RECEIVED, INSPECTING -> STEP_RECEIVED;
            case WAITING_REFUND_INFO,
                 WAITING_REFUND_APPROVAL,
                 REFUND_REJECTED,
                 WAITING_EXCHANGE -> STEP_INSPECTED;
            case COMPLETED -> STEP_FINAL;
            case REJECTED, CANCELLED -> STEP_SUBMITTED;
        };
    }

    // Với yêu cầu bị hủy: lấy trạng thái ngay trước khi hủy
    private RequestStatus findStatusBeforeCancel(
            List<AfterSalesStatusHistory> histories
    ) {
        for (int i = histories.size() - 1; i >= 0; i--) {
            AfterSalesStatusHistory item = histories.get(i);

            if (RequestStatus.CANCELLED.name().equals(item.getNewStatus())) {
                return parseStatus(item.getOldStatus());
            }
        }

        return null;
    }

    // Lần đầu tiên yêu cầu chuyển sang một trong các trạng thái cho trước
    private LocalDateTime findReachedAt(
            List<AfterSalesStatusHistory> histories,
            Set<RequestStatus> statuses
    ) {
        for (AfterSalesStatusHistory item : histories) {
            RequestStatus newStatus = parseStatus(item.getNewStatus());

            if (newStatus != null && statuses.contains(newStatus)) {
                return item.getCreatedAt();
            }
        }

        return null;
    }

    private int calcProgress(
            RequestStatus status,
            List<AfterSalesTimelineResponse.Step> steps
    ) {
        if (status == RequestStatus.COMPLETED) {
            return 100;
        }

        long done = steps.stream()
                .filter(step -> "DONE".equals(step.state()))
                .count();

        return (int) (done * 100 / TOTAL_STEPS);
    }

    // ==================== NỘI DUNG HIỂN THỊ ====================

    private String getStepTitle(Type type, int step) {
        return switch (step) {
            case STEP_SUBMITTED -> "Gửi yêu cầu";
            case STEP_APPROVED -> "Cửa hàng duyệt";
            case STEP_RECEIVED -> "Nhận hàng gửi về";
            case STEP_INSPECTED -> "Kiểm tra sản phẩm";
            default -> switch (type) {
                case RETURN -> "Hoàn tiền";
                case EXCHANGE -> "Gửi hàng đổi";
                case WARRANTY -> "Hoàn tất bảo hành";
            };
        };
    }

    private String getStepDescription(
            Type type,
            int step,
            RequestStatus current
    ) {
        return switch (step) {
            case STEP_SUBMITTED -> "Bạn đã gửi yêu cầu kèm hình ảnh minh chứng";
            case STEP_APPROVED -> "Cửa hàng xem xét lý do và bằng chứng";
            case STEP_RECEIVED -> "Cửa hàng xác nhận đã nhận sản phẩm bạn gửi về";
            case STEP_INSPECTED -> current == RequestStatus.INSPECTING
                    ? "Cửa hàng đang kiểm tra tình trạng sản phẩm"
                    : "Cửa hàng kiểm tra tình trạng sản phẩm";
            default -> switch (type) {
                case RETURN -> "Hoàn tiền về tài khoản của bạn";
                case EXCHANGE -> "Cửa hàng gửi sản phẩm mới cho bạn";
                case WARRANTY -> "Sản phẩm được bảo hành và gửi trả lại bạn";
            };
        };
    }

    // Gợi ý cho khách biết đang chờ gì / cần làm gì
    private String getNextAction(AfterSalesRequest request) {
        return switch (request.getStatus()) {
            case PENDING ->
                    "Cửa hàng sẽ xem xét yêu cầu của bạn trong thời gian sớm nhất";
            case APPROVED, WAITING_RETURN ->
                    "Vui lòng đóng gói và gửi sản phẩm về cửa hàng";
            case RECEIVED ->
                    "Cửa hàng đã nhận được hàng và sẽ tiến hành kiểm tra";
            case INSPECTING ->
                    "Cửa hàng đang kiểm tra sản phẩm";
            case WAITING_REFUND_INFO ->
                    "Sản phẩm đạt yêu cầu, cửa hàng đang chuẩn bị hoàn tiền cho bạn";
            case WAITING_REFUND_APPROVAL ->
                    "Khoản hoàn tiền đang chờ quản lý phê duyệt";
            case WAITING_EXCHANGE -> getExchangeNextAction(request.getExchange());
            default -> null;
        };
    }

    private String getExchangeNextAction(AfterSalesExchange exchange) {
        if (exchange != null
                && exchange.getPriceDifference() != null
                && exchange.getPriceDifference().compareTo(BigDecimal.ZERO) > 0
                && !"PAID".equals(exchange.getPaymentStatus())) {

            return "Vui lòng thanh toán tiền chênh lệch "
                    + formatMoney(exchange.getPriceDifference())
                    + " để cửa hàng gửi sản phẩm đổi";
        }

        return "Cửa hàng đang chuẩn bị gửi sản phẩm đổi cho bạn";
    }

    private AfterSalesTimelineResponse.HistoryItem mapHistory(
            Type type,
            AfterSalesStatusHistory item
    ) {
        RequestStatus status = parseStatus(item.getNewStatus());

        String label;

        if (status == null) {
            label = item.getNewStatus();
        } else if (item.getNewStatus().equals(item.getOldStatus())) {
            // Cập nhật không đổi trạng thái (vd: xác nhận đã thanh toán)
            label = "Cập nhật tiến độ";
        } else {
            label = getStatusLabel(type, status);
        }

        return new AfterSalesTimelineResponse.HistoryItem(
                item.getOldStatus(),
                item.getNewStatus(),
                label,
                item.getNote(),
                item.getCreatedAt()
        );
    }

    private AfterSalesTimelineResponse.RefundInfo mapRefund(
            AfterSalesRefund refund
    ) {
        if (refund == null) {
            return null;
        }

        String statusLabel = refund.getStatus() == null
                ? null
                : switch (refund.getStatus()) {
            case PENDING -> "Chờ xử lý";
            case PROCESSING -> "Đang hoàn tiền";
            case SUCCESS -> "Đã duyệt hoàn tiền";
            case FAILED -> "Không được duyệt";
        };

        return new AfterSalesTimelineResponse.RefundInfo(
                refund.getStatus() != null ? refund.getStatus().name() : null,
                statusLabel,
                refund.getAmount(),
                refund.getMethod() != null ? refund.getMethod().name() : null
        );
    }

    private String getStatusLabel(Type type, RequestStatus status) {
        return switch (status) {
            case PENDING -> "Chờ cửa hàng duyệt";
            case APPROVED -> "Cửa hàng đã duyệt yêu cầu";
            case REJECTED -> "Yêu cầu bị từ chối";
            case WAITING_RETURN -> "Chờ bạn gửi sản phẩm về";
            case RECEIVED -> type == Type.RETURN
                    ? "Đã nhận được hàng hoàn trả"
                    : "Đã nhận được sản phẩm gửi về";
            case INSPECTING -> "Đang kiểm tra sản phẩm";
            case WAITING_REFUND_INFO -> "Đang chuẩn bị hoàn tiền";
            case WAITING_REFUND_APPROVAL -> "Chờ duyệt hoàn tiền";
            case REFUND_REJECTED -> "Yêu cầu hoàn tiền bị từ chối";
            case WAITING_EXCHANGE -> "Chờ gửi hàng đổi";
            case COMPLETED -> switch (type) {
                case RETURN -> "Đã hoàn tất trả hàng";
                case EXCHANGE -> "Đã hoàn tất đổi hàng";
                case WARRANTY -> "Đã hoàn tất bảo hành";
            };
            case CANCELLED -> "Yêu cầu đã bị hủy";
        };
    }

    // ==================== TIỆN ÍCH ====================

    private RequestStatus parseStatus(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }

        try {
            return RequestStatus.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String formatMoney(BigDecimal amount) {
        NumberFormat format =
                NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        format.setMaximumFractionDigits(0);
        return format.format(amount) + "đ";
    }
}
