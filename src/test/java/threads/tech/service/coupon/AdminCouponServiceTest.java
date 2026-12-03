package threads.tech.service.coupon;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminCouponServiceTest {
    @Mock
    CouponRepository couponRepository;
    @Mock
    CouponUsageRepository couponUsageRepository;
    @Spy
    CouponMapper couponMapper = Mappers.getMapper(CouponMapper.class);
    @InjectMocks
    AdminCouponService adminCouponService;

    @Test
    void createsCouponWithNormalizedCodeAndZeroUsage() {
        CouponRequest request = validRequest();
        when(couponRepository.existsByCodeIgnoreCase("SUMMER10")).thenReturn(false);
        when(couponRepository.save(any(Coupon.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = adminCouponService.createCoupon(request);

        assertEquals("SUMMER10", response.getCode());
        assertEquals(0, response.getUsageCount());
        assertEquals(20, response.getRemainingUsage());
        verify(couponRepository).save(any(Coupon.class));
    }

    @Test
    void rejectsPercentageDiscountAboveOneHundred() {
        CouponRequest request = validRequest();
        request.setDiscountValue(new BigDecimal("100.01"));

        assertThrows(BusinessException.class, () -> adminCouponService.createCoupon(request));
        verify(couponRepository, never()).save(any(Coupon.class));
    }

    @Test
    void refusesDeletingCouponThatHasUsageHistory() {
        Coupon coupon = Coupon.builder().code("USED").usageCount(1).build();
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));
        when(couponUsageRepository.existsByCoupon_Id(7L)).thenReturn(true);

        assertThrows(BusinessException.class, () -> adminCouponService.deleteCoupon(7L));
        verify(couponRepository, never()).delete(any(Coupon.class));
    }

    @Test
    void updatePreservesUsageCountAndReturnsUpdatedCoupon() {
        Coupon coupon = Coupon.builder().code("OLD").usageCount(3).usageLimit(10).build();
        coupon.setId(7L);
        CouponRequest request = validRequest();
        request.setUsageLimit(8);
        when(couponRepository.findById(7L)).thenReturn(Optional.of(coupon));
        when(couponRepository.existsByCodeIgnoreCaseAndIdNot("SUMMER10", 7L)).thenReturn(false);
        when(couponRepository.save(coupon)).thenReturn(coupon);

        var response = adminCouponService.updateCoupon(7L, request);

        assertEquals(3, response.getUsageCount());
        assertEquals(5, response.getRemainingUsage());
        assertEquals("SUMMER10", response.getCode());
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
