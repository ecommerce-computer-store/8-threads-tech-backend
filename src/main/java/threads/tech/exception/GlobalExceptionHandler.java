package threads.tech.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.response.auth.AccountLockedResponse;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // Tài khoản bị khóa: 403 + lý do để FE hiển thị
    @ExceptionHandler(AccountLockedException.class)
    public ResponseEntity<ApiResponse<AccountLockedResponse>> handleAccountLocked(AccountLockedException ex) {
        log.warn("Đăng nhập vào tài khoản bị khóa");
        return ResponseEntity
                .status(ErrorCode.ACCOUNT_LOCKED.getHttpStatus())
                .body(ApiResponse.<AccountLockedResponse>builder()
                        .success(false)
                        .message(ex.getMessage())
                        .data(new AccountLockedResponse("ACCOUNT_LOCKED", ex.getReason(), "hello@8threadtech.vn"))
                        .build());
    }

    // Xử lý lỗi nghiệp vụ
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(
            BusinessException ex) {

        log.warn("Lỗi nghiệp vụ: {}", ex.getMessage());

        ErrorCode errorCode = ex.getErrorCode();

        ApiResponse<Void> response = ApiResponse.error(ex.getMessage());

        return ResponseEntity
                .status(errorCode.getHttpStatus())
                .body(response);
    }

    // Xử lý lỗi validation từ DTO (@Valid)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleValidationExceptions(
            MethodArgumentNotValidException ex) {

        Map<String, String> errors = new HashMap<>();

        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();

            errors.put(fieldName, errorMessage);
        });

        ApiResponse<Map<String, String>> response = ApiResponse
                .<Map<String, String>>builder()
                .success(false)
                .message("Dữ liệu không hợp lệ")
                .data(errors)
                .build();

        return ResponseEntity
                .status(ErrorCode.INVALID_REQUEST.getHttpStatus())
                .body(response);
    }

    // Xử lý lỗi ràng buộc database
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrityException(
            DataIntegrityViolationException ex) {

        log.error("Lỗi ràng buộc database:", ex);

        ApiResponse<Void> response = ApiResponse.error(
                "Dữ liệu đang được sử dụng hoặc đã tồn tại"
        );

        return ResponseEntity
                .status(ErrorCode.DUPLICATE_RESOURCE.getHttpStatus())
                .body(response);
    }

    // Xử lý lỗi đối số không hợp lệ
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgumentException(
            IllegalArgumentException ex) {

        log.warn("Lỗi đối số không hợp lệ: {}", ex.getMessage());

        ApiResponse<Void> response = ApiResponse.error(ex.getMessage());

        return ResponseEntity
                .status(org.springframework.http.HttpStatus.BAD_REQUEST)
                .body(response);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSizeExceeded(
            MaxUploadSizeExceededException ex) {
        return ResponseEntity
                .status(ErrorCode.INVALID_REQUEST.getHttpStatus())
                .body(ApiResponse.error("Dung lượng ảnh tải lên tối đa là 10 MB"));
    }

    // Xử lý lỗi hệ thống
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGlobalException(
            Exception ex) {

        log.error("Lỗi hệ thống:", ex);

        ApiResponse<Void> response = ApiResponse.error(
                ErrorCode.INTERNAL_SERVER_ERROR.getMessage()
        );

        return ResponseEntity
                .status(ErrorCode.INTERNAL_SERVER_ERROR.getHttpStatus())
                .body(response);
    }

    // Sai email/mật khẩu khi đăng nhập: lỗi của người dùng (401), không phải lỗi hệ thống (500)
    @ExceptionHandler(org.springframework.security.authentication.BadCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadCredentials(
            org.springframework.security.authentication.BadCredentialsException ex) {

        log.warn("Đăng nhập thất bại: sai email hoặc mật khẩu");

        return ResponseEntity
                .status(org.springframework.http.HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.error("Email hoặc mật khẩu không chính xác"));
    }
}
