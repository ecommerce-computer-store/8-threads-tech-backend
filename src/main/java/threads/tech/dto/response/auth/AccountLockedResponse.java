package threads.tech.dto.response.auth;

/** Dữ liệu trả kèm lỗi 403 khi đăng nhập vào tài khoản bị khóa. */
public record AccountLockedResponse(
        String code,          // luôn là "ACCOUNT_LOCKED" để FE nhận diện
        String reason,        // null nếu admin không ghi lý do
        String supportEmail
) {}