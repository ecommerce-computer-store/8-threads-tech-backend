package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import threads.tech.dto.response.coupon.CouponResponse;
import threads.tech.entity.Coupon;

@Mapper(componentModel = "spring")
public interface CouponMapper {

    @Mapping(target = "remainingUsage", expression = "java(remainingUsage(coupon))")
    CouponResponse toResponse(Coupon coupon);

    /** Số lượt còn lại; null nếu không giới hạn. */
    default Integer remainingUsage(Coupon coupon) {
        return coupon.getUsageLimit() == null
                ? null
                : Math.max(0, coupon.getUsageLimit() - coupon.getUsageCount());
    }
}
