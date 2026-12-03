package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import threads.tech.common.api.PageResponse;
import threads.tech.dto.response.product.*;
import threads.tech.entity.Product;
import threads.tech.repository.ProductImageRepository;
import threads.tech.repository.ProductRepository;
import threads.tech.repository.spec.ProductSpecifications;
import threads.tech.repository.ProductVariantRepository;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductQueryService {

    private static final Set<String> SORTABLE =
            Set.of("id", "name", "viewCount", "createdAt", "price");

    private static final List<String> SPEC_KEYS =
            List.of("layout", "material", "connectivity");

    private final ProductImageRepository productImageRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;

    private static final String CACHE_KEY =
            "#page + '-' + #size + '-' + #sortBy + '-' + #sortDirection"
                    + " + '-' + #search + '-' + #categoryId"
                    + " + '-' + #minPrice + '-' + #maxPrice"
                    + " + '-' + #layout + '-' + #connectionType"
                    + " + '-' + #switchType + '-' + #inStock";

    @Cacheable(value = "productCards", key = CACHE_KEY)
    @Transactional(readOnly = true)
    public PageResponse<ProductCardResponse> getAll(
            int page,
            int size,
            String sortBy,
            String sortDirection,
            String search,
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String layout,
            String connectionType,
            String switchType,
            Boolean inStock
    ) {
        return load(
                page, size, sortBy, sortDirection,
                search, categoryId, minPrice, maxPrice,
                layout, connectionType, switchType, inStock
        );
    }

    @CachePut(value = "productCards", key = CACHE_KEY)
    @Transactional(readOnly = true)
    public PageResponse<ProductCardResponse> refresh(
            int page,
            int size,
            String sortBy,
            String sortDirection,
            String search,
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String layout,
            String connectionType,
            String switchType,
            Boolean inStock
    ) {
        return load(
                page, size, sortBy, sortDirection,
                search, categoryId, minPrice, maxPrice,
                layout, connectionType, switchType, inStock
        );
    }

    private PageResponse<ProductCardResponse> load(
            int page,
            int size,
            String sortBy,
            String sortDirection,
            String search,
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String layout,
            String connectionType,
            String switchType,
            Boolean inStock
    ) {

        // Chuẩn hóa tham số sắp xếp
        String safeSortBy = normalizeSortBy(sortBy);
        String safeSortDirection = normalizeSortDirection(sortDirection);

        ProductSpecifications.Filter filter = new ProductSpecifications.Filter(
                normalize(search),
                categoryId,
                minPrice,
                maxPrice,
                normalize(layout),
                normalize(connectionType),
                normalize(switchType),
                inStock
        );

        Specification<Product> spec = ProductSpecifications.of(filter);
        Pageable pageable;

        if ("price".equals(safeSortBy)) {
            // Giá thấp nhất là subquery -> sắp xếp trong Specification
            spec = spec.and(ProductSpecifications.orderByMinPrice("asc".equals(safeSortDirection)));
            pageable = PageRequest.of(page, size);
        } else {
            Sort.Direction dir = "asc".equals(safeSortDirection) ? Sort.Direction.ASC : Sort.Direction.DESC;
            Sort sort = Sort.by(dir, safeSortBy);
            if (!"createdAt".equals(safeSortBy) && !"id".equals(safeSortBy)) {
                sort = sort.and(Sort.by(Sort.Direction.DESC, "createdAt"));
            }
            pageable = PageRequest.of(page, size, sort.and(Sort.by(Sort.Direction.DESC, "id")));
        }

        // 1 query lấy trang + 1 query đếm (Spring Data tự sinh từ cùng spec)
        Page<Product> products = productRepository.findAll(spec, pageable);

        // Ảnh chính của cả trang trong 1 query
        Map<Long, String> primaryImages = products.isEmpty()
                ? Map.of()
                : productImageRepository.findPrimaryImageUrls(
                products.map(Product::getId).getContent()
        ).stream().collect(Collectors.toMap(
                row -> (Long) row[0],
                row -> (String) row[1]
        ));

        Page<ProductCardRow> result = products.map(p -> new ProductCardRow(
                p.getId(),
                p.getName(),
                p.getSlug(),
                p.getBrand() != null ? p.getBrand().getName() : null,
                p.getCategory() != null ? p.getCategory().getName() : null,
                p.getShortDescription(),
                p.getSpecifications(),
                primaryImages.get(p.getId()),
                p.getStatus()
        ));

        // Lấy ID các sản phẩm trong trang hiện tại
        List<Long> ids = result.getContent()
                .stream()
                .map(ProductCardRow::id)
                .toList();

        // Lấy variant của các sản phẩm
        Map<Long, List<VariantRow>> variantMap = ids.isEmpty()
                ? Map.of()
                : productVariantRepository.findVariantRows(ids)
                .stream()
                .collect(Collectors.groupingBy(
                        VariantRow::productId,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        // Chuyển ProductCardRow thành ProductCardResponse
        List<ProductCardResponse> content = result.getContent()
                .stream()
                .map(r -> {

                    List<VariantRow> variants =
                            variantMap.getOrDefault(r.id(), List.of());

                    // Variant đầu tiên có giá thấp nhất
                    VariantRow def = variants.isEmpty()
                            ? null
                            : variants.get(0);

                    // Gom màu sắc, tránh màu bị trùng
                    Map<String, ProductCardResponse.ColorDot> dots =
                            new LinkedHashMap<>();

                    for (VariantRow v : variants) {

                        String hex = attr(v.attributes(), "colorHex");

                        if (hex == null) {
                            continue;
                        }

                        dots.putIfAbsent(
                                hex,
                                new ProductCardResponse.ColorDot(
                                        v.id(),
                                        attr(v.attributes(), "color"),
                                        hex,
                                        attr(v.attributes(), "switch"),
                                        v.price(),
                                        v.compareAtPrice()
                                )
                        );
                    }

                    return ProductCardResponse.builder()
                            .id(r.id())
                            .name(r.name())
                            .slug(r.slug())
                            .brandName(r.brandName())
                            .categoryName(r.categoryName())
                            .subtitle(subtitle(def, r.shortDescription()))
                            .highlights(highlights(r.specifications()))
                            .layout(specValue(r.specifications(), "layout"))
                            .connectionType(specValue(r.specifications(), "connection"))
                            .switchType(specValue(r.specifications(), "switchType"))
                            .price(def != null ? def.price() : null)
                            .compareAtPrice(def != null ? def.compareAtPrice() : null)
                            .inStock(variants.stream().anyMatch(v ->
                                    v.stockQuantity() != null
                                            && v.stockQuantity() > 0
                            ))
                            .primaryImageUrl(r.primaryImageUrl())
                            .badge(attr(r.specifications(), "badge"))
                            .defaultVariantId(def != null ? def.id() : null)
                            .colors(new ArrayList<>(dots.values()))
                            .status(r.status())
                            .build();
                })
                .toList();

        // Trả kết quả phân trang
        return PageResponse.<ProductCardResponse>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .last(result.isLast())
                .build();
    }

    private static String normalizeSortBy(String sortBy) {

        if (sortBy == null || !SORTABLE.contains(sortBy)) {
            return "viewCount";
        }

        return sortBy;
    }

    private static String normalizeSortDirection(String direction) {

        if ("asc".equalsIgnoreCase(direction)) {
            return "asc";
        }

        return "desc";
    }

    private static String normalize(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    private static String subtitle(
            VariantRow v,
            String fallback
    ) {
        if (v == null) {
            return fallback;
        }

        String color = attr(v.attributes(), "color");
        String sw = attr(v.attributes(), "switch");

        return color != null && sw != null
                ? color + " · " + sw
                : fallback;
    }

    private static List<String> highlights(
            Map<String, Object> specs
    ) {
        if (specs == null) {
            return List.of();
        }

        Object h = specs.get("highlights");

        if (h instanceof List<?> list) {
            return list.stream()
                    .filter(Objects::nonNull)
                    .map(String::valueOf)
                    .toList();
        }

        return SPEC_KEYS.stream()
                .map(specs::get)
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .toList();
    }

    private static String attr(
            Map<String, Object> map,
            String key
    ) {
        Object value = map == null ? null : map.get(key);

        return value == null
                ? null
                : String.valueOf(value);
    }

    private static String specValue(
            Map<String, Object> specs,
            String key
    ) {
        Object value = specs == null ? null : specs.get(key);

        return value == null
                ? null
                : String.valueOf(value);
    }
}