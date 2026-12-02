package threads.tech.service.product;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import threads.tech.entity.Product;
import threads.tech.entity.ProductVariant;
import threads.tech.mapper.ProductMapper;
import threads.tech.mapper.ProductVariantMapper;
import threads.tech.repository.BrandRepository;
import threads.tech.repository.CategoryRepository;
import threads.tech.repository.ProductImageRepository;
import threads.tech.repository.ProductRepository;
import threads.tech.repository.ProductVariantRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceChatbotTest {

    @Mock ProductRepository productRepository;
    @Mock ProductVariantRepository productVariantRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock BrandRepository brandRepository;
    @Mock ProductImageRepository productImageRepository;
    @Mock ProductMapper productMapper;
    @Mock ProductVariantMapper productVariantMapper;

    @InjectMocks ProductService productService;

    @Test
    void emptyKeywordReturnsNoProducts() {
        assertTrue(productService.searchForChatbot(null, 5).isEmpty());
        assertTrue(productService.searchForChatbot("  ", 5).isEmpty());
        verifyNoInteractions(productRepository);
    }

    @Test
    void searchMapsOnlyActiveProductsAndUsesRequestedLimit() {
        Product inStock = product(1L, "ACTIVE",
                variant("ACTIVE", "120.00", 3),
                variant("INACTIVE", "80.00", 100));
        Product outOfStock = product(2L, "ACTIVE", variant("ACTIVE", "50.00", 0));
        Product hidden = product(3L, "INACTIVE", variant("ACTIVE", "20.00", 5));

        when(productRepository.searchActiveByKeyword("laptop", PageRequest.of(0, 2)))
                .thenReturn(List.of(inStock, outOfStock, hidden));

        var results = productService.searchForChatbot(" laptop ", 2);

        assertEquals(2, results.size());
        assertEquals(new BigDecimal("120.00"), results.get(0).price());
        assertEquals(3, results.get(0).stockQuantity());
        assertTrue(results.get(0).inStock());
        assertEquals("/products/1", results.get(0).url());
        assertEquals(0, results.get(1).stockQuantity());
        assertFalse(results.get(1).inStock());
        assertFalse(results.stream().anyMatch(product -> product.id().equals(3L)));
        verify(productRepository).searchActiveByKeyword("laptop", PageRequest.of(0, 2));
    }

    @Test
    void searchPreservesVietnameseDiacriticsInProductData() {
        Product product = Product.builder()
                .name("Bàn phím cơ")
                .status("ACTIVE")
                .specifications(Map.of("switch", "Tiếng Việt có dấu"))
                .variants(new ArrayList<>(List.of(variant("ACTIVE", "120.00", 3))))
                .build();
        product.setId(1L);
        when(productRepository.searchActiveByKeyword("bàn phím", PageRequest.of(0, 5)))
                .thenReturn(List.of(product));

        var result = productService.searchForChatbot("bàn phím", 5).get(0);

        assertEquals("Bàn phím cơ", result.name());
        assertEquals("Tiếng Việt có dấu", result.specifications().get("switch"));
    }

    private Product product(Long id, String status, ProductVariant... variants) {
        Product product = Product.builder()
                .name("Product " + id)
                .status(status)
                .specifications(Map.of("cpu", "Example"))
                .variants(new ArrayList<>(List.of(variants)))
                .build();
        product.setId(id);
        return product;
    }

    private ProductVariant variant(String status, String price, int stock) {
        return ProductVariant.builder()
                .status(status)
                .price(new BigDecimal(price))
                .stockQuantity(stock)
                .build();
    }
}
