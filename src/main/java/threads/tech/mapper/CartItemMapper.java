package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import threads.tech.dto.response.cart.CartItemResponse;
import threads.tech.entity.CartItem;
import threads.tech.entity.ProductVariant;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Mapper(componentModel = "spring")
public interface CartItemMapper {

    @Mapping(target = "cartItemId", source = "id")
    @Mapping(target = "productVariantId", source = "productVariant.id")
    @Mapping(target = "price", source = "productVariant.price")
    @Mapping(target = "oldPrice", expression = "java(oldPriceOf(cartItem.getProductVariant()))")
    @Mapping(
            target = "totalPrice",
            expression = "java(cartItem.getProductVariant().getPrice()"
                    + ".multiply(java.math.BigDecimal.valueOf(cartItem.getQuantity())))"
    )
    @Mapping(target = "productId", source = "productVariant.product.id")
    @Mapping(target = "name", source = "productVariant.product.name")
    @Mapping(target = "slug", source = "productVariant.product.slug")
    @Mapping(target = "specs", source = "productVariant.product.shortDescription")
    @Mapping(target = "variantName", source = "productVariant.name")
    @Mapping(target = "sku", source = "productVariant.sku")
    @Mapping(target = "stockQuantity", source = "productVariant.stockQuantity")
    @Mapping(target = "color", expression = "java(colorOf(cartItem.getProductVariant()))")
    @Mapping(target = "switchName", expression = "java(switchOf(cartItem.getProductVariant()))")
    @Mapping(target = "image", ignore = true) // CartService gắn ảnh sau (lấy 1 query cho cả giỏ)
    CartItemResponse toResponse(CartItem cartItem);

    List<CartItemResponse> toResponseList(List<CartItem> cartItems);

    /** Màu lấy từ attributes JSON, không có thì dùng tên biến thể. */
    default String colorOf(ProductVariant v) {
        String color = attr(v, "color");
        return color != null ? color : v.getName();
    }

    /** Bàn phím có "switch", sản phẩm switch thì có "switchType". */
    default String switchOf(ProductVariant v) {
        String sw = attr(v, "switch");
        return sw != null ? sw : attr(v, "switchType");
    }

    /** Chỉ trả giá gốc khi thật sự cao hơn giá bán. */
    default BigDecimal oldPriceOf(ProductVariant v) {
        BigDecimal old = v.getCompareAtPrice();
        return old != null && old.compareTo(v.getPrice()) > 0 ? old : null;
    }

    private static String attr(ProductVariant v, String key) {
        Map<String, Object> attributes = v.getAttributes();
        Object value = attributes == null ? null : attributes.get(key);
        return value == null ? null : value.toString();
    }
}