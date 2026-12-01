package threads.tech.service.auth;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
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
import threads.tech.dto.request.auth.GoogleLoginRequest;
import threads.tech.dto.request.auth.ChangePasswordRequest;
import threads.tech.dto.request.auth.ResetPasswordRequest;

import threads.tech.mapper.UserMapper;

import threads.tech.security.JwtService;

import threads.tech.exception.*;
import threads.tech.service.EmailService;
import threads.tech.service.audit.AuditActorContext;
import threads.tech.service.audit.AuditService;

import java.time.LocalDateTime;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Base64;
import java.util.Optional;
import java.util.Locale;
import java.util.List;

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
    private final GoogleTokenVerifierService googleTokenVerifierService;
    private final UserMapper userMapper;
    private final AuditService auditService;

    private static final String PURPOSE_REGISTER = "REGISTER";
    private static final String PURPOSE_RESET = "RESET_PASSWORD";
    private static final int RESEND_COOLDOWN_SECONDS = 60;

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
                .or(() -> roleRepository.findById(1L))
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Không tìm thấy quyền CUSTOMER"
                        )
                );

        User user = userMapper.toEntity(request);

        user.setPasswordHash(
                passwordEncoder.encode(request.getPassword())
        );
        user.setRoles(new HashSet<>());
        user.getRoles().add(role);

        userRepository.save(user);
        auditService.log(user, "AUTH", "REGISTER", "SUCCESS", false, "Đăng ký tài khoản mới");

        sendOtp(user);
    }

    // UC01: Xác thực email
    // noRollbackFor: nhập sai OTP vẫn phải lưu số lần sai (attempts), không bị rollback
    @Transactional(noRollbackFor = InvalidRequestException.class)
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
        auditService.log(user, "AUTH", "VERIFY_EMAIL", "SUCCESS", false, "Xác thực email thành công");

        userRepository.save(user);
    }

    // UC02: Đăng nhập bằng Email và Password
    @Transactional
    public AuthResponse login(LoginRequest request) {
        return login(request, false);
    }

    @Transactional
    public AuthResponse adminLogin(LoginRequest request) {
        return login(request, true);
    }

    private AuthResponse login(LoginRequest request, boolean adminOnly) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        User user = userRepository
                .findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.INVALID_CREDENTIALS)
                );

        if ("PENDING".equals(user.getStatus())) {
            throw new BusinessException(
                    ErrorCode.ACCOUNT_NOT_ACTIVATED
            );
        }

        if (isLocked(user)) {
            // Tự so mật khẩu TRƯỚC: sai mật khẩu thì báo chung, không lộ việc bị khóa
            if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
                throw new BadCredentialsException("Email hoặc mật khẩu không chính xác");
            }
            throw new AccountLockedException(user.getLockedReason());
        }

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword())
            );
        } catch (BadCredentialsException ex) {
            auditService.log(user, "AUTH", "LOGIN_FAILED", "FAILED", true, "Nhập sai mật khẩu");
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        List<String> roles = getRoleCodes(user);
        if (adminOnly && !roles.contains("ADMIN")) {
            auditService.log(user, "AUTH", "ADMIN_LOGIN_DENIED", "FAILED", true, "Tài khoản không có quyền quản trị");
            throw new BusinessException(
                    ErrorCode.ACCESS_DENIED,
                    "Tài khoản không có quyền quản trị"
            );
        }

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

        AuditActorContext.setFromUser(user);
        user.setLastLoginAt(LocalDateTime.now());
        auditService.log(
                user,
                "AUTH",
                adminOnly ? "ADMIN_LOGIN" : "LOGIN",
                "SUCCESS",
                false,
                adminOnly ? "Đăng nhập quản trị thành công" : "Đăng nhập thành công"
        );

        var profile = userMapper.toBasicResponse(user);
        profile.setRoles(roles);

        return AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .expiresAt(jwtService.extractExpiration(token))
                .user(profile)
                .roles(roles)
                .build();
    }

    // UC03: Đăng nhập bằng Google
    // Nếu chưa có tài khoản thì tự động đăng ký
    @Transactional
    public AuthResponse googleLogin(GoogleLoginRequest request) {

        // 1. Xác minh Google ID Token
        GoogleTokenVerifierService.GoogleUserInfo googleUser;

        try {
            googleUser = googleTokenVerifierService.verifyToken(
                    request.getIdToken()
            );
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException(
                    "Google ID Token không hợp lệ"
            );
        }

        // 2. Lấy email đã được Google xác minh
        String email = googleUser.email()
                .trim()
                .toLowerCase();

        // 3. Tìm tài khoản trong database
        User user = userRepository
                .findByEmailIgnoreCase(email)
                .orElse(null);

        // 4. Nếu chưa tồn tại thì tự động tạo tài khoản
        if (user == null) {

            // Tìm quyền CUSTOMER
            Role role = roleRepository.findByCode("CUSTOMER")
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Không tìm thấy quyền CUSTOMER"
                            )
                    );

            // Lấy tên từ Google
            String fullName = googleUser.name();

            if (fullName == null || fullName.isBlank()) {
                fullName = email.substring(0, email.indexOf("@"));
            }

            // Tạo mật khẩu ngẫu nhiên
            // Người dùng không cần biết mật khẩu này
            byte[] randomBytes = new byte[32];
            random.nextBytes(randomBytes);

            String randomPassword = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(randomBytes);

            // Khởi tạo tài khoản
            user = new User();

            user.setFullName(fullName);
            user.setEmail(email);

            user.setPasswordHash(
                    passwordEncoder.encode(randomPassword)
            );

            // Google đã xác minh email
            user.setStatus("ACTIVE");
            user.setEmailVerifiedAt(LocalDateTime.now());

            // Gán quyền CUSTOMER
            user.setRoles(new HashSet<>());
            user.getRoles().add(role);

            // Lưu tài khoản mới
            user = userRepository.save(user);
        }

        // 5. Kiểm tra trạng thái tài khoản
        // Tài khoản BLOCKED hoặc INACTIVE không được đăng nhập
        // Google đã xác minh chủ email nên được xem lý do khóa
        if (isLocked(user)) {
            throw new AccountLockedException(user.getLockedReason());
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCOUNT_NOT_ACTIVATED);
        }

        // 6. Tạo JWT bằng JwtService hiện tại
        String token = jwtService.generateToken(user);

        // 7. Tạo session
        UserSession session = new UserSession();

        session.setUser(user);
        session.setTokenJti(jwtService.extractJti(token));
        session.setExpiresAt(
                jwtService.extractExpiration(token)
        );

        // 8. Lưu session vào database
        sessionRepository.save(session);

        // 9. Cập nhật thời gian đăng nhập
        AuditActorContext.setFromUser(user);
        user.setLastLoginAt(LocalDateTime.now());
        auditService.log(user, "AUTH", "GOOGLE_LOGIN", "SUCCESS", false, "Đăng nhập bằng Google");

        // 10. Trả response giống đăng nhập thông thường
        var profile = userMapper.toBasicResponse(user);
        profile.setRoles(getRoleCodes(user));
        return AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .expiresAt(jwtService.extractExpiration(token))
                .user(profile)
                .roles(profile.getRoles())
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

    // ===================== UC04: QUÊN MẬT KHẨU =====================

    /** Bước 1: gửi OTP đặt lại mật khẩu về email */
    @Transactional
    public void forgotPassword(String rawEmail) {
        User user = findUserForReset(rawEmail);

        // Chống spam: mỗi email chỉ được yêu cầu 1 lần / 60 giây
        otpRepository
                .findTopByUser_IdAndPurposeAndVerifiedAtIsNullOrderByCreatedAtDesc(user.getId(), PURPOSE_RESET)
                .filter(last -> last.getCreatedAt() != null
                        && last.getCreatedAt().isAfter(LocalDateTime.now().minusSeconds(RESEND_COOLDOWN_SECONDS)))
                .ifPresent(last -> {
                    throw new BusinessException(
                            ErrorCode.INVALID_REQUEST,
                            "Vui lòng đợi " + RESEND_COOLDOWN_SECONDS + " giây trước khi gửi lại mã"
                    );
                });

        sendOtp(user, PURPOSE_RESET);
    }

    /** Bước 2: kiểm tra OTP để FE mở form mật khẩu mới. Chỉ kiểm tra, KHÔNG đánh dấu đã dùng. */
    @Transactional(noRollbackFor = InvalidRequestException.class)
    public void verifyResetOtp(String rawEmail, String inputOtp) {
        User user = findUserForReset(rawEmail);
        checkOtp(findOtp(user, PURPOSE_RESET), inputOtp);
    }

    /** Bước 3: kiểm tra OTP LẦN NỮA rồi mới đổi mật khẩu */
    @Transactional(noRollbackFor = InvalidRequestException.class)
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new InvalidRequestException("Mật khẩu xác nhận không khớp");
        }

        User user = findUserForReset(request.getEmail());
        EmailOtp otp = findOtp(user, PURPOSE_RESET);
        checkOtp(otp, request.getOtp());

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));

        // Vô hiệu hóa OTP đã dùng (findOtp chỉ lấy OTP có verifiedAt = null)
        otp.setVerifiedAt(LocalDateTime.now());

        // Ai đang đăng nhập bằng mật khẩu cũ (kể cả kẻ gian) đều bị đăng xuất
        sessionRepository.revokeAllByUserId(user.getId(), LocalDateTime.now());
        auditService.log(user, "AUTH", "RESET_PASSWORD", "SUCCESS", false, "Đặt lại mật khẩu qua OTP");
    }

    private User findUserForReset(String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase();

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("Email không tồn tại trong hệ thống"));

        if ("PENDING".equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.ACCOUNT_NOT_ACTIVATED);
        }

        return user;
    }

    // ===================== UC07: ĐỔI MẬT KHẨU =====================

    @Transactional
    public void changePassword(String email, ChangePasswordRequest request) {
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new InvalidRequestException("Mật khẩu xác nhận không khớp");
        }

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản"));

        // matches(mật khẩu gõ vào, hash trong DB): BCrypt tự lấy salt trong hash để so
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            auditService.log(user, "AUTH", "CHANGE_PASSWORD_FAILED", "FAILED", true, "Nhập sai mật khẩu hiện tại khi đổi mật khẩu");
            throw new InvalidRequestException("Mật khẩu hiện tại không đúng");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPasswordHash())) {
            throw new InvalidRequestException("Mật khẩu mới phải khác mật khẩu hiện tại");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));

        // UC07 bước 8: hủy token. Thu hồi mọi phiên, FE đưa người dùng về trang đăng nhập
        sessionRepository.revokeAllByUserId(user.getId(), LocalDateTime.now());
        auditService.log(user, "AUTH", "CHANGE_PASSWORD", "SUCCESS", false, "Đổi mật khẩu thành công");
    }

    // Tạo và gửi OTP đăng ký
    private void sendOtp(User user) {
        sendOtp(user, PURPOSE_REGISTER);
    }

    // Tạo và gửi OTP theo mục đích (REGISTER, RESET_PASSWORD)
    private void sendOtp(User user, String purpose) {

        String otp = String.format(
                "%06d",
                random.nextInt(1000000)
        );

        EmailOtp emailOtp = new EmailOtp();

        emailOtp.setUser(user);
        emailOtp.setPurpose(purpose);
        emailOtp.setOtpHash(passwordEncoder.encode(otp));
        emailOtp.setExpiresAt(
                LocalDateTime.now().plusMinutes(5)
        );
        emailOtp.setAttempts(0);

        otpRepository.save(emailOtp);

        emailService.sendOtp(
                user.getEmail(),
                otp,
                purpose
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

    private List<String> getRoleCodes(User user) {
        return user.getRoles().stream()
                .map(Role::resolveRoleCode)
                .map(role -> role.toUpperCase(Locale.ROOT))
                .map(role -> role.startsWith("ROLE_") ? role.substring(5) : role)
                .sorted()
                .toList();
    }

    /** Mọi trạng thái khác ACTIVE/PENDING đều coi là bị khóa (LOCKED, BLOCKED, INACTIVE...). */
    private static boolean isLocked(User user) {
        return !"ACTIVE".equals(user.getStatus()) && !"PENDING".equals(user.getStatus());
    }
}