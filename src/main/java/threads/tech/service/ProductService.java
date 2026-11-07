package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.response.product.ProductResponse;
import threads.tech.entity.Brand;
import threads.tech.entity.Category;
import threads.tech.entity.Product;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.mapper.ProductMapper;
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
    private final ProductMapper productMapper;

    // Lấy danh sách
    @Transactional(readOnly = true)
    public List<ProductResponse> getAll() {
        return productRepository.findAll()
                .stream()
                .map(productMapper::toResponse)
                .toList();
    }

    // Lấy theo ID
    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        return productMapper.toResponse(findProduct(id));
    }

    // Thêm
    public ProductResponse create(ProductRequest request) {

        if (productRepository.existsBySku(request.getSku())) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "SKU sản phẩm đã tồn tại"
            );
        }

        if (productRepository.existsBySlug(request.getSlug())) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Slug sản phẩm đã tồn tại"
            );
        }

        validateStatus(request.getStatus());

        Product product = productMapper.toEntity(request);

        product.setCategory(findCategory(request.getCategoryId()));
        product.setBrand(findBrand(request.getBrandId()));
        product.setViewCount(0L);
        product.setStatus(getStatus(request.getStatus()));

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // Cập nhật
    public ProductResponse update(Long id, ProductRequest request) {

        Product product = findProduct(id);

        if (productRepository.existsBySkuAndIdNot(
                request.getSku(), id)) {

            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "SKU sản phẩm đã tồn tại"
            );
        }

        if (productRepository.existsBySlugAndIdNot(
                request.getSlug(), id)) {

            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Slug sản phẩm đã tồn tại"
            );
        }

        validateStatus(request.getStatus());

        productMapper.updateEntity(request, product);

        product.setCategory(findCategory(request.getCategoryId()));
        product.setBrand(findBrand(request.getBrandId()));
        product.setStatus(getStatus(request.getStatus()));

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // Xóa
    public void delete(Long id) {
        Product product = findProduct(id);
        productRepository.delete(product);
    }

    private Product findProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy sản phẩm với ID: " + id
                ));
    }

    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy danh mục với ID: " + id
                ));
    }

    private Brand findBrand(Long id) {
        if (id == null) {
            return null;
        }

        return brandRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy thương hiệu với ID: " + id
                ));
    }

    private void validateStatus(String status) {
        if (status != null
                && !status.isBlank()
                && !status.equals("ACTIVE")
                && !status.equals("INACTIVE")) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Trạng thái chỉ được ACTIVE hoặc INACTIVE"
            );
        }
    }

    private String getStatus(String status) {
        return status == null || status.isBlank()
                ? "ACTIVE"
                : status;
    }
}