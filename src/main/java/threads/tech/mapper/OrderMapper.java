package threads.tech.mapper;

import org.mapstruct.*;
import threads.tech.dto.response.user.UserOrderResponse;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;

import java.util.List;
import java.util.stream.Collectors;

@Mapper(
        componentModel = "spring",
        builder = @Builder(disableBuilder = true)
)
public interface OrderMapper {

    // Order + danh sách OrderItem -> UserOrderResponse
    // Order không có collection items nên service phải truyền danh sách item vào
    default UserOrderResponse toResponse(Order order, List<OrderItem> items) {
        if (order == null) {
            return null;
        }
        UserOrderResponse response = toResponseWithoutItems(order);
        response.setItems(toItemSummaries(items));
        response.setTotalQuantity(
                items.stream().mapToInt(OrderItem::getQuantity).sum()
        );
        return response;
    }

    @Mapping(target = "statusLabel", source = "status", qualifiedByName = "orderStatusLabel")
    @Mapping(target = "deliveryAddress", expression = "java(formatDeliveryAddress(order))")
    @Mapping(target = "totalQuantity", ignore = true)
    @Mapping(target = "items", ignore = true)
    @Mapping(target = "canCancel", ignore = true)
    @Mapping(target = "canPay", ignore = true)
    @Mapping(target = "received", ignore = true)
    @Mapping(target = "canConfirmReceived", ignore = true)
    @Mapping(target = "autoReceiveAt", ignore = true)
    UserOrderResponse toResponseWithoutItems(Order order);

    @Mapping(target = "productId", source = "product.id")
    UserOrderResponse.OrderItemSummary toItemSummary(OrderItem item);

    List<UserOrderResponse.OrderItemSummary> toItemSummaries(List<OrderItem> items);

    // ===== Helper =====

    static String deliveryAddressOf(Order order) {
        if (order == null) {
            return null;
        }
        return java.util.stream.Stream.of(
                        order.getAddressLine(), order.getWard(), order.getDistrict(), order.getProvince())
                .filter(s -> s != null && !s.isBlank())
                .collect(Collectors.joining(", "));
    }

    // MapStruct dùng trong @Mapping(expression = "java(formatDeliveryAddress(order))")
    default String formatDeliveryAddress(Order order) {
        return deliveryAddressOf(order);
    }

    @Named("orderStatusLabel")
    default String orderStatusLabel(String status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case "PENDING_PAYMENT" -> "Chờ thanh toán";
            case "PENDING" -> "Chờ xác nhận";
            case "CONFIRMED" -> "Đang xử lý";
            case "SHIPPING" -> "Đang giao hàng";
            case "DELIVERED" -> "Hoàn thành";
            case "CANCELLED" -> "Đã hủy";
            default -> status;
        };
    }
}