package threads.tech.service.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import threads.tech.dto.request.auth.LoginRequest;
import threads.tech.dto.response.UserProfileResponse;
import threads.tech.entity.Role;
import threads.tech.entity.User;
import threads.tech.mapper.UserMapper;
import threads.tech.repository.EmailOtpRepository;
import threads.tech.repository.RoleRepository;
import threads.tech.repository.UserRepository;
import threads.tech.repository.UserSessionRepository;
import threads.tech.security.JwtService;
import threads.tech.service.EmailService;
import threads.tech.service.audit.AuditService;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceAdminLoginTest {
    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private UserSessionRepository sessionRepository;
    @Mock private EmailOtpRepository otpRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtService jwtService;
    @Mock private EmailService emailService;
    @Mock private GoogleTokenVerifierService googleTokenVerifierService;
    @Mock private UserMapper userMapper;
    @Mock private AuditService auditService;

    @InjectMocks private AuthService authService;

    @Test
    void adminLoginReturnsTokenAndRoleForAdmin() {
        User user = activeUserWithRole("ADMIN");
        mockSuccessfulAuthentication(user);

        var response = authService.adminLogin(request());

        assertEquals("jwt-token", response.getAccessToken());
        assertEquals(Set.of("ADMIN"), Set.copyOf(response.getRoles()));
        assertEquals(Set.of("ADMIN"), Set.copyOf(response.getUser().getRoles()));
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void adminLoginNormalizesRoleCodeWithSpringPrefix() {
        User user = activeUserWithRole("ROLE_ADMIN");
        mockSuccessfulAuthentication(user);

        var response = authService.adminLogin(request());

        assertEquals(Set.of("ADMIN"), Set.copyOf(response.getRoles()));
        assertEquals(Set.of("ADMIN"), Set.copyOf(response.getUser().getRoles()));
    }

    @Test
    void adminLoginRejectsCustomerWithoutCreatingSession() {
        User user = activeUserWithRole("CUSTOMER");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        "admin@example.com", null, Set.of()));

        assertThrows(threads.tech.exception.BusinessException.class,
                () -> authService.adminLogin(request()));

        verify(sessionRepository, never()).save(any());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void adminLoginReturnsUnauthorizedForUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.empty());

        var exception = assertThrows(threads.tech.exception.BusinessException.class,
                () -> authService.adminLogin(request()));

        assertEquals(threads.tech.exception.ErrorCode.INVALID_CREDENTIALS, exception.getErrorCode());
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void adminLoginReturnsUnauthorizedForIncorrectPassword() {
        User user = activeUserWithRole("ADMIN");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        var exception = assertThrows(threads.tech.exception.BusinessException.class,
                () -> authService.adminLogin(request()));

        assertEquals(threads.tech.exception.ErrorCode.INVALID_CREDENTIALS, exception.getErrorCode());
        verify(sessionRepository, never()).save(any());
    }

    private void mockSuccessfulAuthentication(User user) {
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        "admin@example.com", null, Set.of()));
        when(jwtService.generateToken(user)).thenReturn("jwt-token");
        when(jwtService.extractJti("jwt-token")).thenReturn("token-jti");
        when(jwtService.extractExpiration("jwt-token")).thenReturn(LocalDateTime.now().plusHours(1));
        when(userMapper.toBasicResponse(user)).thenReturn(UserProfileResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .build());
    }

    private User activeUserWithRole(String roleCode) {
        Role role = Role.builder().code(roleCode).build();
        User user = new User();
        user.setId(42L);
        user.setEmail("admin@example.com");
        user.setPasswordHash("password-hash");
        user.setStatus("ACTIVE");
        user.setRoles(new HashSet<>(Set.of(role)));
        return user;
    }

    private LoginRequest request() {
        LoginRequest request = new LoginRequest();
        request.setEmail(" ADMIN@example.com ");
        request.setPassword("secret");
        return request;
    }
}
