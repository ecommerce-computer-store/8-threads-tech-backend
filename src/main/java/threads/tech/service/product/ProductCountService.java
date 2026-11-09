package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import threads.tech.repository.ProductRepository;

@Service
@RequiredArgsConstructor
public class ProductCountService {

    private final ProductRepository productRepository;

    @Cacheable("productCount")
    public long countActive() {
        return productRepository.countByStatus("ACTIVE");
    }
}