package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.cart.AddToCartRequest;
import threads.tech.dto.response.cart.CartItemResponse;
import threads.tech.entity.Cart;
import threads.tech.entity.CartItem;
import threads.tech.entity.ProductVariant;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.exception.InvalidRequestException;
import threads.tech.mapper.CartItemMapper;
import threads.tech.repository.CartItemRepository;
import threads.tech.repository.CartRepository;
import threads.tech.repository.ProductVariantRepository;
import threads.tech.repository.UserRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final ProductVariantRepository productVariantRepository;
    private final CartItemMapper cartItemMapper;

    @Transactional
    public CartItemResponse addToCart(
            String email,
            AddToCartRequest request
    ) {
        // Kiểm tra số lượng
        Integer quantity = request.getQuantity();

        if (quantity == null || quantity <= 0) {
            throw new InvalidRequestException("Số lượng phải lớn hơn 0");
        }

        // Tìm User
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.USER_NOT_FOUND,
                                "Không tìm thấy người dùng"
                        )
                );

        // Tìm ProductVariant
        ProductVariant variant = productVariantRepository
                .findById(request.getProductVariantId())
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.RESOURCE_NOT_FOUND,
                                "Không tìm thấy phiên bản sản phẩm"
                        )
                );

        if (!isSellable(variant)) {
            throw new InvalidRequestException("Sản phẩm hiện không còn bán");
        }

        // Tìm hoặc tạo Cart
        Cart cart = cartRepository.findByUser(user)
                .orElseGet(() -> cartRepository.save(
                        Cart.builder()
                                .user(user)
                                .build()
                ));

        // Lấy CartItem đã có, nếu chưa có thì dùng item mới với số lượng 0
        CartItem cartItem = cartItemRepository
                .findByCartAndProductVariant(cart, variant)
                .orElseGet(() -> CartItem.builder()
                        .cart(cart)
                        .productVariant(variant)
                        .quantity(0)
                        .build()
                );

        // Cộng dồn số lượng và kiểm tra tồn kho
        int newQuantity = cartItem.getQuantity() + quantity;
        int stock = variant.getStockQuantity() == null ? 0 : variant.getStockQuantity();

        if (newQuantity > stock) {
            throw new InvalidRequestException(
                    "Chỉ còn " + stock + " sản phẩm trong kho"
            );
        }

        cartItem.setQuantity(newQuantity);
        cartItem = cartItemRepository.save(cartItem);

        // Entity -> DTO bằng Mapper
        return cartItemMapper.toResponse(cartItem);
    }

    @Transactional(readOnly = true)
    public List<CartItemResponse> getCart(String email) {

        // Tìm User theo email
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.USER_NOT_FOUND
                        )
                );

        // Tìm giỏ hàng của User
        Cart cart = cartRepository.findByUser(user)
                .orElse(null);

        // Nếu chưa có giỏ hàng thì trả về danh sách rỗng
        if (cart == null) {
            return List.of();
        }

        // Lấy danh sách sản phẩm trong giỏ hàng
        List<CartItem> cartItems = cartItemRepository.findAllByCart(cart);

        // Chuyển Entity thành DTO bằng Mapper
        return cartItemMapper.toResponseList(cartItems);
    }

    @Transactional
    public CartItemResponse updateQuantity(
            String email,
            Long cartItemId,
            Integer quantity
    ) {
        // Kiểm tra số lượng
        if (quantity == null || quantity <= 0) {
            throw new InvalidRequestException(
                    "Số lượng phải lớn hơn 0"
            );
        }

        // Tìm User
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng"
                ));

        // Tìm Cart
        Cart cart = cartRepository.findByUser(user)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy giỏ hàng"
                ));

        // Tìm CartItem thuộc giỏ hàng của User
        CartItem cartItem = cartItemRepository
                .findByIdAndCart(cartItemId, cart)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy sản phẩm trong giỏ hàng"
                ));

        // Kiểm tra tồn kho
        ProductVariant variant = cartItem.getProductVariant();

        if (!isSellable(variant)) {
            throw new InvalidRequestException(
                    "Sản phẩm hiện không còn bán"
            );
        }

        Integer stock = variant.getStockQuantity() == null
                ? 0
                : variant.getStockQuantity();

        if (quantity > stock) {
            throw new InvalidRequestException(
                    "Chỉ còn " + stock + " sản phẩm trong kho"
            );
        }

        // Cập nhật số lượng
        cartItem.setQuantity(quantity);

        return cartItemMapper.toResponse(
                cartItemRepository.save(cartItem)
        );
    }

    @Transactional
    public void removeItem(String email, Long cartItemId) {

        // Tìm User
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.USER_NOT_FOUND,
                        "Không tìm thấy người dùng"
                ));

        // Tìm Cart
        Cart cart = cartRepository.findByUser(user)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy giỏ hàng"
                ));

        // Chỉ xóa sản phẩm thuộc giỏ hàng của User
        CartItem cartItem = cartItemRepository
                .findByIdAndCart(cartItemId, cart)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy sản phẩm trong giỏ hàng"
                ));

        cartItemRepository.delete(cartItem);
    }

    private boolean isSellable(ProductVariant variant) {
        return "ACTIVE".equals(variant.getStatus())
                && "ACTIVE".equals(variant.getProduct().getStatus());
    }
}
