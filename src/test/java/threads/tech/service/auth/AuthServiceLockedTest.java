package threads.tech.service.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import threads.tech.dto.request.auth.LoginRequest;
import threads.tech.entity.User;
import threads.tech.exception.AccountLockedException;
import threads.tech.repository.UserRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceLockedTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuthenticationManager authenticationManager;

    @InjectMocks AuthService authService;

    private User lockedUser() {
        User u = new User();
        u.setEmail("khach@example.com");
        u.setPasswordHash("$hash");
        u.setStatus("LOCKED");
        u.setLockedReason("Spam đơn hàng ảo");
        return u;
    }

    private LoginRequest login(String password) {
        LoginRequest req = new LoginRequest();
        req.setEmail("khach@example.com");
        req.setPassword(password);
        return req;
    }

    @Test
    void biKhoa_dungMatKhau_traVeLyDo() {
        when(userRepository.findByEmailIgnoreCase("khach@example.com")).thenReturn(Optional.of(lockedUser()));
        when(passwordEncoder.matches("dung-mk", "$hash")).thenReturn(true);

        AccountLockedException ex = assertThrows(AccountLockedException.class,
                () -> authService.login(login("dung-mk")));

        assertEquals("Spam đơn hàng ảo", ex.getReason());
        assertTrue(ex.getMessage().contains("Spam đơn hàng ảo"));
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void biKhoa_saiMatKhau_khongLoLyDo() {
        when(userRepository.findByEmailIgnoreCase("khach@example.com")).thenReturn(Optional.of(lockedUser()));
        when(passwordEncoder.matches("sai-mk", "$hash")).thenReturn(false);

        // Người chỉ biết email không được biết tài khoản bị khóa vì lý do gì
        assertThrows(BadCredentialsException.class, () -> authService.login(login("sai-mk")));
    }
}