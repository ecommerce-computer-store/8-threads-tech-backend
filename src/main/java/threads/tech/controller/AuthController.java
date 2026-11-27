package threads.tech.controller;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;


import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.auth.*;
import threads.tech.dto.response.auth.AuthResponse;

import threads.tech.service.auth.AuthService;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    // UC01: Đăng ký
    @PostMapping("/register")
    public ResponseEntity<?> register(
            @Valid @RequestBody RegisterRequest request
    ) {

        authService.register(request);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Đăng ký thành công. Vui lòng kiểm tra email để lấy OTP",
                        null
                )
        );
    }

    // UC01: Xác thực OTP
    @PostMapping("/verify-email")
    public ResponseEntity<?> verifyEmail(
            @Valid @RequestBody VerifyOtpRequest request
    ) {

        authService.verifyEmail(request);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Xác thực email thành công",
                        null
                )
        );
    }

    // UC02: Đăng nhập
    @PostMapping("/login")
    public ResponseEntity<?> login(
            @Valid @RequestBody LoginRequest request
    ) {

        AuthResponse result = authService.login(request);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Đăng nhập thành công",
                        result
                )
        );
    }

    @PostMapping("/admin/login")
    public ResponseEntity<ApiResponse<AuthResponse>> adminLogin(
            @Valid @RequestBody LoginRequest request
    ) {
        AuthResponse result = authService.adminLogin(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập quản trị thành công", result));
    }

    // UC03: Đăng nhập bằng Google
    @PostMapping("/google")
    public ResponseEntity<?> googleLogin(
            @Valid @RequestBody GoogleLoginRequest request
    ) {

        AuthResponse result = authService.googleLogin(request);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Đăng nhập bằng Google thành công",
                        result
                )
        );
    }

    // Gửi lại mã OTP
    @PostMapping("/resend-otp")
    public ResponseEntity<?> resendOtp(
            @RequestBody Map<String, String> request
    ) {
        String email = request.get("email");
        if (email == null || email.isBlank()) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("Vui lòng cung cấp email")
            );
        }

        authService.resendOtp(email);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Mã OTP mới đã được gửi vào email của bạn",
                        null
                )
        );
    }

    // UC04 bước 1: gửi OTP đặt lại mật khẩu
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success("Mã OTP đã được gửi tới email của bạn", null));
    }

    // UC04 bước 2: kiểm tra OTP
    @PostMapping("/verify-reset-otp")
    public ResponseEntity<ApiResponse<Void>> verifyResetOtp(
            @Valid @RequestBody VerifyResetOtpRequest request) {
        authService.verifyResetOtp(request.getEmail(), request.getOtp());
        return ResponseEntity.ok(ApiResponse.success("Mã OTP hợp lệ", null));
    }

    // UC04 bước 3: đặt mật khẩu mới
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Đặt lại mật khẩu thành công", null));
    }

    // UC07: đổi mật khẩu (cần đăng nhập)
    @PostMapping("/change-password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.success("Đổi mật khẩu thành công, vui lòng đăng nhập lại", null));
    }

    // Đăng xuất
    @PostMapping("/logout")
    public ResponseEntity<?> logout(
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        authService.logout(authHeader);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Đăng xuất thành công",
                        null
                )
        );
    }
}