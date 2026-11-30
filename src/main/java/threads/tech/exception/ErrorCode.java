package threads.tech.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    // Hệ thống chung
    INTERNAL_SERVER_ERROR("ERR_INTERNAL_500", "Lỗi hệ thống nội bộ", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_REQUEST("ERR_BAD_REQUEST_400", "Yêu cầu không hợp lệ", HttpStatus.BAD_REQUEST),

    // Tài nguyên & Dữ liệu
    RESOURCE_NOT_FOUND("ERR_NOT_FOUND_404", "Không tìm thấy tài nguyên", HttpStatus.NOT_FOUND),
    DUPLICATE_RESOURCE("ERR_CONFLICT_409", "Dữ liệu đã tồn tại", HttpStatus.CONFLICT),
    ACCESS_DENIED("ERR_FORBIDDEN_403", "Bạn không có quyền thực hiện thao tác này", HttpStatus.FORBIDDEN),

    // Người dùng / Xác thực
    USER_NOT_FOUND("ERR_USER_404", "Không tìm thấy người dùng", HttpStatus.NOT_FOUND),
    EMAIL_ALREADY_EXISTS("ERR_USER_CONFLICT_409", "Email đã được sử dụng", HttpStatus.CONFLICT),
    ACCOUNT_NOT_ACTIVATED("ERR_AUTH_403", "Tài khoản chưa được kích hoạt. Vui lòng xác thực mã OTP qua email.", HttpStatus.FORBIDDEN),
    ACCOUNT_LOCKED("ERR_AUTH_LOCKED", "Tài khoản của bạn đã bị khóa", HttpStatus.FORBIDDEN),
    INVALID_CREDENTIALS("ERR_AUTH_401", "Thông tin xác thực không chính xác", HttpStatus.UNAUTHORIZED),

    // Đơn hàng / Thanh toán
    ORDER_NOT_FOUND("ERR_ORDER_404", "Không tìm thấy đơn hàng", HttpStatus.NOT_FOUND),
    INSUFFICIENT_STOCK("ERR_ORDER_STOCK_409", "Sản phẩm không đủ số lượng tồn kho", HttpStatus.CONFLICT),
    ITEM_UNAVAILABLE("ERR_ORDER_ITEM_409", "Sản phẩm không còn khả dụng", HttpStatus.CONFLICT),
    ORDER_NOT_CANCELLABLE("ERR_ORDER_STATE_409", "Đơn hàng không thể hủy ở trạng thái hiện tại", HttpStatus.CONFLICT),
    ORDER_STATUS_TRANSITION_INVALID("ERR_ORDER_TRANSITION_409", "Không thể chuyển trạng thái đơn hàng", HttpStatus.CONFLICT),
    PAYMENT_METHOD_NOT_SUPPORTED("ERR_PAYMENT_400", "Phương thức thanh toán chưa được hỗ trợ", HttpStatus.BAD_REQUEST),
    ORDER_NOT_PAYABLE("ERR_ORDER_PAY_409", "Đơn hàng không thể thanh toán ở trạng thái hiện tại", HttpStatus.CONFLICT),
    PAYMENT_GATEWAY_ERROR("ERR_PAYMENT_502", "Không kết nối được cổng thanh toán", HttpStatus.BAD_GATEWAY),
    IMAGE_UPLOAD_NOT_CONFIGURED("ERR_IMAGE_UPLOAD_503", "Dịch vụ tải ảnh chưa được cấu hình", HttpStatus.SERVICE_UNAVAILABLE),
    IMAGE_UPLOAD_FAILED("ERR_IMAGE_UPLOAD_502", "Không thể tải ảnh lên dịch vụ lưu trữ", HttpStatus.BAD_GATEWAY);

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;

    ErrorCode(String code, String message, HttpStatus httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }
}