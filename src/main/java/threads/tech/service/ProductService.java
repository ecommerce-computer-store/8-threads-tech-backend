package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.request.product.ProductVariantRequest;
import threads.tech.dto.response.product.ProductResponse;
import threads.tech.entity.*;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.mapper.ProductMapper;
import threads.tech.mapper.ProductVariantMapper;
import threads.tech.repository.*;

import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;

    private final ProductMapper productMapper;
    private final ProductVariantMapper productVariantMapper;

    // Lấy danh sách
    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> getAll(
            int page,
            int size,
            String sortBy,
            String sortDirection
    ) {

        // Tạo Pageable
        Sort sort = sortDirection.equalsIgnoreCase("desc")
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();

        Pageable pageable = PageRequest.of(page, size, sort);

        // Lấy sản phẩm theo trang
        Page<Product> productPage = productRepository.findAll(pageable);

        List<Product> products = productPage.getContent();

        // Lấy ID sản phẩm
        List<Long> productIds = products.stream()
                .map(Product::getId)
                .toList();

        // Lấy variants của tất cả sản phẩm trong trang
        List<ProductVariant> variants = productIds.isEmpty()
                ? new ArrayList<>()
                : productVariantRepository.findByProductIdIn(productIds);

        // Gom variants theo productId
        Map<Long, List<ProductVariant>> variantMap = new HashMap<>();

        for (ProductVariant variant : variants) {
            Long productId = variant.getProduct().getId();

            variantMap.computeIfAbsent(
                    productId,
                    k -> new ArrayList<>()
            ).add(variant);
        }

        // Gán variants vào sản phẩm
        for (Product product : products) {
            product.setVariants(
                    variantMap.getOrDefault(
                            product.getId(),
                            new ArrayList<>()
                    )
            );
        }

        // Mapping DTO
        List<ProductResponse> content = products.stream()
                .map(productMapper::toResponse)
                .toList();

        return PageResponse.<ProductResponse>builder()
                .content(content)
                .pageNumber(productPage.getNumber())
                .pageSize(productPage.getSize())
                .totalElements(productPage.getTotalElements())
                .totalPages(productPage.getTotalPages())
                .last(productPage.isLast())
                .build();
    }

    // Lấy theo ID
    // Lấy theo ID
    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        Product product = productRepository.findWithDetailsById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy sản phẩm với ID: " + id
                ));

        return productMapper.toResponse(product);
    }

    // Thêm nhiều sản phẩm
    public List<ProductResponse> createMany(List<ProductRequest> requests) {
        return requests.stream()
                .map(this::create)
                .toList();
    }

    // Thêm sản phẩm và các phiên bản
    public ProductResponse create(ProductRequest request) {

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

        // Tạo các phiên bản
        if (request.getVariants() != null) {
            Set<String> skus = new HashSet<>();

            for (ProductVariantRequest variantRequest : request.getVariants()) {

                validateVariant(variantRequest);

                String sku = variantRequest.getSku();

                if (!skus.add(sku) || productVariantRepository.existsBySku(sku)) {
                    throw new BusinessException(
                            ErrorCode.DUPLICATE_RESOURCE,
                            "SKU phiên bản đã tồn tại: " + sku
                    );
                }

                ProductVariant variant =
                        productVariantMapper.toEntity(variantRequest);

                variant.setProduct(product);
                variant.setStatus(getStatus(variantRequest.getStatus()));

                if (variant.getStockQuantity() == null) {
                    variant.setStockQuantity(0);
                }

                product.getVariants().add(variant);
            }
        }

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // Cập nhật sản phẩm và các phiên bản
    public ProductResponse update(Long id, ProductRequest request) {

        Product product = findProduct(id);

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

        // Cập nhật hoặc thêm phiên bản
        if (request.getVariants() != null) {

            Set<String> skus = new HashSet<>();

            for (ProductVariantRequest variantRequest : request.getVariants()) {

                validateVariant(variantRequest);

                String sku = variantRequest.getSku();

                if (!skus.add(sku)) {
                    throw new BusinessException(
                            ErrorCode.DUPLICATE_RESOURCE,
                            "SKU bị trùng trong danh sách: " + sku
                    );
                }

                ProductVariant variant;

                if (variantRequest.getId() == null) {

                    if (productVariantRepository.existsBySku(sku)) {
                        throw new BusinessException(
                                ErrorCode.DUPLICATE_RESOURCE,
                                "SKU phiên bản đã tồn tại: " + sku
                        );
                    }

                    variant = productVariantMapper.toEntity(variantRequest);
                    variant.setProduct(product);

                    product.getVariants().add(variant);

                } else {

                    variant = product.getVariants()
                            .stream()
                            .filter(v -> v.getId().equals(variantRequest.getId()))
                            .findFirst()
                            .orElseThrow(() -> new BusinessException(
                                    ErrorCode.RESOURCE_NOT_FOUND,
                                    "Không tìm thấy phiên bản ID: "
                                            + variantRequest.getId()
                            ));

                    if (productVariantRepository.existsBySkuAndIdNot(
                            sku, variant.getId())) {

                        throw new BusinessException(
                                ErrorCode.DUPLICATE_RESOURCE,
                                "SKU phiên bản đã tồn tại: " + sku
                        );
                    }

                    productVariantMapper.updateEntity(
                            variantRequest, variant
                    );
                }

                variant.setStatus(getStatus(variantRequest.getStatus()));

                if (variant.getStockQuantity() == null) {
                    variant.setStockQuantity(0);
                }
            }
        }

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // Xóa sản phẩm
    public void delete(Long id) {
        Product product = findProduct(id);
        productRepository.delete(product);
    }

    private void validateVariant(ProductVariantRequest request) {

        if (request.getSku() == null || request.getSku().isBlank()
                || request.getName() == null || request.getName().isBlank()
                || request.getPrice() == null
                || request.getPrice().signum() < 0) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "SKU, tên phiên bản và giá bán là bắt buộc; giá không được âm"
            );
        }

        validateStatus(request.getStatus());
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