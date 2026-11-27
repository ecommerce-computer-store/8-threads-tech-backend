package threads.tech.service.admin;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.request.admin.UpdateCustomerStatusRequest;
import threads.tech.dto.response.admin.AdminCustomerResponse;
import threads.tech.dto.response.admin.AdminCustomerStatsResponse;
import threads.tech.entity.Role;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.exception.InvalidRequestException;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.UserRepository;
import threads.tech.repository.UserSessionRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminCustomerService {

    private static final List<String> REVENUE_STATUSES = List.of("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED");
    private static final BigDecimal VIP_SPEND_THRESHOLD = new BigDecimal("10000000");

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final UserSessionRepository sessionRepository;

    @Transactional(readOnly = true)
    public PageResponse<AdminCustomerResponse> getCustomers(
            int page,
            int size,
            String sortDirection,
            String search,
            String status
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, "id"));

        Specification<User> spec = buildCustomerSpec(search, status);
        Page<User> userPage = userRepository.findAll(spec, pageable);

        List<User> users = userPage.getContent();
        Map<Long, OrderAgg> orderStats = fetchOrderStats(users);
        Map<Long, String> latestOrders = fetchLatestOrderCodes(users);

        List<AdminCustomerResponse> content = users.stream()
                .map(u -> toResponse(u, orderStats.get(u.getId()), latestOrders.get(u.getId())))
                .toList();

        return PageResponse.<AdminCustomerResponse>builder()
                .content(content)
                .pageNumber(userPage.getNumber())
                .pageSize(userPage.getSize())
                .totalElements(userPage.getTotalElements())
                .totalPages(Math.max(userPage.getTotalPages(), 1))
                .last(userPage.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public AdminCustomerStatsResponse getStats() {
        long total = userRepository.countCustomers();
        LocalDateTime startOfMonth = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        long newCustomers = userRepository.countNewCustomersSince(startOfMonth);
        long lockedCustomers = userRepository.countCustomersByStatus("LOCKED");

        long returningCustomers = 0;
        long vipCustomers = 0;
        for (Object[] row : orderRepository.summarizeCustomerOrders(REVENUE_STATUSES)) {
            long orderCount = row[1] == null ? 0 : ((Number) row[1]).longValue();
            BigDecimal spend = row[2] == null ? BigDecimal.ZERO : (BigDecimal) row[2];
            if (orderCount >= 2) {
                returningCustomers++;
            }
            if (spend.compareTo(VIP_SPEND_THRESHOLD) >= 0) {
                vipCustomers++;
            }
        }

        return new AdminCustomerStatsResponse(total, newCustomers, returningCustomers, vipCustomers, lockedCustomers);
    }

    @Transactional(readOnly = true)
    public AdminCustomerResponse getCustomerDetail(Long id) {
        User user = findCustomerOrThrow(id);
        Map<Long, OrderAgg> orderStats = fetchOrderStats(List.of(user));
        Map<Long, String> latestOrders = fetchLatestOrderCodes(List.of(user));
        return toResponse(user, orderStats.get(user.getId()), latestOrders.get(user.getId()));
    }

    @Transactional
    public AdminCustomerResponse updateCustomerStatus(Long id, UpdateCustomerStatusRequest request) {
        User user = findCustomerOrThrow(id);

        String targetStatus = request.getStatus().trim().toUpperCase(Locale.ROOT);
        if (!"ACTIVE".equals(targetStatus) && !"LOCKED".equals(targetStatus)) {
            throw new InvalidRequestException("Trạng thái tài khoản chỉ chấp nhận ACTIVE hoặc LOCKED");
        }

        if ("LOCKED".equals(targetStatus)) {
            String reason = request.getReason() == null ? "" : request.getReason().trim();
            if (reason.isEmpty()) {
                throw new InvalidRequestException("Vui lòng nhập lý do khóa tài khoản");
            }
            user.setStatus("LOCKED");
            user.setLockedReason(reason);
            sessionRepository.revokeAllByUserId(user.getId(), LocalDateTime.now());
        } else {
            user.setStatus("ACTIVE");
            user.setLockedReason(null);
        }

        userRepository.save(user);
        Map<Long, OrderAgg> orderStats = fetchOrderStats(List.of(user));
        Map<Long, String> latestOrders = fetchLatestOrderCodes(List.of(user));
        return toResponse(user, orderStats.get(user.getId()), latestOrders.get(user.getId()));
    }

    private User findCustomerOrThrow(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng"));
        boolean isAdmin = user.getRoles().stream()
                .anyMatch(r -> "ADMIN".equalsIgnoreCase(r.resolveRoleCode()));
        if (isAdmin) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED, "Không thể thao tác tài khoản quản trị tại đây");
        }
        return user;
    }

    private Specification<User> buildCustomerSpec(String search, String status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Chỉ lấy khách hàng (có role_id = 1 hoặc code CUSTOMER, và không có role_id = 2 / ADMIN)
            Subquery<Long> customerSubquery = query.subquery(Long.class);
            Root<User> custRoot = customerSubquery.correlate(root);
            Join<User, Role> custRoleJoin = custRoot.join("roles");
            customerSubquery.select(custRoot.get("id"))
                    .where(cb.or(
                            cb.equal(custRoleJoin.get("id"), 1L),
                            cb.equal(cb.upper(custRoleJoin.get("code")), "CUSTOMER")
                    ));
            predicates.add(cb.exists(customerSubquery));

            Subquery<Long> adminSubquery = query.subquery(Long.class);
            Root<User> subRoot = adminSubquery.correlate(root);
            Join<User, Role> roleJoin = subRoot.join("roles");
            adminSubquery.select(subRoot.get("id"))
                    .where(cb.or(
                            cb.equal(roleJoin.get("id"), 2L),
                            cb.equal(cb.upper(roleJoin.get("code")), "ADMIN")
                    ));
            predicates.add(cb.not(cb.exists(adminSubquery)));

            if (status != null && !status.isBlank() && !"all".equalsIgnoreCase(status)) {
                predicates.add(cb.equal(cb.upper(root.get("status")), status.trim().toUpperCase(Locale.ROOT)));
            }

            if (search != null && !search.isBlank()) {
                String trimmed = search.trim();
                String likePattern = "%" + trimmed.toLowerCase(Locale.ROOT) + "%";
                List<Predicate> searchPredicates = new ArrayList<>();
                searchPredicates.add(cb.like(cb.lower(root.get("fullName")), likePattern));
                searchPredicates.add(cb.like(cb.lower(root.get("email")), likePattern));
                searchPredicates.add(cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), likePattern));

                Long parsedId = tryParseCustomerId(trimmed);
                if (parsedId != null) {
                    searchPredicates.add(cb.equal(root.get("id"), parsedId));
                }
                predicates.add(cb.or(searchPredicates.toArray(new Predicate[0])));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private Long tryParseCustomerId(String raw) {
        String normalized = raw.toUpperCase(Locale.ROOT).replace("#KH-", "").replace("KH-", "").replace("#", "").trim();
        if (normalized.matches("\\d+")) {
            try {
                return Long.parseLong(normalized);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private Map<Long, OrderAgg> fetchOrderStats(List<User> users) {
        Map<Long, OrderAgg> map = new HashMap<>();
        if (users.isEmpty()) return map;
        List<Long> userIds = users.stream().map(User::getId).toList();
        for (Object[] row : orderRepository.summarizeByUserIds(userIds, REVENUE_STATUSES)) {
            Long userId = (Long) row[0];
            long count = row[1] == null ? 0L : ((Number) row[1]).longValue();
            BigDecimal spend = row[2] == null ? BigDecimal.ZERO : (BigDecimal) row[2];
            LocalDateTime lastPurchaseAt = (LocalDateTime) row[3];
            map.put(userId, new OrderAgg(count, spend, lastPurchaseAt));
        }
        return map;
    }

    private Map<Long, String> fetchLatestOrderCodes(List<User> users) {
        Map<Long, String> map = new HashMap<>();
        if (users.isEmpty()) return map;
        List<Long> userIds = users.stream().map(User::getId).toList();
        for (Object[] row : orderRepository.findOrderCodesByUserIdsOrderByCreatedAtDesc(userIds)) {
            Long userId = (Long) row[0];
            String orderCode = (String) row[1];
            map.putIfAbsent(userId, orderCode);
        }
        return map;
    }

    private AdminCustomerResponse toResponse(User user, OrderAgg agg, String lastOrderCode) {
        String numericId = String.format("#KH-%04d", user.getId());
        return new AdminCustomerResponse(
                user.getId(),
                numericId,
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getDateOfBirth(),
                user.getGender(),
                user.getReceiveNewsletter(),
                user.getStatus(),
                user.getEmailVerifiedAt(),
                user.getLockedReason(),
                user.getLastLoginAt(),
                user.getCreatedAt(),
                agg != null ? agg.count() : 0L,
                agg != null ? agg.spend() : BigDecimal.ZERO,
                agg != null ? agg.lastPurchaseAt() : null,
                lastOrderCode
        );
    }

    private record OrderAgg(long count, BigDecimal spend, LocalDateTime lastPurchaseAt) {
    }
}
