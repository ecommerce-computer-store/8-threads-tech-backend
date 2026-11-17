package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.product.CategoryFacetsResponse;
import threads.tech.repository.CategoryFacetRepository;

@Service
@RequiredArgsConstructor
public class CategoryFacetService {

    private final CategoryFacetRepository repository;

    // Dùng chung cache "productCount" (ProductService đã @CacheEvict cache này khi sản phẩm thay đổi)
    @Cacheable(value = "productCount", key = "'categoryFilters-' + #parentId")
    @Transactional(readOnly = true)
    public CategoryFacetsResponse getFacets(Long parentId) {
        if (parentId == null) {
            return new CategoryFacetsResponse(
                    repository.countAllActive(), repository.findAllChildren());
        }
        return new CategoryFacetsResponse(
                repository.countInTree(parentId), repository.findChildren(parentId));
    }
}