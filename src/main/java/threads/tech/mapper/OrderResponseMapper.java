package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import threads.tech.dto.response.order.AdminOrderListItemResponse;
import threads.tech.dto.response.order.OrderItemResponse;
import threads.tech.dto.response.order.OrderResponse;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;
import threads.tech.service.order.OrderReceiptPolicy;
import threads.tech.service.payment.PaymentMethods;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Order -> các response dạng builder (OrderResponse, OrderItemResponse, AdminOrderListItemResponse).
 * Tách khỏi OrderMapper vì OrderMapper tắt builder cho UserOrderResponse.
 */
@Mapper(componentModel = "spring", imports = {OrderReceiptPolicy.class, OrderMapper.class})
public interface OrderResponseMapper {

    @Mapping(target = "items", source = "items")
    @Mapping(target = "paymentUrl", ignore = true) // chỉ có ngay sau khi tạo đơn/bấm thanh toán, service tự gắn
    @Mapping(target = "canCancel", expression = "java(\"PENDING\".equals(order.getStatus()))")
    @Mapping(target = "canPay", expression = "java(isPayable(order))")
    @Mapping(target = "statusLabel", expression = "java(OrderReceiptPolicy.statusLabel(order))")
    @Mapping(target = "received", expression = "java(OrderReceiptPolicy.isReceived(order))")
    @Mapping(target = "canConfirmReceived", expression = "java(OrderReceiptPolicy.canConfirmReceived(order))")
    @Mapping(target = "autoReceiveAt", expression = "java(OrderReceiptPolicy.autoReceiveAt(order))")
    @Mapping(target = "deliveryAddress", expression = "java(OrderMapper.deliveryAddressOf(order))")
    OrderResponse toResponse(Order order, List<OrderItem> items);

    @Mapping(target = "productId", source = "product.id")
    @Mapping(target = "productVariantId", source = "productVariant.id")
    OrderItemResponse toItemResponse(OrderItem item);

    AdminOrderListItemResponse toAdminListItem(Order order);

    /** Đơn thanh toán online đang chờ và chưa hết hạn thì khách còn bấm "Thanh toán" được. */
    default boolean isPayable(Order order) {
        return "PENDING_PAYMENT".equals(order.getStatus())
                && PaymentMethods.isOnline(order.getPaymentMethod())
                && order.getPaymentDeadline() != null
                && LocalDateTime.now().isBefore(order.getPaymentDeadline());
    }
}
