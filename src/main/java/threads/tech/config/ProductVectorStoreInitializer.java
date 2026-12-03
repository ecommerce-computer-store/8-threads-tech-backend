package threads.tech.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import threads.tech.service.product.ProductSematicSearchService;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "app.ai.vector-store", name = "reindex-on-startup", havingValue = "true")
public class ProductVectorStoreInitializer implements CommandLineRunner {

    private final ProductSematicSearchService productSearchService;

    @Override
    public void run(String... args) {
        log.info("Indexing products in the configured VectorStore.");
        try {
            productSearchService.indexAllProducts();
        } catch (Exception ex) {
            log.warn("Skipping startup product vector indexing: {}", ex.getMessage());
        }
    }
}
