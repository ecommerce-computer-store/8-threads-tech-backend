package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.common.api.PageResponse;
import threads.tech.dto.response.product.*;
import threads.tech.repository.ProductRepository;
import threads.tech.repository.ProductVariantRepository;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductQueryService {

    private static final Set<String> SORTABLE = Set.of("id", "name", "viewCount", "createdAt");
    // TODO: chỉnh theo key thật trong cột specifications (chờ mẫu JSON của THREAD 75)
    private static final List<String> SPEC_KEYS = List.of("layout", "material", "connectivity");

    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductCountService productCountService;

    @Cacheable(value = "productCards",
            key = "#page + '-' + #size + '-' + #sortBy + '-' + #sortDirection")
    @Transactional(readOnly = true)
    public PageResponse<ProductCardResponse> getAll(int page, int size,
                                                    String sortBy, String sortDirection) {

        String field = SORTABLE.contains(sortBy) ? sortBy : "id";
        Sort sort = "desc".equalsIgnoreCase(sortDirection)
                ? Sort.by(field).descending()
                : Sort.by(field).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);

        Slice<ProductCardRow> slice = productRepository.findCardRows(pageable);
        List<Long> ids = slice.getContent().stream().map(ProductCardRow::id).toList();

        Map<Long, List<VariantRow>> variantMap = ids.isEmpty() ? Map.of()
                : productVariantRepository.findVariantRows(ids).stream()
                .collect(Collectors.groupingBy(VariantRow::productId,
                        LinkedHashMap::new, Collectors.toList()));

        List<ProductCardResponse> content = slice.getContent().stream().map(r -> {
            List<VariantRow> vs = variantMap.getOrDefault(r.id(), List.of());
            VariantRow def = vs.isEmpty() ? null : vs.get(0);

            Map<String, ProductCardResponse.ColorDot> dots = new LinkedHashMap<>();
            for (VariantRow v : vs) {
                String hex = attr(v.attributes(), "colorHex");
                if (hex == null) continue;
                dots.putIfAbsent(hex, new ProductCardResponse.ColorDot(
                        v.id(), attr(v.attributes(), "color"), hex,
                        attr(v.attributes(), "switch"),
                        v.price(), v.compareAtPrice()));
            }

            return ProductCardResponse.builder()
                    .id(r.id()).name(r.name()).slug(r.slug())
                    .brandName(r.brandName()).categoryName(r.categoryName())
                    .subtitle(subtitle(def, r.shortDescription()))
                    .highlights(highlights(r.specifications()))
                    .price(def != null ? def.price() : null)
                    .compareAtPrice(def != null ? def.compareAtPrice() : null)
                    .inStock(vs.stream().anyMatch(v -> v.stockQuantity() != null && v.stockQuantity() > 0))
                    .primaryImageUrl(r.primaryImageUrl())
                    .badge(attr(r.specifications(), "badge"))
                    .defaultVariantId(def != null ? def.id() : null)
                    .colors(new ArrayList<>(dots.values()))
                    .status(r.status())
                    .build();
        }).toList();

        long total = productCountService.countActive();

        return PageResponse.<ProductCardResponse>builder()
                .content(content)
                .pageNumber(slice.getNumber())
                .pageSize(slice.getSize())
                .totalElements(total)
                .totalPages((int) Math.ceil((double) total / size))
                .last(slice.isLast())
                .build();
    }

    private static String subtitle(VariantRow v, String fallback) {
        if (v == null) return fallback;
        String color = attr(v.attributes(), "color");
        String sw = attr(v.attributes(), "switch");
        return (color != null && sw != null) ? color + " · " + sw : fallback;
    }

    private static List<String> highlights(Map<String, Object> specs) {
        if (specs == null) return List.of();
        Object h = specs.get("highlights");
        if (h instanceof List<?> list) {
            return list.stream().filter(Objects::nonNull).map(String::valueOf).toList();
        }
        return SPEC_KEYS.stream().map(specs::get)
                .filter(Objects::nonNull).map(String::valueOf).toList();   // fallback
    }

    private static String attr(Map<String, Object> m, String key) {
        Object o = m == null ? null : m.get(key);
        return o == null ? null : String.valueOf(o);
    }
}