
package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import threads.tech.entity.CartItem;
import threads.tech.dto.response.cart.CartItemResponse;

import java.util.List;

@Mapper(componentModel = "spring")
public interface CartItemMapper {

    @Mapping(target = "cartItemId", source = "id")
    @Mapping(target = "productVariantId", source = "productVariant.id")
    @Mapping(target = "price", source = "productVariant.price")
    @Mapping(
            target = "totalPrice",
            expression = "java(cartItem.getProductVariant().getPrice()"
                    + ".multiply(java.math.BigDecimal.valueOf(cartItem.getQuantity())))"
    )
    CartItemResponse toResponse(CartItem cartItem);

    List<CartItemResponse> toResponseList(List<CartItem> cartItems);
}
