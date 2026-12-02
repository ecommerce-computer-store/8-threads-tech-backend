package threads.tech.service.audit;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.common.api.PageResponse;
import threads.tech.entity.AuditLog;
import threads.tech.entity.User;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.repository.AuditLogRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.admin.AdminNotificationService;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AuditService {

    private static final int SUSPICIOUS_LIMIT = 3;
    private static final DateTimeFormatter LOG_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final ChatClient chatClient;
    private final AdminNotificationService adminNotificationService;

    public AuditService(
            AuditLogRepository auditLogRepository,
            UserRepository userRepository,
            @Qualifier("auditChatClient") ChatClient chatClient,
            AdminNotificationService adminNotificationService
    ) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.chatClient = chatClient;
        this.adminNotificationService = adminNotificationService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(User user, String module, String action, String status, boolean suspicious, String details) {
        log(user, module, action, status, suspicious,
                user != null ? "users" : null,
                user != null && user.getId() != null ? String.valueOf(user.getId()) : null,
                details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(
            User user,
            String module,
            String action,
            String status,
            boolean suspicious,
            String targetTable,
            String targetId,
            String details
    ) {
        AuditLog entry = AuditLog.builder()
                .userId(user != null ? user.getId() : null)
                .actorEmail(user != null ? user.getEmail() : null)
                .actorName(user != null ? user.getFullName() : "Khách")
                .actorRole(resolveActorRole(user))
                .module(module)
                .action(action)
                .status(status)
                .suspicious(suspicious)
                .targetTable(targetTable)
                .targetId(targetId)
                .details(details)
                .build();

        if (suspicious && user != null) {
            int next = user.getSuspiciousCount() + 1;
            if (next >= SUSPICIOUS_LIMIT) {
                user.setSuspiciousCount(0);
                var recent = auditLogRepository.findTop20ByUserIdOrderByCreatedAtDesc(user.getId());
                String logsText = format(entry) + "\n" + recent.stream().map(this::format).collect(Collectors.joining("\n"));
                entry.setAiExplanation(askAi("Giải thích ngắn gọn bằng tiếng Việt (định dạng Markdown) hành vi bất thường của khách hàng " + user.getEmail() + ", nêu rõ thời gian xảy ra:\n" + logsText));
            } else {
                user.setSuspiciousCount(next);
            }
            userRepository.save(user);
        }
        AuditLog saved = auditLogRepository.save(entry);
        if (suspicious) {
            adminNotificationService.notifySuspiciousAudit(saved);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLog> getLogs(int page, int size, String search, String module, String status, boolean suspiciousOnly) {
        Page<AuditLog> p = auditLogRepository.search(like(search), blankToNull(module), blankToNull(status), suspiciousOnly, PageRequest.of(page, size));
        return PageResponse.<AuditLog>builder()
                .content(p.getContent())
                .pageNumber(p.getNumber())
                .pageSize(p.getSize())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .last(p.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public AuditLog getLogById(Long id) {
        return auditLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhật kí #" + id));
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getStats() {
        return Map.of(
                "total", auditLogRepository.count(),
                "success", auditLogRepository.countByStatus("SUCCESS"),
                "warning", auditLogRepository.countByStatus("WARNING"),
                "failed", auditLogRepository.countByStatus("FAILED"),
                "suspicious", auditLogRepository.countBySuspiciousTrue()
        );
    }

    @Transactional(readOnly = true)
    public String summarize(String search, String module, String status, boolean suspiciousOnly) {
        List<AuditLog> logs = auditLogRepository
                .search(like(search), blankToNull(module), blankToNull(status), suspiciousOnly, PageRequest.of(0, 50))
                .getContent();
        if (logs.isEmpty()) {
            return "Không có nhật kí nào để tóm tắt.";
        }
        String text = logs.stream().map(this::format).collect(Collectors.joining("\n"));
        return askAi("Tóm tắt ngắn gọn bằng tiếng Việt (định dạng Markdown) các nhật kí hoạt động sau, luôn nêu rõ thời gian (ngày và giờ) của các sự kiện chính và chỉ ra rủi ro (nếu có):\n" + text);
    }

    private String askAi(String prompt) {
        try {
            String res = chatClient.prompt().user(prompt).call().content();
            return (res == null || res.isBlank()) ? "AI không trả về nội dung." : res.trim();
        } catch (Exception e) {
            return "Lỗi gọi AI: " + e.getMessage();
        }
    }

    private String format(AuditLog l) {
        String target = l.getTargetTable() != null
                ? l.getTargetTable() + (l.getTargetId() != null ? "#" + l.getTargetId() : "")
                : "-";
        LocalDateTime time = l.getCreatedAt() != null ? l.getCreatedAt() : LocalDateTime.now();
        return "[%s] %s (%s) | %s | %s (%s) | target=%s | suspicious=%s | %s".formatted(
                time.format(LOG_TIME_FORMATTER), l.getActorEmail(), l.getActorRole(), l.getModule(), l.getAction(), l.getStatus(), target, l.isSuspicious(), l.getDetails());
    }

    private String resolveActorRole(User user) {
        if (user == null || user.getRoles() == null || user.getRoles().isEmpty()) {
            return user == null ? "GUEST" : "CUSTOMER";
        }
        boolean isAdmin = user.getRoles().stream()
                .map(r -> r.resolveRoleCode().toUpperCase())
                .anyMatch(c -> "ADMIN".equals(c) || "ROLE_ADMIN".equals(c));
        return isAdmin ? "ADMIN" : "CUSTOMER";
    }

    private String blankToNull(String v) {
        return (v == null || v.isBlank()) ? null : v.trim();
    }

    private String like(String v) {
        return (v == null || v.isBlank()) ? null : "%" + v.trim().toLowerCase() + "%";
    }
}
