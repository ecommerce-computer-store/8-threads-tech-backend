package threads.tech.service.product;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.response.product.AdminProductListItemResponse;
import threads.tech.dto.response.product.AdminProductOptionsResponse;
import threads.tech.dto.response.product.AdminProductPageResponse;
import threads.tech.dto.response.product.ProductResponse;
import threads.tech.entity.Brand;
import threads.tech.entity.Category;
import threads.tech.entity.Product;
import threads.tech.entity.ProductVariant;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.BrandRepository;
import threads.tech.repository.CategoryRepository;
import threads.tech.repository.ProductRepository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminProductService {
    private static final Set<String> SORT_FIELDS = Set.of("createdAt", "updatedAt", "name", "id");
    private static final int LOW_STOCK_THRESHOLD = 5;

    private final ProductRepository productRepository;
    private final ProductService productService;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;

    public AdminProductPageResponse getProducts(
            int page,
            int size,
            String sortBy,
            String sortDirection,
            String search,
            Long categoryId,
            String status,
            String stockStatus) {
        if (page < 0 || size < 1 || size > 100) {
            throw invalidRequest("Trang phải từ 0 trở lên và kích thước trang từ 1 đến 100");
        }

        String normalizedSort = sortBy == null || sortBy.isBlank() ? "createdAt" : sortBy;
        if (!SORT_FIELDS.contains(normalizedSort)) {
            throw invalidRequest("sortBy chỉ hỗ trợ createdAt, updatedAt, name hoặc id");
        }

        Sort.Direction direction;
        try {
            direction = Sort.Direction.fromString(
                    sortDirection == null || sortDirection.isBlank() ? "desc" : sortDirection
            );
        } catch (IllegalArgumentException ex) {
            throw invalidRequest("sortDirection chỉ được ASC hoặc DESC");
        }

        String normalizedStatus = normalizeFilter(status, Set.of("ACTIVE", "INACTIVE"), "status");
        String normalizedStockStatus = normalizeFilter(
                stockStatus, Set.of("IN_STOCK", "LOW_STOCK", "OUT_OF_STOCK"), "stockStatus");

        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, normalizedSort));
        Page<Product> result = productRepository.findAll(
                buildSpecification(search, categoryId, normalizedStatus, normalizedStockStatus),
                pageable
        );

        List<AdminProductListItemResponse> items = result.getContent().stream()
                .map(this::toListItem)
                .toList();
        PageResponse<AdminProductListItemResponse> products = new PageResponse<>(
                items,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast()
        );

        return AdminProductPageResponse.builder()
                .products(products)
                .summary(AdminProductPageResponse.Summary.builder()
                        .allProducts(productRepository.count())
                        .activeProducts(productRepository.countByStatus("ACTIVE"))
                        .inactiveProducts(productRepository.countByStatus("INACTIVE"))
                        .inStockProducts(productRepository.countProductsInStock())
                        .lowStockProducts(productRepository.countProductsLowStock())
                        .outOfStockProducts(productRepository.countProductsOutOfStock())
                        .build())
                .build();
    }

    public ProductResponse getProduct(Long id) {
        return productService.getById(id);
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        return productService.create(request);
    }

    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        return productService.update(id, request);
    }

    @Transactional
    public void deleteProduct(Long id) {
        productService.delete(id);
    }

    public AdminProductOptionsResponse getOptions() {
        List<AdminProductOptionsResponse.Option> categories = categoryRepository.findAll().stream()
                .filter(category -> "ACTIVE".equals(category.getStatus()))
                .sorted(Comparator.comparing(Category::getName, String.CASE_INSENSITIVE_ORDER))
                .map(category -> new AdminProductOptionsResponse.Option(
                        category.getId(), category.getName(), category.getStatus()))
                .toList();
        List<AdminProductOptionsResponse.Option> brands = brandRepository.findAll().stream()
                .filter(brand -> "ACTIVE".equals(brand.getStatus()))
                .sorted(Comparator.comparing(Brand::getName, String.CASE_INSENSITIVE_ORDER))
                .map(brand -> new AdminProductOptionsResponse.Option(
                        brand.getId(), brand.getName(), brand.getStatus()))
                .toList();
        return new AdminProductOptionsResponse(categories, brands);
    }

    private Specification<Product> buildSpecification(
            String search, Long categoryId, String status, String stockStatus) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("name")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(root.get("slug")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(
                                criteriaBuilder.coalesce(root.get("shortDescription"), "")), pattern),
                        criteriaBuilder.like(criteriaBuilder.lower(
                                criteriaBuilder.coalesce(root.get("description"), "")), pattern)
                ));
            }
            if (categoryId != null) {
                predicates.add(criteriaBuilder.equal(root.get("category").get("id"), categoryId));
            }
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (stockStatus != null) {
                var stockSubquery = query.subquery(Long.class);
                var variant = stockSubquery.from(ProductVariant.class);
                stockSubquery.select(criteriaBuilder.sum(variant.<Integer>get("stockQuantity")).as(Long.class));
                stockSubquery.where(
                        criteriaBuilder.equal(variant.get("product"), root),
                        criteriaBuilder.equal(variant.get("status"), "ACTIVE")
                );
                var totalStock = criteriaBuilder.coalesce(stockSubquery, 0L);
                switch (stockStatus) {
                    case "IN_STOCK" -> predicates.add(criteriaBuilder.greaterThan(
                            totalStock, (long) LOW_STOCK_THRESHOLD));
                    case "LOW_STOCK" -> predicates.add(criteriaBuilder.between(
                            totalStock, 1L, (long) LOW_STOCK_THRESHOLD));
                    case "OUT_OF_STOCK" -> predicates.add(criteriaBuilder.equal(totalStock, 0L));
                    default -> throw invalidRequest("stockStatus không hợp lệ");
                }
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private AdminProductListItemResponse toListItem(Product product) {
        List<ProductVariant> activeVariants = product.getVariants().stream()
                .filter(variant -> "ACTIVE".equals(variant.getStatus()))
                .toList();
        int stockQuantity = activeVariants.stream()
                .map(ProductVariant::getStockQuantity)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
        BigDecimal minPrice = activeVariants.stream()
                .map(ProductVariant::getPrice)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);
        BigDecimal minCompareAtPrice = activeVariants.stream()
                .map(ProductVariant::getCompareAtPrice)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);
        String stockStatus = stockQuantity == 0 ? "OUT_OF_STOCK"
                : stockQuantity <= LOW_STOCK_THRESHOLD ? "LOW_STOCK" : "IN_STOCK";
        String imageUrl = product.getImages().stream()
                .sorted(Comparator
                        .comparing((threads.tech.entity.ProductImage image) -> !Boolean.TRUE.equals(image.getIsPrimary()))
                        .thenComparing(threads.tech.entity.ProductImage::getSortOrder)
                        .thenComparing(threads.tech.entity.ProductImage::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .map(threads.tech.entity.ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);

        return AdminProductListItemResponse.builder()
                .id(product.getId())
                .name(product.getName())
                .slug(product.getSlug())
                .brandId(product.getBrand() == null ? null : product.getBrand().getId())
                .brandName(product.getBrand() == null ? null : product.getBrand().getName())
                .categoryId(product.getCategory().getId())
                .categoryName(product.getCategory().getName())
                .imageUrl(imageUrl)
                .status(product.getStatus())
                .variantCount(product.getVariants().size())
                .imageCount(product.getImages().size())
                .minPrice(minPrice)
                .minCompareAtPrice(minCompareAtPrice)
                .stockQuantity(stockQuantity)
                .stockStatus(stockStatus)
                .createdAt(product.getCreatedAt())
                .build();
    }

    private String normalizeFilter(String value, Set<String> allowed, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw invalidRequest(field + " không hợp lệ");
        }
        return normalized;
    }

    private BusinessException invalidRequest(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }
}
