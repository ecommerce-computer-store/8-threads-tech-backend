package threads.tech.mapper;

import org.mapstruct.Mapper;
import threads.tech.dto.response.order.ShippingMethodResponse;
import threads.tech.entity.ShippingMethod;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ShippingMethodMapper {

    ShippingMethodResponse toResponse(ShippingMethod method);

    List<ShippingMethodResponse> toResponseList(List<ShippingMethod> methods);
}
