package threads.tech.controller.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.common.api.PageResponse;
import threads.tech.entity.AuditLog;
import threads.tech.service.audit.AuditService;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/audit-logs")
@RequiredArgsConstructor
public class AdminAuditController {

    private final AuditService auditService;

    @GetMapping
    public ApiResponse<PageResponse<AuditLog>> getLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "false") boolean suspiciousOnly
    ) {
        return ApiResponse.success(auditService.getLogs(page, size, search, module, status, suspiciousOnly));
    }

    @GetMapping("/{id}")
    public ApiResponse<AuditLog> getLogById(@PathVariable Long id) {
        return ApiResponse.success(auditService.getLogById(id));
    }

    @GetMapping("/stats")
    public ApiResponse<Map<String, Long>> getStats() {
        return ApiResponse.success(auditService.getStats());
    }

    @PostMapping("/summarize")
    public ApiResponse<String> summarize(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "false") boolean suspiciousOnly
    ) {
        return ApiResponse.success(auditService.summarize(search, module, status, suspiciousOnly));
    }
}
