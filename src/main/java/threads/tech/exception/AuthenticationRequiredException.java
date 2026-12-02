package threads.tech.exception;

public class AuthenticationRequiredException extends RuntimeException {
    public AuthenticationRequiredException() {
        super("Cần đăng nhập");
    }
}