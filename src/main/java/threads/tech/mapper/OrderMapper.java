package threads.tech.mapper;

import org.mapstruct.*;
import threads.tech.dto.response.user.UserOrderResponse;
import threads.tech.entity.Order;
import threads.tech.entity.OrderItem;

import java.util.List;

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
    UserOrderResponse toResponseWithoutItems(Order order);

    @Mapping(target = "productId", source = "product.id")
    UserOrderResponse.OrderItemSummary toItemSummary(OrderItem item);

    List<UserOrderResponse.OrderItemSummary> toItemSummaries(List<OrderItem> items);

    // ===== Helper =====

    default String formatDeliveryAddress(Order order) {
        return String.format(
                "%s, %s, %s, %s",
                order.getAddressLine(),
                order.getWard(),
                order.getDistrict(),
                order.getProvince()
        );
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
