package threads.tech.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

@Getter
public class CustomUserPrincipal extends User {

    private final Long userId;
    private final String fullName;
    private final String primaryRole;

    public CustomUserPrincipal(
            Long userId,
            String email,
            String fullName,
            String primaryRole,
            String password,
            boolean enabled,
            Collection<? extends GrantedAuthority> authorities
    ) {
        super(email, password, enabled, true, true, true, authorities);
        this.userId = userId;
        this.fullName = fullName;
        this.primaryRole = primaryRole;
    }
}
