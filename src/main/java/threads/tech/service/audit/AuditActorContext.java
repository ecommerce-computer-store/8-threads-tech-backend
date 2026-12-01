package threads.tech.service.audit;

import threads.tech.entity.User;

public final class AuditActorContext {

    public record AuditActor(Long userId, String email, String fullName, String role) {}

    private static final ThreadLocal<AuditActor> CURRENT = new ThreadLocal<>();

    private AuditActorContext() {}

    public static void set(AuditActor actor) {
        if (actor == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(actor);
        }
    }

    public static void setFromUser(User user) {
        if (user == null) {
            CURRENT.remove();
            return;
        }
        String role = "CUSTOMER";
        if (user.getRoles() != null && !user.getRoles().isEmpty()) {
            boolean isAdmin = user.getRoles().stream()
                    .map(r -> r.resolveRoleCode().toUpperCase())
                    .anyMatch(c -> "ADMIN".equals(c) || "ROLE_ADMIN".equals(c));
            role = isAdmin ? "ADMIN" : "CUSTOMER";
        }
        CURRENT.set(new AuditActor(user.getId(), user.getEmail(), user.getFullName(), role));
    }

    public static AuditActor get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
