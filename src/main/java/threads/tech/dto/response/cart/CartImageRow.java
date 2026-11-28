package threads.tech.dto.response.cart;

/** Một ảnh của sản phẩm, dùng để chọn ảnh hiển thị cho từng dòng giỏ hàng. */
public record CartImageRow(Long productId, Long variantId, String imageUrl, Boolean primary) {}