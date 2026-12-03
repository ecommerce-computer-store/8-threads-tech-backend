package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.request.product.ProductImageRequest;
import threads.tech.dto.request.product.ProductVariantRequest;
import threads.tech.dto.response.product.ProductResponse;
import threads.tech.entity.*;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.mapper.ProductMapper;
import threads.tech.mapper.ProductVariantMapper;
import threads.tech.repository.*;

import java.math.BigDecimal;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final ProductImageRepository productImageRepository;

    private final ProductMapper productMapper;
    private final ProductVariantMapper productVariantMapper;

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
    @CacheEvict(value = {"productCards", "productCount", "productDetail", "productReviews"}, allEntries = true)
    public List<ProductResponse> createMany(List<ProductRequest> requests) {
        return requests.stream()
                .map(this::create)
                .toList();
    }

    // Thêm sản phẩm và các phiên bản
    @CacheEvict(value = {"productCards", "productCount", "productDetail", "productReviews"}, allEntries = true)
    public ProductResponse create(ProductRequest request) {

        validateProduct(request);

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
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            product.setStatus(request.getStatus());
        }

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

        if (request.getImages() != null) {
            syncImages(product, request.getImages());
        }

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // Cập nhật sản phẩm và các phiên bản
    @CacheEvict(value = {"productCards", "productCount", "productDetail", "productReviews"}, allEntries = true)
    public ProductResponse update(Long id, ProductRequest request) {

        validateProduct(request);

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
            Set<Long> retainedVariantIds = new HashSet<>();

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
                    retainedVariantIds.add(variant.getId());
                }

                variant.setStatus(getStatus(variantRequest.getStatus()));

                if (variant.getStockQuantity() == null) {
                    variant.setStockQuantity(0);
                }
            }

            product.getVariants().removeIf(variant -> {
                boolean removed = variant.getId() != null
                        && !retainedVariantIds.contains(variant.getId());
                if (removed) {
                    product.getImages().stream()
                            .filter(image -> image.getProductVariant() == variant)
                            .forEach(image -> image.setProductVariant(null));
                }
                return removed;
            });
        }

        if (request.getImages() != null) {
            syncImages(product, request.getImages());
        }

        return productMapper.toResponse(
                productRepository.save(product)
        );
    }

    // Xóa sản phẩm
    @CacheEvict(value = {"productCards", "productCount", "productDetail", "productReviews"}, allEntries = true)
    public void delete(Long id) {
        Product product = findProduct(id);
        productRepository.delete(product);
    }

    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999999");

    private void validateVariant(ProductVariantRequest request) {
        if (request == null || request.getSku() == null || request.getSku().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "SKU phiên bản là bắt buộc");
        }
        String sku = request.getSku().trim();
        if (sku.length() < 2 || sku.length() > 80 || !sku.matches("^[A-Za-z0-9_-]+$")) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "SKU phải từ 2 đến 80 ký tự và chỉ chứa A-Z, a-z, 0-9, -, _"
            );
        }
        if (request.getName() != null && request.getName().trim().length() > 255) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Tên phiên bản không được vượt quá 255 ký tự"
            );
        }

        validateRequiredStatus(request.getStatus(), "Trạng thái phiên bản");

        Map<String, Object> attrs = request.getAttributes();
        String color = attrs != null && attrs.get("color") != null ? String.valueOf(attrs.get("color")).trim() : "";
        if (color.isEmpty() || color.length() > 100) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Tên màu sắc phải từ 1 đến 100 ký tự"
            );
        }

        String colorHex = attrs != null && attrs.get("colorHex") != null ? String.valueOf(attrs.get("colorHex")).trim() : "";
        if (!colorHex.matches("^#[0-9a-fA-F]{6}$")) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Mã màu HEX phải có định dạng #RRGGBB"
            );
        }

        if (attrs != null && attrs.get("switch") != null
                && String.valueOf(attrs.get("switch")).trim().length() > 100) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chi tiết switch không được vượt quá 100 ký tự"
            );
        }

        if (request.getPrice() == null
                || request.getPrice().compareTo(BigDecimal.ZERO) <= 0
                || request.getPrice().compareTo(MAX_PRICE) > 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Giá bán phải lớn hơn 0 và tối đa 9,999,999,999,999"
            );
        }

        if (request.getCompareAtPrice() != null) {
            if (request.getCompareAtPrice().compareTo(BigDecimal.ZERO) <= 0
                    || request.getCompareAtPrice().compareTo(request.getPrice()) < 0
                    || request.getCompareAtPrice().compareTo(MAX_PRICE) > 0) {
                throw new BusinessException(
                        ErrorCode.INVALID_REQUEST,
                        "Giá gốc phải lớn hơn 0, lớn hơn hoặc bằng giá bán và tối đa 9,999,999,999,999"
                );
            }
        }

        if (request.getStockQuantity() == null || request.getStockQuantity() < 0) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Tồn kho phải là số nguyên từ 0 đến 2,147,483,647"
            );
        }
    }

    private void validateProduct(ProductRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Tên sản phẩm không được để trống");
        }
        String name = request.getName().trim();
        if (name.length() < 2 || name.length() > 255) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Tên sản phẩm phải từ 2 đến 255 ký tự");
        }

        if (request.getSlug() == null || request.getSlug().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Slug sản phẩm không được để trống");
        }
        String slug = request.getSlug().trim();
        if (slug.length() < 2 || slug.length() > 280 || !slug.matches("^[a-z0-9-]+$")) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Slug sản phẩm phải từ 2 đến 280 ký tự và chỉ chứa a-z, 0-9, -"
            );
        }

        if (request.getCategoryId() == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Danh mục sản phẩm là bắt buộc");
        }

        if (request.getBadge() != null && request.getBadge().trim().length() > 500) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Badge sản phẩm tối đa 500 ký tự");
        }
        if (request.getSpecifications() != null && request.getSpecifications().get("badge") != null
                && String.valueOf(request.getSpecifications().get("badge")).trim().length() > 500) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Badge sản phẩm tối đa 500 ký tự");
        }

        validateRequiredStatus(request.getStatus(), "Trạng thái sản phẩm");
    }

    private void syncImages(Product product, List<ProductImageRequest> imageRequests) {
        product.getImages().clear();

        for (int index = 0; index < imageRequests.size(); index++) {
            ProductImageRequest request = imageRequests.get(index);
            if (request == null || request.getImageUrl() == null || request.getImageUrl().isBlank()) {
                throw new BusinessException(
                        ErrorCode.INVALID_REQUEST,
                        "Đường dẫn ảnh sản phẩm không được để trống"
                );
            }
            String imageUrl = request.getImageUrl().trim();
            if ((!imageUrl.startsWith("http://") && !imageUrl.startsWith("https://"))
                    || imageUrl.length() < 10 || imageUrl.length() > 1000) {
                throw new BusinessException(
                        ErrorCode.INVALID_REQUEST,
                        "URL ảnh phải bắt đầu bằng http:// hoặc https:// và dài từ 10 đến 1000 ký tự"
                );
            }

            ProductVariant variant = null;
            if (request.getVariantId() != null) {
                variant = product.getVariants().stream()
                        .filter(item -> request.getVariantId().equals(item.getId()))
                        .findFirst()
                        .orElseThrow(() -> new BusinessException(
                                ErrorCode.RESOURCE_NOT_FOUND,
                                "Không tìm thấy phiên bản ảnh thuộc sản phẩm"
                        ));
            } else if (request.getVariantSku() != null && !request.getVariantSku().isBlank()) {
                String variantSku = request.getVariantSku();
                variant = product.getVariants().stream()
                        .filter(item -> variantSku.equals(item.getSku()))
                        .findFirst()
                        .orElseThrow(() -> new BusinessException(
                                ErrorCode.RESOURCE_NOT_FOUND,
                                "Không tìm thấy phiên bản ảnh có SKU: " + variantSku
                        ));
            }

            product.getImages().add(ProductImage.builder()
                    .product(product)
                    .productVariant(variant)
                    .imageUrl(request.getImageUrl().trim())
                    .publicId(request.getPublicId())
                    .isPrimary(Boolean.TRUE.equals(request.getIsPrimary()))
                    .sortOrder(request.getSortOrder() == null ? index : request.getSortOrder())
                    .build());
        }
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

        Brand brand = brandRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy thương hiệu với ID: " + id
                ));
        if (!"ACTIVE".equalsIgnoreCase(brand.getStatus())) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Thương hiệu phải đang ở trạng thái ACTIVE"
            );
        }
        return brand;
    }

    private void validateRequiredStatus(String status, String label) {
        if (status == null || status.isBlank()
                || (!"ACTIVE".equals(status) && !"INACTIVE".equals(status))) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    label + " chỉ được phép là ACTIVE hoặc INACTIVE"
            );
        }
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

    public record ProductDto(
            Long id,
            String name,
            BigDecimal price,
            Map<String, Object> specifications,
            int stockQuantity,
            boolean inStock,
            String url
    ) {}

    @Transactional(readOnly = true)
    public List<ProductDto> searchForChatbot(String keyword, int limit) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }

        return productRepository
                .searchActiveByKeyword(keyword.trim(), PageRequest.of(0, limit))
                .stream()
                .filter(product -> "ACTIVE".equalsIgnoreCase(product.getStatus()))
                .map(this::toChatbotDto)
                .toList();
    }

    private ProductDto toChatbotDto(Product product) {
        BigDecimal lowestPrice = null;
        int stockQuantity = 0;

        for (ProductVariant variant : product.getVariants()) {
            if (!"ACTIVE".equalsIgnoreCase(variant.getStatus())) {
                continue;
            }

            BigDecimal price = variant.getPrice();
            if (price != null && (lowestPrice == null || price.compareTo(lowestPrice) < 0)) {
                lowestPrice = price;
            }

            Integer quantity = variant.getStockQuantity();
            if (quantity != null) {
                stockQuantity += quantity;
            }
        }

        return new ProductDto(
                product.getId(),
                product.getName(),
                lowestPrice,
                product.getSpecifications(),
                stockQuantity,
                stockQuantity > 0,
                "/products/" + product.getId()
        );
    }
}