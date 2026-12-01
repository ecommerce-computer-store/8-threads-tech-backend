
package threads.tech.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import threads.tech.repository.UserSessionRepository;
import threads.tech.service.audit.AuditActorContext;

import java.io.IOException;
import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final UserSessionRepository sessionRepository;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String token = null;

        // 1. Lấy JWT từ Authorization Header
        String header = request.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            token = header.substring(7);
        }

        // 2. Nếu không có Header thì lấy JWT từ Cookie
        if (token == null && request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("access_token".equals(cookie.getName())) {
                    token = cookie.getValue();
                    break;
                }
            }
        }

        // 3. Không có token
        if (token == null || token.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            String email = jwtService.extractEmail(token);
            String jti = jwtService.extractJti(token);

            if (email == null || jti == null) {
                log.warn("JWT thiếu email hoặc JTI");
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            // 4. Kiểm tra session còn hiệu lực
            boolean validSession = sessionRepository
                    .existsByTokenJtiAndRevokedAtIsNullAndExpiresAtAfter(
                            jti,
                            LocalDateTime.now()
                    );

            // 5. Kiểm tra JWT
            if (!validSession || !jwtService.isTokenValid(token, email)) {
                log.warn("JWT không hợp lệ hoặc session đã hết hạn: {}", email);
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            // 6. Tạo Authentication
            if (SecurityContextHolder.getContext().getAuthentication() == null) {

                UserDetails userDetails =
                        userDetailsService.loadUserByUsername(email);

                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                userDetails,
                                null,
                                userDetails.getAuthorities()
                        );

                authentication.setDetails(
                        new WebAuthenticationDetailsSource()
                                .buildDetails(request)
                );

                SecurityContextHolder.getContext()
                        .setAuthentication(authentication);

                if (userDetails instanceof CustomUserPrincipal principal) {
                    AuditActorContext.set(new AuditActorContext.AuditActor(
                            principal.getUserId(),
                            principal.getUsername(),
                            principal.getFullName(),
                            principal.getPrimaryRole()
                    ));
                }

                log.debug("JWT authentication thành công: {}", email);
            }

        } catch (Exception e) {
            log.warn("Lỗi xác thực JWT: {}", e.getMessage());
            SecurityContextHolder.clearContext();
            AuditActorContext.clear();
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            AuditActorContext.clear();
        }
    }
}
