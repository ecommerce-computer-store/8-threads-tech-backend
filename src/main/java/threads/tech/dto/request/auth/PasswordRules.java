package threads.tech.dto.request.auth;

/** Một chỗ duy nhất cho quy tắc mật khẩu mới, khớp với kiểm tra ở FE. */
public final class PasswordRules {

    private PasswordRules() {
    }

    /** Ít nhất 8 ký tự, có chữ hoa, chữ thường và chữ số */
    public static final String PATTERN = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$";

    public static final String MESSAGE =
            "Mật khẩu phải có ít nhất 8 ký tự, gồm chữ hoa, chữ thường và chữ số";
}