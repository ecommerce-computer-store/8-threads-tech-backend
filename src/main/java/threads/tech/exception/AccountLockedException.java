package threads.tech.exception;

import lombok.Getter;

/**
 * Tài khoản bị khóa. Mang theo lý do để FE hiển thị.
 * Chỉ ném SAU KHI đã xác minh đúng chủ tài khoản (đúng mật khẩu hoặc Google đã xác minh),
 * để người chỉ biết email không xem được lý do khóa.
 */
@Getter
public class AccountLockedException extends BusinessException {

    private final String reason;

    public AccountLockedException(String reason) {
        super(ErrorCode.ACCOUNT_LOCKED, buildMessage(reason));
        this.reason = reason == null || reason.isBlank() ? null : reason.trim();
    }

    private static String buildMessage(String reason) {
        return reason == null || reason.isBlank()
                ? "Tài khoản của bạn đã bị khóa."
                : "Tài khoản của bạn đã bị khóa. Lý do: " + reason.trim();
    }
}