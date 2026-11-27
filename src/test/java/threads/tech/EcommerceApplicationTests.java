package threads.tech;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import threads.tech.service.product.AdminProductService;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class EcommerceApplicationTests {
    @Autowired
    private AdminProductService adminProductService;

    @Test
    void contextLoads() {
    }

    @Test
    void adminProductListSupportsStockFilters() {
        for (String stockStatus : new String[]{"IN_STOCK", "LOW_STOCK", "OUT_OF_STOCK"}) {
            var response = adminProductService.getProducts(
                    0, 8, "createdAt", "desc", null, null, null, stockStatus);

            assertNotNull(response.getProducts());
            assertNotNull(response.getSummary());
            assertTrue(response.getProducts().getTotalElements() >= 0);
        }

        assertNotNull(adminProductService.getOptions().getCategories());
        assertNotNull(adminProductService.getOptions().getBrands());
    }
}
