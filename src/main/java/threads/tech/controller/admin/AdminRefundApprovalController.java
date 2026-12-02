package threads.tech.controller.admin;

import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.aftersales.AdminSubmitRefundInfoRequest;
import threads.tech.dto.response.aftersales.AdminAfterSalesRequestResponse;
import threads.tech.dto.response.aftersales.AdminRefundPreviewResponse;
import threads.tech.service.TelegramService;
import threads.tech.service.aftersales.AdminAfterSalesService;
import threads.tech.service.aftersales.RefundApprovalService;
import threads.tech.service.aftersales.RefundApprovalService.SentMessage;

import java.util.List;

/**
 * Bước hoàn tiền của RETURN: ADMIN nhập thông tin -> gửi quản lý duyệt qua Telegram.
 * Quyết định duyệt / từ chối do quản lý bấm trên Telegram (TelegramRefundPoller).
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/after-sales/returns")
public class AdminRefundApprovalController {

    private final RefundApprovalService refundApprovalService;
    private final AdminAfterSalesService adminAfterSalesService;
    private final TelegramService telegramService;

    public AdminRefundApprovalController(
            RefundApprovalService refundApprovalService,
            AdminAfterSalesService adminAfterSalesService,
            @Qualifier("refundTelegramService") TelegramService telegramService
    ) {
        this.refundApprovalService = refundApprovalService;
        this.adminAfterSalesService = adminAfterSalesService;
        this.telegramService = telegramService;
    }

    // Gợi ý số tiền tối đa được hoàn
    @GetMapping("/{id}/refund-preview")
    public ApiResponse<AdminRefundPreviewResponse> preview(@PathVariable Long id) {
        return ApiResponse.success(
                "Lấy gợi ý hoàn tiền thành công",
                refundApprovalService.preview(id)
        );
    }

    // ADMIN nhập thông tin chuyển khoản, gửi quản lý duyệt
    @PutMapping("/{id}/refund-info")
    public ApiResponse<AdminAfterSalesRequestResponse> submitRefundInfo(
            @PathVariable Long id,
            @Valid @RequestBody AdminSubmitRefundInfoRequest request,
            Authentication authentication
    ) {
        // 1. Lưu DB (transaction riêng)
        refundApprovalService.submitRefundInfo(id, authentication.getName(), request);

        // 2. Gửi Telegram sau khi đã lưu: lỗi thì vẫn giữ dữ liệu, ADMIN bấm gửi lại
        String message = sendTelegram(id);

        return ApiResponse.success(message, adminAfterSalesService.getReturnDetail(id));
    }

    // Gửi lại tin duyệt (Telegram lỗi lần trước / quản lý lỡ xóa tin)
    @PostMapping("/{id}/refund-telegram")
    public ApiResponse<AdminAfterSalesRequestResponse> resendTelegram(@PathVariable Long id) {
        String message = sendTelegram(id);
        return ApiResponse.success(message, adminAfterSalesService.getReturnDetail(id));
    }

    private String sendTelegram(Long id) {
        SentMessage sent;

        try {
            sent = refundApprovalService.sendApprovalMessage(id);
        } catch (Exception ex) {
            log.warn("Gửi Telegram duyệt hoàn tiền thất bại cho request {}: {}", id, ex.getMessage());
            return "Đã lưu thông tin hoàn tiền nhưng CHƯA gửi được Telegram: "
                    + ex.getMessage() + ". Vui lòng bấm \"Gửi lại Telegram\".";
        }

        // Tin cũ không còn hiệu lực: gỡ nút để quản lý không bấm nhầm
        if (sent.oldMessageId() != null && sent.oldChatId() != null) {
            try {
                telegramService.editHtml(
                        sent.oldChatId(),
                        sent.oldMessageId(),
                        RefundApprovalService.supersededText(),
                        List.of()
                );
            } catch (Exception ex) {
                log.debug("Không sửa được tin Telegram cũ: {}", ex.getMessage());
            }
        }

        return "Đã gửi đề nghị hoàn tiền cho quản lý duyệt qua Telegram";
    }
}
