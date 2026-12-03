package threads.tech.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import threads.tech.dto.request.category.CategoryRequest;
import threads.tech.dto.request.coupon.CouponRequest;
import threads.tech.dto.request.product.ProductImageRequest;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.request.product.ProductVariantRequest;
import threads.tech.dto.request.user.UserAddressRequest;
import threads.tech.entity.Brand;
import threads.tech.entity.Category;
import threads.tech.entity.Order;
import threads.tech.entity.User;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.mapper.CategoryMapper;
import threads.tech.mapper.CouponMapper;
import threads.tech.mapper.ProductMapper;
import threads.tech.mapper.ProductVariantMapper;
import threads.tech.repository.BrandRepository;
import threads.tech.repository.CategoryRepository;
import threads.tech.repository.CouponRepository;
import threads.tech.repository.CouponUsageRepository;
import threads.tech.repository.OrderRepository;
import threads.tech.repository.ProductImageRepository;
import threads.tech.repository.ProductRepository;
import threads.tech.repository.ProductVariantRepository;
import threads.tech.repository.UserAddressRepository;
import threads.tech.repository.UserRepository;
import threads.tech.service.aftersales.AfterSalesService;
import threads.tech.service.coupon.AdminCouponService;
import threads.tech.service.product.ProductService;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConstraintValidationTest {

    @Mock ProductRepository productRepository;
    @Mock ProductVariantRepository productVariantRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock BrandRepository brandRepository;
    @Mock ProductImageRepository productImageRepository;
    @Mock ProductMapper productMapper;
    @Mock ProductVariantMapper productVariantMapper;
    @InjectMocks ProductService productService;

    @Mock CouponMapper couponMapper;
    @Mock CouponRepository couponRepository;
    @Mock CouponUsageRepository couponUsageRepository;
    @InjectMocks AdminCouponService adminCouponService;

    @Mock CategoryMapper categoryMapper;
    @InjectMocks CategoryService categoryService;

    @Mock UserRepository userRepository;
    @Mock UserAddressRepository addressRepository;
    @InjectMocks UserProfileService userProfileService;

    @Mock OrderRepository orderRepository;
    @InjectMocks AfterSalesService afterSalesService;

    @Test
    void productRejectsInvalidSlugAndInactiveBrandAndBadImageUrl() {
        ProductRequest req = validProductRequest();
        req.setSlug("Invalid_Slug!");
        assertThrows(BusinessException.class, () -> productService.create(req));

        ProductRequest inactiveBrandReq = validProductRequest();
        inactiveBrandReq.setBrandId(5L);
        Brand inactive = Brand.builder().name("B").status("INACTIVE").build();
        when(productRepository.existsBySlug("valid-slug")).thenReturn(false);
        when(productMapper.toEntity(inactiveBrandReq)).thenReturn(new threads.tech.entity.Product());
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(new Category()));
        when(brandRepository.findById(5L)).thenReturn(Optional.of(inactive));
        assertThrows(BusinessException.class, () -> productService.create(inactiveBrandReq));

        ProductRequest badImgReq = validProductRequest();
        ProductImageRequest img = new ProductImageRequest();
        img.setImageUrl("ftp://bad-url");
        badImgReq.setImages(List.of(img));
        when(productMapper.toEntity(badImgReq)).thenReturn(new threads.tech.entity.Product());
        when(productVariantMapper.toEntity(badImgReq.getVariants().get(0))).thenReturn(new threads.tech.entity.ProductVariant());
        assertThrows(BusinessException.class, () -> productService.create(badImgReq));
    }

    @Test
    void variantRejectsBadHexAndCompareAtPriceBelowSellingPrice() {
        ProductRequest req = validProductRequest();
        req.getVariants().get(0).setAttributes(Map.of("color", "Red", "colorHex", "#GGGGGG"));
        when(productRepository.existsBySlug("valid-slug")).thenReturn(false);
        when(productMapper.toEntity(req)).thenReturn(new threads.tech.entity.Product());
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(new Category()));
        assertThrows(BusinessException.class, () -> productService.create(req));

        ProductRequest cmpReq = validProductRequest();
        cmpReq.getVariants().get(0).setCompareAtPrice(new BigDecimal("500"));
        when(productMapper.toEntity(cmpReq)).thenReturn(new threads.tech.entity.Product());
        assertThrows(BusinessException.class, () -> productService.create(cmpReq));
    }

    @Test
    void couponRejectsPerUserLimitAboveTotalLimitAndPastEndDate() {
        CouponRequest req = validCouponRequest();
        req.setUsageLimit(5);
        req.setPerUserUsageLimit(6);
        assertThrows(BusinessException.class, () -> adminCouponService.createCoupon(req));

        CouponRequest pastReq = validCouponRequest();
        pastReq.setStartsAt(LocalDateTime.now().minusDays(2));
        pastReq.setExpiresAt(LocalDateTime.now().minusDays(1));
        assertThrows(BusinessException.class, () -> adminCouponService.createCoupon(pastReq));
    }

    @Test
    void categoryRejectsDuplicateNameAndDeleteWithProductsReturns409() {
        CategoryRequest req = new CategoryRequest();
        req.setName("Keyboards");
        req.setSlug("keyboards");
        when(categoryRepository.existsByNameIgnoreCase("Keyboards")).thenReturn(true);
        BusinessException dup = assertThrows(BusinessException.class, () -> categoryService.create(req));
        assertEquals(ErrorCode.DUPLICATE_RESOURCE, dup.getErrorCode());

        Category cat = new Category();
        cat.setId(3L);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(cat));
        when(productRepository.existsByCategoryId(3L)).thenReturn(true);
        BusinessException del = assertThrows(BusinessException.class, () -> categoryService.delete(3L));
        assertEquals(ErrorCode.DUPLICATE_RESOURCE, del.getErrorCode());
    }

    @Test
    void addressRejectsThirdAddress() {
        User user = new User();
        user.setId(10L);
        when(userRepository.findByEmailIgnoreCase("a@b.com")).thenReturn(Optional.of(user));
        when(addressRepository.countByUser_Id(10L)).thenReturn(2L);
        assertThrows(BusinessException.class, () -> userProfileService.createAddress("a@b.com", new UserAddressRequest()));
    }

    @Test
    void returnRejectsDay8AfterDelivery() {
        User user = new User();
        user.setId(10L);
        Order order = new Order();
        order.setId(99L);
        order.setStatus("DELIVERED");
        order.setDeliveredAt(LocalDateTime.now().minusDays(8));

        ReflectionTestUtils.setField(afterSalesService, "maxImages", 5);
        var req = new threads.tech.dto.request.aftersales.CreateReturnRequest();
        req.setOrderCode("ORD-99");
        req.setOrderItemId(1L);
        req.setQuantity(1);
        req.setReasonCode("DEFECTIVE");
        req.setDescription("Broken");
        req.setImages(List.of(new MockMultipartFile("images", "a.jpg", "image/jpeg", new byte[]{1})));

        when(userRepository.findByEmailIgnoreCase("a@b.com")).thenReturn(Optional.of(user));
        when(orderRepository.findByOrderCodeAndUserIdForUpdate("ORD-99", 10L)).thenReturn(Optional.of(order));

        BusinessException ex = assertThrows(BusinessException.class, () -> afterSalesService.createReturnRequest("a@b.com", req));
        assertEquals(ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }

    private ProductRequest validProductRequest() {
        ProductVariantRequest v = new ProductVariantRequest();
        v.setSku("SKU-01");
        v.setPrice(new BigDecimal("1000"));
        v.setStockQuantity(10);
        v.setStatus("ACTIVE");
        v.setAttributes(Map.of("color", "Black", "colorHex", "#111111"));

        ProductRequest req = new ProductRequest();
        req.setName("Valid Product");
        req.setSlug("valid-slug");
        req.setCategoryId(1L);
        req.setStatus("ACTIVE");
        req.setVariants(List.of(v));
        return req;
    }

    private CouponRequest validCouponRequest() {
        CouponRequest req = new CouponRequest();
        req.setCode("SAVE10");
        req.setName("Save 10%");
        req.setDiscountType("PERCENTAGE");
        req.setDiscountValue(new BigDecimal("10"));
        req.setMinOrderValue(BigDecimal.ZERO);
        req.setPerUserUsageLimit(1);
        req.setStartsAt(LocalDateTime.now().plusHours(1));
        req.setExpiresAt(LocalDateTime.now().plusDays(5));
        req.setStatus("ACTIVE");
        return req;
    }
}
