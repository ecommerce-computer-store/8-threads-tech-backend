package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import threads.tech.dto.response.admin.AdminCustomerResponse;
import threads.tech.entity.User;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper(componentModel = "spring", imports = BigDecimal.class)
public interface AdminCustomerMapper {

    /** Số liệu đơn hàng gộp theo khách (service tự tính từ repository). */
    record OrderAgg(long count, BigDecimal spend, LocalDateTime lastPurchaseAt) {
    }

    @Mapping(target = "id", source = "user.id")
    @Mapping(target = "numericId", expression = "java(numericId(user.getId()))")
    @Mapping(target = "orders", expression = "java(agg != null ? agg.count() : 0L)")
    @Mapping(target = "spend", expression = "java(agg != null ? agg.spend() : BigDecimal.ZERO)")
    @Mapping(target = "lastPurchaseAt", expression = "java(agg != null ? agg.lastPurchaseAt() : null)")
    @Mapping(target = "lastOrder", source = "lastOrderCode")
    AdminCustomerResponse toResponse(User user, OrderAgg agg, String lastOrderCode);

    default String numericId(Long userId) {
        return String.format("#KH-%04d", userId);
    }
}
