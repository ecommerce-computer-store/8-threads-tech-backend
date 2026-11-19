package threads.tech.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.user.UpdateProfileRequest;
import threads.tech.dto.request.user.UserAddressRequest;
import threads.tech.dto.response.user.UserAddressResponse;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.dto.response.user.UserOrderResponse;
import threads.tech.service.UserProfileService;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserProfileService userProfileService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserProfileResponse>> getMyProfile(
            Authentication authentication) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success(userProfileService.getMyProfile(email)));
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse<UserProfileResponse>> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequest request) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success(userProfileService.updateProfile(email, request)));
    }

    // --- Sổ địa chỉ ---
    @GetMapping("/addresses")
    public ResponseEntity<ApiResponse<List<UserAddressResponse>>> getMyAddresses(
            Authentication authentication) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success(userProfileService.getMyAddresses(email)));
    }

    @PostMapping("/addresses")
    public ResponseEntity<ApiResponse<UserAddressResponse>> createAddress(
            Authentication authentication,
            @Valid @RequestBody UserAddressRequest request) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success("Thêm địa chỉ thành công", userProfileService.createAddress(email, request)));
    }

    @PutMapping("/addresses/{id}")
    public ResponseEntity<ApiResponse<UserAddressResponse>> updateAddress(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UserAddressRequest request) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success("Cập nhật địa chỉ thành công", userProfileService.updateAddress(email, id, request)));
    }

    @DeleteMapping("/addresses/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteAddress(
            Authentication authentication,
            @PathVariable Long id) {
        String email = authentication.getName();
        userProfileService.deleteAddress(email, id);
        return ResponseEntity.ok(
                ApiResponse.success("Xóa địa chỉ thành công", null));
    }

    @PutMapping("/addresses/{id}/default")
    public ResponseEntity<ApiResponse<UserAddressResponse>> setDefaultAddress(
            Authentication authentication,
            @PathVariable Long id) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success("Đặt địa chỉ mặc định thành công", userProfileService.setDefaultAddress(email, id)));
    }

    // --- Đơn hàng của người dùng ---
    @GetMapping("/orders")
    public ResponseEntity<ApiResponse<List<UserOrderResponse>>> getMyOrders(
            Authentication authentication) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success(userProfileService.getMyOrders(email)));
    }

    @GetMapping("/orders/{orderCode}")
    public ResponseEntity<ApiResponse<UserOrderResponse>> getOrderDetails(
            Authentication authentication,
            @PathVariable String orderCode) {
        String email = authentication.getName();
        return ResponseEntity.ok(
                ApiResponse.success(userProfileService.getOrderDetails(email, orderCode)));
    }
}
