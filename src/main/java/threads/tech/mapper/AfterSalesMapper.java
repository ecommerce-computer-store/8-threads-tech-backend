package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import threads.tech.common.constant.AfterSalesConstants.RefundStatus;
import threads.tech.dto.response.aftersales.AdminAfterSalesRequestResponse;
import threads.tech.dto.response.aftersales.AfterSalesRequestResponse;
import threads.tech.dto.response.aftersales.AfterSalesTimelineResponse;
import threads.tech.entity.AfterSalesAttachment;
import threads.tech.entity.AfterSalesRefund;
import threads.tech.entity.AfterSalesRequest;
import threads.tech.entity.AfterSalesStatusHistory;

@Mapper(componentModel = "spring")
public interface AfterSalesMapper {

    // ===== Khách hàng =====

    @Mapping(target = "orderCode", source = "order.orderCode")
    @Mapping(target = "orderItemId", source = "orderItem.id")
    @Mapping(target = "productName", source = "orderItem.productName")
    @Mapping(target = "imageUrls", source = "attachments")
    AfterSalesRequestResponse toResponse(AfterSalesRequest request);

    // ===== Admin =====

    @Mapping(target = "orderCode", source = "order.orderCode")
    @Mapping(target = "orderItemId", source = "orderItem.id")
    @Mapping(target = "productName", source = "orderItem.productName")
    @Mapping(target = "customerName", source = "user.fullName")
    @Mapping(target = "customerEmail", source = "user.email")
    @Mapping(target = "customerPhone", source = "order.customerPhone")
    @Mapping(target = "imageUrls", source = "attachments")
    @Mapping(target = "approvedByName", source = "approvedBy.fullName")
    // Hoàn tiền
    @Mapping(target = "refundCode", source = "refund.refundCode")
    @Mapping(target = "originalAmount", source = "refund.originalAmount")
    @Mapping(target = "discountAmount", source = "refund.discountAmount")
    @Mapping(target = "shippingRefundAmount", source = "refund.shippingRefundAmount")
    @Mapping(target = "shippingDeductionAmount", source = "refund.shippingDeductionAmount")
    @Mapping(target = "refundAmount", source = "refund.amount")
    @Mapping(target = "refundMethod", source = "refund.method")
    @Mapping(target = "refundStatus", source = "refund.status")
    @Mapping(target = "bankName", source = "refund.bankName")
    @Mapping(target = "bankAccountNumber", source = "refund.bankAccountNumber")
    @Mapping(target = "bankAccountName", source = "refund.bankAccountName")
    // Đổi hàng: sản phẩm cũ
    @Mapping(target = "productSku", source = "orderItem.productSku")
    @Mapping(target = "oldVariantName", source = "orderItem.productVariant.name")
    // Đổi hàng: sản phẩm mới
    @Mapping(target = "targetProductName", source = "exchange.targetVariant.product.name")
    @Mapping(target = "targetVariantId", source = "exchange.targetVariant.id")
    @Mapping(target = "targetVariantName", source = "exchange.targetVariant.name")
    @Mapping(target = "targetVariantSku", source = "exchange.targetVariant.sku")
    @Mapping(target = "oldProductAmount", source = "exchange.oldProductAmount")
    @Mapping(target = "oldVoucherDiscount", source = "exchange.oldVoucherDiscount")
    @Mapping(target = "oldNetAmount", source = "exchange.oldNetAmount")
    @Mapping(target = "newProductAmount", source = "exchange.newProductAmount")
    @Mapping(target = "priceDifference", source = "exchange.priceDifference")
    @Mapping(target = "shippingFee", source = "exchange.shippingFee")
    @Mapping(target = "paymentStatus", source = "exchange.paymentStatus")
    @Mapping(target = "paymentConfirmedAt", source = "exchange.paymentConfirmedAt")
    @Mapping(target = "outboundTrackingCode", source = "exchange.outboundTrackingCode")
    AdminAfterSalesRequestResponse toAdminResponse(AfterSalesRequest request);

    // ===== Timeline của khách =====

    @Mapping(target = "status", source = "refund.status")
    @Mapping(target = "statusLabel", source = "refund.status", qualifiedByName = "refundStatusLabel")
    @Mapping(target = "amount", source = "refund.amount")
    @Mapping(target = "method", source = "refund.method")
    AfterSalesTimelineResponse.RefundInfo toRefundInfo(AfterSalesRefund refund);

    // label phụ thuộc loại yêu cầu và trạng thái nên service tính rồi truyền vào
    @Mapping(target = "status", source = "item.newStatus")
    @Mapping(target = "label", source = "label")
    AfterSalesTimelineResponse.HistoryItem toHistoryItem(AfterSalesStatusHistory item, String label);

    // ===== Helper =====

    default String toUrl(AfterSalesAttachment attachment) {
        return attachment.getUrl();
    }

    @Named("refundStatusLabel")
    default String refundStatusLabel(RefundStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case PENDING -> "Chờ xử lý";
            case PROCESSING -> "Đang hoàn tiền";
            case SUCCESS -> "Đã duyệt hoàn tiền";
            case FAILED -> "Không được duyệt";
        };
    }
}
