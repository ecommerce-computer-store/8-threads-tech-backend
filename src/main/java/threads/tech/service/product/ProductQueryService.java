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
import threads.tech.dto.request.product.ProductFilterRequest;
import threads.tech.dto.response.product.ProductCardResponse;
import threads.tech.dto.response.product.VariantRow;
import threads.tech.entity.Product;
import threads.tech.repository.ProductImageRepository;
import threads.tech.repository.ProductRepository;
import threads.tech.repository.ProductVariantRepository;
import threads.tech.repository.spec.ProductSpecifications;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Danh sách sản phẩm dạng thẻ (trang /ban-phim): lọc + sắp xếp + phân trang.
 *
 * Mỗi trang chỉ tốn 4 câu SQL, không bị N+1:
 *   1. lấy trang sản phẩm (kèm category, brand)   2. đếm tổng
 *   3. ảnh chính của cả trang                       4. biến thể của cả trang
 */
@Service
@RequiredArgsConstructor
public class ProductQueryService {

    private static final Set<String> SORTABLE = Set.of("id", "name", "viewCount", "createdAt", "price");
    private static final List<String> SPEC_KEYS = List.of("layout", "material", "connectivity");

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductVariantRepository productVariantRepository;

    // Đọc từ cache; chưa có thì chạy load() rồi lưu vào cache
    @Cacheable(value = "productCards", key = "#filter.cacheKey()")
    @Transactional(readOnly = true)
    public PageResponse<ProductCardResponse> getAll(ProductFilterRequest filter) {
        return load(filter);
    }

    // Luôn chạy load() và ghi đè cache (ProductCacheWarmer gọi định kỳ)
    @CachePut(value = "productCards", key = "#filter.cacheKey()")
    @Transactional(readOnly = true)
    public PageResponse<ProductCardResponse> refresh(ProductFilterRequest filter) {
        return load(filter);
    }

    private PageResponse<ProductCardResponse> load(ProductFilterRequest filter) {
        String sortBy = filter.getSortBy() != null && SORTABLE.contains(filter.getSortBy())
                ? filter.getSortBy()
                : "viewCount";
        boolean asc = "asc".equalsIgnoreCase(filter.getSortDirection());

        // 1. Điều kiện lọc động (xem ProductSpecifications)
        Specification<Product> spec = ProductSpecifications.of(toSpecFilter(filter));

        // 2. Sắp xếp + phân trang
        Pageable pageable;
        if ("price".equals(sortBy)) {
            // Giá = giá thấp nhất của biến thể (subquery) nên phải sắp trong Specification
            spec = spec.and(ProductSpecifications.orderByMinPrice(asc));
            pageable = PageRequest.of(filter.getPage(), filter.getSize());
        } else {
            pageable = PageRequest.of(filter.getPage(), filter.getSize(), sortOf(sortBy, asc));
        }

        // 3. Câu 1 + 2: trang sản phẩm + tổng số (Spring Data tự đếm bằng cùng spec)
        Page<Product> products = productRepository.findAll(spec, pageable);
        List<Long> ids = products.map(Product::getId).getContent();

        // 4. Câu 3 + 4: ảnh chính và biến thể của cả trang, gom theo productId
        Map<Long, String> imageById = loadPrimaryImages(ids);
        Map<Long, List<VariantRow>> variantsById = loadVariants(ids);

        // 5. Product -> thẻ hiển thị
        List<ProductCardResponse> content = products.getContent().stream()
                .map(p -> toCard(p, imageById.get(p.getId()), variantsById.getOrDefault(p.getId(), List.of())))
                .toList();

        return PageResponse.<ProductCardResponse>builder()
                .content(content)
                .pageNumber(products.getNumber())
                .pageSize(products.getSize())
                .totalElements(products.getTotalElements())
                .totalPages(products.getTotalPages())
                .last(products.isLast())
                .build();
    }

    // ==================== Truy vấn phụ ====================

