package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.response.product.ProductResponse;
import threads.tech.entity.Brand;
import threads.tech.entity.Category;
import threads.tech.entity.Product;
import threads.tech.repository.BrandRepository;
import threads.tech.repository.CategoryRepository;
import threads.tech.repository.ProductRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;

    // Lấy tất cả sản phẩm
    @Transactional(readOnly = true)
    public List<ProductResponse> getAll() {
        return productRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Lấy sản phẩm theo ID
    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        return toResponse(findProduct(id));
    }

    // Thêm sản phẩm
    public ProductResponse create(ProductRequest request) {

        // Kiểm tra SKU trùng
        if (productRepository.existsBySku(request.getSku())) {
            throw new RuntimeException("SKU sản phẩm đã tồn tại");
        }

        // Kiểm tra slug trùng
        if (productRepository.existsBySlug(request.getSlug())) {
            throw new RuntimeException("Slug sản phẩm đã tồn tại");
        }

        Product product = new Product();

        product.setCategory(findCategory(request.getCategoryId()));
        product.setBrand(findBrand(request.getBrandId()));

        product.setSku(request.getSku());
        product.setName(request.getName());
        product.setSlug(request.getSlug());
        product.setShortDescription(request.getShortDescription());
        product.setDescription(request.getDescription());
        product.setSpecifications(request.getSpecifications());

        product.setViewCount(0L);
        product.setStatus(validateStatus(request.getStatus()));

        return toResponse(productRepository.save(product));
    }

    // Cập nhật sản phẩm
    public ProductResponse update(Long id, ProductRequest request) {

        Product product = findProduct(id);

        // Kiểm tra SKU trùng với sản phẩm khác
        if (productRepository.existsBySkuAndIdNot(request.getSku(), id)) {
            throw new RuntimeException("SKU sản phẩm đã tồn tại");
        }

        // Kiểm tra slug trùng với sản phẩm khác
        if (productRepository.existsBySlugAndIdNot(request.getSlug(), id)) {
            throw new RuntimeException("Slug sản phẩm đã tồn tại");
        }

        product.setCategory(findCategory(request.getCategoryId()));
        product.setBrand(findBrand(request.getBrandId()));

        product.setSku(request.getSku());
        product.setName(request.getName());
        product.setSlug(request.getSlug());
        product.setShortDescription(request.getShortDescription());
        product.setDescription(request.getDescription());
        product.setSpecifications(request.getSpecifications());

        product.setStatus(validateStatus(request.getStatus()));

        return toResponse(productRepository.save(product));
    }

    // Xóa sản phẩm
    public void delete(Long id) {
        Product product = findProduct(id);
        productRepository.delete(product);
    }

    // Tìm sản phẩm
    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy sản phẩm"));
    }

    // Tìm danh mục
    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy danh mục"));
    }

    // Tìm thương hiệu (brandId có thể null)
    private Brand findBrand(Long id) {
        if (id == null) {
            return null;
        }

        return brandRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy thương hiệu"));
    }

    // Kiểm tra trạng thái
    private String validateStatus(String status) {
        if (status == null || status.isBlank()) {
            return "ACTIVE";
        }

        if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
            throw new RuntimeException("Trạng thái chỉ được ACTIVE hoặc INACTIVE");
        }

        return status;
    }

    // Chuyển Entity thành Response DTO
    private ProductResponse toResponse(Product product) {

        ProductResponse response = new ProductResponse();

        response.setId(product.getId());

        response.setCategoryId(product.getCategory().getId());
        response.setCategoryName(product.getCategory().getName());

        if (product.getBrand() != null) {
            response.setBrandId(product.getBrand().getId());
            response.setBrandName(product.getBrand().getName());
        }

        response.setSku(product.getSku());
        response.setName(product.getName());
        response.setSlug(product.getSlug());

        response.setShortDescription(product.getShortDescription());
        response.setDescription(product.getDescription());
        response.setSpecifications(product.getSpecifications());

        response.setViewCount(product.getViewCount());
        response.setStatus(product.getStatus());

        response.setCreatedAt(product.getCreatedAt());
        response.setUpdatedAt(product.getUpdatedAt());

        return response;
    }
}