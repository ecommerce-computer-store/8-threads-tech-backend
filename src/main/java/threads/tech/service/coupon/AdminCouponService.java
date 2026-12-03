package threads.tech.service.coupon;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.request.coupon.CouponRequest;
import threads.tech.dto.response.coupon.CouponResponse;
import threads.tech.entity.Coupon;
import threads.tech.exception.BusinessException;
import threads.tech.exception.DuplicateResourceException;
import threads.tech.exception.ErrorCode;
import threads.tech.exception.ResourceNotFoundException;
import threads.tech.mapper.CouponMapper;
import threads.tech.repository.CouponRepository;
import threads.tech.repository.CouponUsageRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminCouponService {
    private static final BigDecimal MAX_COUPON_AMOUNT = new BigDecimal("9999999999999");
    private static final BigDecimal MAX_PERCENTAGE = BigDecimal.valueOf(100);

    private static final Set<String> SORT_FIELDS = Set.of(
            "code", "name", "discountType", "discountValue", "startsAt", "expiresAt",
            "status", "usageCount", "createdAt", "updatedAt");
    private static final Set<String> DISCOUNT_TYPES = Set.of("PERCENTAGE", "FIXED");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "INACTIVE");

    private final CouponMapper couponMapper;
    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;

    public PageResponse<CouponResponse> getCoupons(
            int page, int size, String sortBy, String sortDirection, String search, String status) {
        Pageable pageable = createPageable(page, size, sortBy, sortDirection);
        String normalizedStatus = normalizeOptional(status, STATUSES, "status");
        Page<CouponResponse> result = couponRepository.findAll(
                        buildSpecification(search, normalizedStatus), pageable)
                .map(couponMapper::toResponse);
        return new PageResponse<>(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isLast());
    }

    private Pageable createPageable(int page, int size, String sortBy, String sortDirection) {
        if (page < 0 || size < 1 || size > 100) {
            throw invalidRequest("Trang phải từ 0 trở lên và kích thước trang từ 1 đến 100");
        }

        String field = sortBy == null || sortBy.isBlank() ? "createdAt" : sortBy;
        if (!SORT_FIELDS.contains(field)) {
            throw invalidRequest("sortBy không được hỗ trợ");
        }

        try {
            String direction = sortDirection == null || sortDirection.isBlank() ? "desc" : sortDirection;
            return PageRequest.of(page, size, Sort.by(Sort.Direction.fromString(direction), field));
        } catch (IllegalArgumentException ex) {
            throw invalidRequest("sortDirection chỉ được ASC hoặc DESC");
        }
    }

    public CouponResponse getCoupon(Long id) {
        return couponMapper.toResponse(findCoupon(id));
    }

    @Transactional
    public CouponResponse createCoupon(CouponRequest request) {
        validateRequest(request, 0);
        String code = normalizeCode(request.getCode());
        if (couponRepository.existsByCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Mã khuyến mãi đã tồn tại");
        }

        Coupon coupon = new Coupon();
        applyRequest(coupon, request, code);
        coupon.setUsageCount(0);
        return couponMapper.toResponse(couponRepository.save(coupon));
    }

    @Transactional
    public CouponResponse updateCoupon(Long id, CouponRequest request) {
        Coupon coupon = findCoupon(id);
        validateRequest(request, coupon.getUsageCount());
        String code = normalizeCode(request.getCode());
        if (couponRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateResourceException("Mã khuyến mãi đã tồn tại");
        }

        applyRequest(coupon, request, code);
        return couponMapper.toResponse(couponRepository.save(coupon));
    }

    @Transactional
    public void deleteCoupon(Long id) {
        Coupon coupon = findCoupon(id);
        if (couponUsageRepository.existsByCoupon_Id(id)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE,
                    "Không thể xóa khuyến mãi đã phát sinh lượt sử dụng");
        }
        couponRepository.delete(coupon);
    }

    private static Specification<Coupon> buildSpecification(String search, String status) {
        return (root, query, criteriaBuilder) -> {
            var predicates = new ArrayList<Predicate>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("code")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("name")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(
                                criteriaBuilder.coalesce(root.get("description"), "")), pattern)));
            }
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private void validateRequest(CouponRequest request, int usageCount) {
        String code = normalizeCode(request.getCode());
        if (code.length() < 2 || code.length() > 50 || !code.matches("^[A-Z0-9]+$")) {
            throw invalidRequest("code phải từ 2 đến 50 ký tự và chỉ chứa chữ in hoa A-Z, số 0-9");
        }

        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.length() < 2 || name.length() > 150) {
            throw invalidRequest("Tên chương trình phải từ 2 đến 150 ký tự");
        }
        if (request.getDescription() != null && request.getDescription().trim().length() > 500) {
            throw invalidRequest("Mô tả không được vượt quá 500 ký tự");
        }

        String discountType = normalizeOptional(request.getDiscountType(), DISCOUNT_TYPES, "discountType");
        if (discountType == null) {
            throw invalidRequest("discountType là bắt buộc");
        }
        if (normalizeOptional(request.getStatus(), STATUSES, "status") == null) {
            throw invalidRequest("status là bắt buộc");
        }
        if (request.getDiscountValue() == null || request.getDiscountValue().signum() <= 0) {
            throw invalidRequest("discountValue phải lớn hơn 0");
        }
        if ("PERCENTAGE".equals(discountType)
                && request.getDiscountValue().compareTo(MAX_PERCENTAGE) > 0) {
            throw invalidRequest("discountValue của khuyến mãi phần trăm không được vượt quá 100");
        }
        if ("FIXED".equals(discountType)
                && request.getDiscountValue().compareTo(MAX_COUPON_AMOUNT) > 0) {
            throw invalidRequest("discountValue không được vượt quá 9,999,999,999,999");
        }
        if (request.getMinOrderValue() == null
                || request.getMinOrderValue().signum() < 0
                || request.getMinOrderValue().compareTo(MAX_COUPON_AMOUNT) > 0) {
            throw invalidRequest("minOrderValue phải từ 0 đến 9,999,999,999,999");
        }
        if (request.getMaxDiscountAmount() != null
                && (request.getMaxDiscountAmount().signum() <= 0
                || request.getMaxDiscountAmount().compareTo(MAX_COUPON_AMOUNT) > 0)) {
            throw invalidRequest("maxDiscountAmount phải lớn hơn 0 và tối đa 9,999,999,999,999");
        }
        if (request.getUsageLimit() != null) {
            if (request.getUsageLimit() < 1) {
                throw invalidRequest("usageLimit phải lớn hơn hoặc bằng 1");
            }
            if (request.getUsageLimit() < usageCount) {
                throw invalidRequest("usageLimit không được nhỏ hơn usageCount hiện tại");
            }
        }
        if (request.getPerUserUsageLimit() == null || request.getPerUserUsageLimit() < 1) {
            throw invalidRequest("perUserUsageLimit phải từ 1 trở lên");
        }
        if (request.getUsageLimit() != null
                && request.getPerUserUsageLimit() > request.getUsageLimit()) {
            throw invalidRequest("perUserUsageLimit không được vượt quá usageLimit");
        }
        if (request.getStartsAt() == null || request.getExpiresAt() == null) {
            throw invalidRequest("startsAt và expiresAt là bắt buộc");
        }
        if (!request.getStartsAt().isBefore(request.getExpiresAt())) {
            throw invalidRequest("startsAt phải trước expiresAt");
        }
        if (!request.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw invalidRequest("expiresAt phải ở trong tương lai");
        }
    }

    private static void applyRequest(Coupon coupon, CouponRequest request, String code) {
        coupon.setCode(code);
        coupon.setName(request.getName().trim());
        coupon.setDescription(request.getDescription() == null || request.getDescription().isBlank()
                ? null : request.getDescription().trim());
        coupon.setDiscountType(request.getDiscountType().trim().toUpperCase(Locale.ROOT));
        coupon.setDiscountValue(request.getDiscountValue());
        coupon.setMinOrderValue(request.getMinOrderValue());
        coupon.setMaxDiscountAmount(request.getMaxDiscountAmount());
        coupon.setUsageLimit(request.getUsageLimit());
        coupon.setPerUserUsageLimit(request.getPerUserUsageLimit());
        coupon.setStartsAt(request.getStartsAt());
        coupon.setExpiresAt(request.getExpiresAt());
        coupon.setStatus(request.getStatus().trim().toUpperCase(Locale.ROOT));
    }

    private Coupon findCoupon(Long id) {
        return couponRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khuyến mãi"));
    }

    private static String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeOptional(String value, Set<String> allowed, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw invalidRequest(field + " không hợp lệ");
        }
        return normalized;
    }

    private static BusinessException invalidRequest(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }
}