    private Map<Long, String> loadPrimaryImages(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return productImageRepository.findPrimaryImageUrls(ids).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (String) row[1]));
    }

    // Biến thể đang bán, đã sắp theo giá tăng dần (biến thể đầu = rẻ nhất)
    private Map<Long, List<VariantRow>> loadVariants(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return productVariantRepository.findVariantRows(ids).stream()
                .collect(Collectors.groupingBy(VariantRow::productId, LinkedHashMap::new, Collectors.toList()));
    }

    // ==================== Product -> ProductCardResponse ====================

    private ProductCardResponse toCard(Product p, String imageUrl, List<VariantRow> variants) {
        Map<String, Object> specs = p.getSpecifications();
        VariantRow cheapest = variants.isEmpty() ? null : variants.get(0);

        return ProductCardResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .slug(p.getSlug())
                .brandName(p.getBrand() != null ? p.getBrand().getName() : null)
                .categoryName(p.getCategory() != null ? p.getCategory().getName() : null)
                .subtitle(subtitle(cheapest, p.getShortDescription()))
                .highlights(highlights(specs))
                .layout(text(specs, "layout"))
                .connectionType(text(specs, "connection"))
                .switchType(text(specs, "switchType"))
                .badge(text(specs, "badge"))
                .price(cheapest != null ? cheapest.price() : null)
                .compareAtPrice(cheapest != null ? cheapest.compareAtPrice() : null)
                .defaultVariantId(cheapest != null ? cheapest.id() : null)
                .inStock(variants.stream().anyMatch(v -> v.stockQuantity() != null && v.stockQuantity() > 0))
                .primaryImageUrl(imageUrl)
                .colors(colorDots(variants))
                .status(p.getStatus())
                .build();
    }

    // Mỗi màu (colorHex) một chấm, bỏ màu trùng
    private List<ProductCardResponse.ColorDot> colorDots(List<VariantRow> variants) {
        Map<String, ProductCardResponse.ColorDot> dots = new LinkedHashMap<>();
        for (VariantRow v : variants) {
            String hex = text(v.attributes(), "colorHex");
            if (hex != null) {
                dots.putIfAbsent(hex, new ProductCardResponse.ColorDot(
                        v.id(), text(v.attributes(), "color"), hex,
                        text(v.attributes(), "switch"), v.price(), v.compareAtPrice()));
            }
        }
        return new ArrayList<>(dots.values());
    }

    // "Đỏ · Red switch" của biến thể rẻ nhất, không có thì dùng mô tả ngắn
    private String subtitle(VariantRow v, String fallback) {
        if (v == null) return fallback;
        String color = text(v.attributes(), "color");
        String sw = text(v.attributes(), "switch");
        return color != null && sw != null ? color + " · " + sw : fallback;
    }

    // Ưu tiên specifications.highlights, không có thì lấy layout/material/connectivity
    private List<String> highlights(Map<String, Object> specs) {
        if (specs == null) return List.of();
        if (specs.get("highlights") instanceof List<?> list) {
            return list.stream().filter(Objects::nonNull).map(String::valueOf).toList();
        }
        return SPEC_KEYS.stream().map(specs::get).filter(Objects::nonNull).map(String::valueOf).toList();
    }

    // ==================== Tiện ích ====================

    // Sắp theo cột đã chọn, thêm createdAt/id phía sau để thứ tự luôn cố định giữa các trang
    private Sort sortOf(String sortBy, boolean asc) {
        Sort sort = Sort.by(asc ? Sort.Direction.ASC : Sort.Direction.DESC, sortBy);
        if (!"createdAt".equals(sortBy) && !"id".equals(sortBy)) {
            sort = sort.and(Sort.by(Sort.Direction.DESC, "createdAt"));
        }
        return sort.and(Sort.by(Sort.Direction.DESC, "id"));
    }

    private ProductSpecifications.Filter toSpecFilter(ProductFilterRequest f) {
        return new ProductSpecifications.Filter(
                blankToNull(f.getSearch()),
                f.getCategoryId(),
                f.getMinPrice(),
                f.getMaxPrice(),
                blankToNull(f.getLayout()),
                blankToNull(f.getConnectionType()),
                blankToNull(f.getSwitchType()),
                f.getInStock()
        );
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    // Đọc một khóa trong JSON (Map) thành chuỗi
    private static String text(Map<String, Object> map, String key) {
        Object value = map == null ? null : map.get(key);
        return value == null ? null : String.valueOf(value);
    }
}
