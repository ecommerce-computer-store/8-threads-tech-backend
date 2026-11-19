package threads.tech.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.cart.AddToCartRequest;
import threads.tech.dto.request.cart.UpdateCartItemRequest;
import threads.tech.dto.response.cart.CartItemResponse;
import threads.tech.service.CartService;

import java.util.List;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    // Thêm sản phẩm vào giỏ hàng
    @PostMapping("/items")
    public ResponseEntity<ApiResponse<CartItemResponse>> addToCart(
            @Valid @RequestBody AddToCartRequest request,
            Authentication authentication
    ) {
        CartItemResponse response = cartService.addToCart(
                authentication.getName(),
                request
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Thêm sản phẩm vào giỏ hàng thành công",
                        response
                ));
    }

    // Xem giỏ hàng của người dùng đang đăng nhập
    @GetMapping
    public ResponseEntity<ApiResponse<List<CartItemResponse>>> getCart(
            Authentication authentication
    ) {
        List<CartItemResponse> response = cartService.getCart(
                authentication.getName()
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Lấy giỏ hàng thành công",
                        response
                )
        );
    }

    @PutMapping("/items/{cartItemId}")
    public ResponseEntity<ApiResponse<CartItemResponse>> updateQuantity(
            @PathVariable Long cartItemId,
            @RequestBody UpdateCartItemRequest request,
            Authentication authentication
    ) {
        CartItemResponse result = cartService.updateQuantity(
                authentication.getName(),
                cartItemId,
                request.getQuantity()
        );

        return ResponseEntity.ok(
                ApiResponse.success(result)
        );
    }

    @DeleteMapping("/items/{cartItemId}")
    public ResponseEntity<ApiResponse<Void>> removeItem(
            @PathVariable Long cartItemId,
            Authentication authentication
    ) {
        cartService.removeItem(
                authentication.getName(),
                cartItemId
        );

        return ResponseEntity.ok(
                ApiResponse.success(null)
        );
    }
}