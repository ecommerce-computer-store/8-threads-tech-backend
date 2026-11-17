package threads.tech.service;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import threads.tech.entity.User;
import threads.tech.entity.Role;
import threads.tech.entity.UserSession;
import threads.tech.entity.EmailOtp;

import threads.tech.repository.UserRepository;
import threads.tech.repository.RoleRepository;
import threads.tech.repository.UserSessionRepository;
import threads.tech.repository.EmailOtpRepository;

import threads.tech.dto.request.auth.RegisterRequest;
import threads.tech.dto.request.auth.LoginRequest;
import threads.tech.dto.request.auth.VerifyOtpRequest;
import threads.tech.dto.response.auth.AuthResponse;
import threads.tech.dto.response.UserProfileResponse;

import threads.tech.security.JwtService;

import threads.tech.exception.*;

import java.time.LocalDateTime;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserSessionRepository sessionRepository;
    private final EmailOtpRepository otpRepository;

    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    private final JwtService jwtService;
    private final EmailService emailService;

    private final SecureRandom random = new SecureRandom();

    // UC01: Đăng ký
    @Transactional
    public void register(RegisterRequest request) {

        String email = request.getEmail()
                .trim()
                .toLowerCase();

        Optional<User> existingUserOpt = userRepository.findByEmailIgnoreCase(email);
        if (existingUserOpt.isPresent()) {
            User existingUser = existingUserOpt.get();
            // Nếu tài khoản đang ở trạng thái PENDING (chưa xác thực OTP), cập nhật thông tin và gửi lại OTP
            if ("PENDING".equals(existingUser.getStatus())) {
                existingUser.setFullName(request.getFullName());
                existingUser.setPasswordHash(
                        passwordEncoder.encode(request.getPassword())
                );
                userRepository.save(existingUser);
                sendOtp(existingUser);
                return;
            }

            throw new BusinessException(
                    ErrorCode.EMAIL_ALREADY_EXISTS
            );
        }

        Role role = roleRepository.findByCode("CUSTOMER")
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Không tìm thấy quyền CUSTOMER"
                        )
                );

        User user = new User();

        user.setFullName(request.getFullName());
        user.setEmail(email);
        user.setPasswordHash(
                passwordEncoder.encode(request.getPassword())
        );
        user.setStatus("PENDING");
        user.setRoles(new HashSet<>());
        user.getRoles().add(role);

        userRepository.save(user);

        sendOtp(user);
    }

    // UC01: Xác thực email
    @Transactional
    public void verifyEmail(VerifyOtpRequest request) {

        if (!"REGISTER".equals(request.getPurpose())) {
            throw new BusinessException(
                    ErrorCode.EMAIL_ALREADY_EXISTS
            );
        }

        User user = userRepository
                .findByEmailIgnoreCase(request.getEmail())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Không tìm thấy tài khoản"
                        )
                );

        if (!"PENDING".equals(user.getStatus())) {
            throw new BusinessException(
                    ErrorCode.EMAIL_ALREADY_EXISTS
            );
        }

        EmailOtp otp = findOtp(user, "REGISTER");

        checkOtp(otp, request.getOtp());

        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        user.setStatus("ACTIVE");
        user.setEmailVerifiedAt(LocalDateTime.now());

        userRepository.save(user);
    }

    // UC02: Đăng nhập
    @Transactional
    public AuthResponse login(LoginRequest request) {

        String email = request.getEmail()
                .trim()
                .toLowerCase();

        User user = userRepository
                .findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Email hoặc mật khẩu không chính xác"
                        )
                );

        if ("PENDING".equals(user.getStatus())) {
            throw new BusinessException(
                    ErrorCode.ACCOUNT_NOT_ACTIVATED
            );
        }

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_CREDENTIALS,
                    "Tài khoản của bạn đã bị khóa hoặc không hoạt động"
            );
        }

        // Spring Security xác thực email và mật khẩu
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        email,
                        request.getPassword()
                )
        );

        // Tạo JWT
        String token = jwtService.generateToken(user);

        // Lưu phiên đăng nhập
        UserSession session = new UserSession();

        session.setUser(user);
        session.setTokenJti(jwtService.extractJti(token));
        session.setExpiresAt(
                jwtService.extractExpiration(token)
        );

        sessionRepository.save(session);

        user.setLastLoginAt(LocalDateTime.now());

        return AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .expiresAt(jwtService.extractExpiration(token))
                .user(toResponse(user))
                .build();
    }

    // Gửi lại mã OTP
    @Transactional
    public void resendOtp(String email) {
        String cleanEmail = email.trim().toLowerCase();
        User user = userRepository
                .findByEmailIgnoreCase(cleanEmail)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Không tìm thấy tài khoản với email này"
                        )
                );

        if (!"PENDING".equals(user.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Tài khoản đã được kích hoạt"
            );
        }

        sendOtp(user);
    }

    // Đăng xuất và thu hồi session
    @Transactional
    public void logout(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            return;
        }

        String token = authHeader.startsWith("Bearer ")
                ? authHeader.substring(7)
                : authHeader;

        try {
            String jti = jwtService.extractJti(token);
            String email = jwtService.extractEmail(token);

            if (jti != null && email != null) {
                userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
                    sessionRepository.findByTokenJtiAndUser_Id(jti, user.getId()).ifPresent(session -> {
                        session.setRevokedAt(LocalDateTime.now());
                        sessionRepository.save(session);
                    });
                });
            }
        } catch (Exception ignored) {
        }
    }

    // Tạo và gửi OTP
    private void sendOtp(User user) {

        String otp = String.format(
                "%06d",
                random.nextInt(1000000)
        );

        EmailOtp emailOtp = new EmailOtp();

        emailOtp.setUser(user);
        emailOtp.setPurpose("REGISTER");
        emailOtp.setOtpHash(passwordEncoder.encode(otp));
        emailOtp.setExpiresAt(
                LocalDateTime.now().plusMinutes(5)
        );
        emailOtp.setAttempts(0);

        otpRepository.save(emailOtp);

        emailService.sendOtp(
                user.getEmail(),
                otp,
                "REGISTER"
        );
    }

    // Tìm OTP mới nhất
    private EmailOtp findOtp(User user, String purpose) {

        return otpRepository
                .findTopByUser_IdAndPurposeAndVerifiedAtIsNullOrderByCreatedAtDesc(
                        user.getId(),
                        purpose
                )
                .orElseThrow(() ->
                        new BusinessException(
                                ErrorCode.RESOURCE_NOT_FOUND,
                                "OTP không tồn tại hoặc đã được sử dụng"
                        )
                );
    }

    // Kiểm tra OTP
    private void checkOtp(EmailOtp otp, String inputOtp) {

        if (!otp.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "OTP đã hết hạn"
            );
        }

        if (otp.getAttempts() >= 5) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Bạn đã nhập sai OTP quá 5 lần"
            );
        }

        if (!passwordEncoder.matches(
                inputOtp,
                otp.getOtpHash()
        )) {

            otp.setAttempts(otp.getAttempts() + 1);
            otpRepository.save(otp);

            throw new InvalidRequestException(
                    "OTP không chính xác"
            );
        }
    }

    private UserProfileResponse toResponse(User user) {

        return UserProfileResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .build();
    }
}