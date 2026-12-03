package threads.tech.service.coupon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import threads.tech.dto.request.coupon.CouponRequest;
import threads.tech.entity.Coupon;
import threads.tech.exception.BusinessException;
import threads.tech.mapper.CouponMapper;
import threads.tech.repository.CouponRepository;
import threads.tech.repository.CouponUsageRepository;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminCouponBoundaryTest {
    @Mock
    CouponRepository couponRepository;
    @Spy
    CouponMapper couponMapper = Mappers.getMapper(CouponMapper.class);
    @Mock
    CouponUsageRepository couponUsageRepository;
    @InjectMocks
    AdminCouponService adminCouponService;

    @Test
    void percentageDiscountAtMaximum100IsAccepted() {
        CouponRequest request = validRequest();
        request.setDiscountValue(new BigDecimal("100"));
        allowCreate(request);

        assertDoesNotThrow(() -> adminCouponService.createCoupon(request));
    }

    @Test
    void percentageDiscountAboveMaximum100IsRejected() {
        CouponRequest request = validRequest();
        request.setDiscountValue(new BigDecimal("100.01"));

        assertThrows(BusinessException.class, () -> adminCouponService.createCoupon(request));
        verify(couponRepository, never()).save(any(Coupon.class));
    }

    @Test
    void fixedDiscountAbove100BelongsToAcceptedFixedDiscountClass() {
        CouponRequest request = validRequest();
        request.setDiscountType("FIXED");
        request.setDiscountValue(new BigDecimal("100.01"));
        allowCreate(request);

        assertDoesNotThrow(() -> adminCouponService.createCoupon(request));
    }

    @Test
    void equalStartAndExpiryAreRejectedAtDateBoundary() {
        CouponRequest request = validRequest();
        request.setStartsAt(LocalDateTime.now().plusDays(1));
        request.setExpiresAt(request.getStartsAt());

        assertThrows(BusinessException.class, () -> adminCouponService.createCoupon(request));
        verify(couponRepository, never()).save(any(Coupon.class));
    }

    @Test
    void startImmediatelyBeforeExpiryIsAccepted() {
        CouponRequest request = validRequest();
        request.setStartsAt(LocalDateTime.now().plusDays(1));
        request.setExpiresAt(request.getStartsAt().plusSeconds(1));
        allowCreate(request);

        assertDoesNotThrow(() -> adminCouponService.createCoupon(request));
    }

    @Test
    void usageLimitEqualToCurrentUsageIsAccepted() {
        Coupon coupon = Coupon.builder().code("OLD").usageCount(3).usageLimit(10).build();
        coupon.setId(7L);
        CouponRequest request = validRequest();
        request.setUsageLimit(3);
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));
        when(couponRepository.existsByCodeIgnoreCaseAndIdNot("SUMMER10", 7L)).thenReturn(false);
        when(couponRepository.save(coupon)).thenReturn(coupon);

        assertDoesNotThrow(() -> adminCouponService.updateCoupon(7L, request));
    }

    @Test
    void usageLimitBelowCurrentUsageIsRejectedAtBoundary() {
        Coupon coupon = Coupon.builder().code("OLD").usageCount(3).usageLimit(10).build();
        coupon.setId(7L);
        CouponRequest request = validRequest();
        request.setUsageLimit(2);
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));

        assertThrows(BusinessException.class, () -> adminCouponService.updateCoupon(7L, request));
        verify(couponRepository, never()).save(any(Coupon.class));
    }

    @Test
    void normalizedCodeAtMaximumLength50IsAccepted() {
        CouponRequest request = validRequest();
        request.setCode("a".repeat(50));
        allowCreate(request);

        var response = adminCouponService.createCoupon(request);

        assertEquals(50, response.getCode().length());
    }

    @Test
    void normalizedCodeLength51IsRejected() {
        CouponRequest request = validRequest();
        request.setCode("a".repeat(51));

        assertThrows(BusinessException.class, () -> adminCouponService.createCoupon(request));
        verify(couponRepository, never()).save(any(Coupon.class));
    }

    @Test
    void pageSizeAtMinimumOneIsAccepted() {
        when(couponRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        assertDoesNotThrow(() -> adminCouponService.getCoupons(0, 1, null, null, null, null));
    }

    @Test
    void pageSizeAtMaximum100IsAccepted() {
        when(couponRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        assertDoesNotThrow(() -> adminCouponService.getCoupons(0, 100, null, null, null, null));
    }

    @Test
    void pageSizeZeroIsRejectedBelowBoundary() {
        assertThrows(BusinessException.class,
                () -> adminCouponService.getCoupons(0, 0, null, null, null, null));
        verify(couponRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void pageSize101IsRejectedAboveBoundary() {
        assertThrows(BusinessException.class,
                () -> adminCouponService.getCoupons(0, 101, null, null, null, null));
        verify(couponRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void negativePageIsRejectedBelowBoundary() {
        assertThrows(BusinessException.class,
                () -> adminCouponService.getCoupons(-1, 10, null, null, null, null));
        verify(couponRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    private void allowCreate(CouponRequest request) {
        String normalizedCode = request.getCode().trim().toUpperCase();
        when(couponRepository.existsByCodeIgnoreCase(normalizedCode)).thenReturn(false);
        when(couponRepository.save(any(Coupon.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private CouponRequest validRequest() {
        CouponRequest request = new CouponRequest();
        request.setCode(" summer10 ");
        request.setName("Summer deal");
        request.setDiscountType("PERCENTAGE");
        request.setDiscountValue(new BigDecimal("10"));
        request.setMinOrderValue(BigDecimal.ZERO);
        request.setUsageLimit(20);
        request.setPerUserUsageLimit(1);
        request.setStartsAt(LocalDateTime.now().plusDays(1));
        request.setExpiresAt(LocalDateTime.now().plusDays(30));
        request.setStatus("ACTIVE");
        return request;
    }
}
