package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.product.*;
import threads.tech.dto.response.product.ProductDetailResponse.*;
import threads.tech.entity.Product;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.repository.*;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class ProductDetailService {

    private static final int REVIEW_PAGE_SIZE = 5;

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final ProductReviewRepository reviewRepository;

    @Cacheable(value = "productDetail", key = "#slug")
    @Transactional(readOnly = true)
    public ProductDetailResponse getBySlug(String slug) {
        Product p = productRepository.findBySlugAndStatus(slug, "ACTIVE")
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy sản phẩm: " + slug));

        List<VariantRow> rows = variantRepository.findVariantRows(List.of(p.getId()));
        List<ProductDetailRows.ImageRow> imgs = imageRepository.findImageRows(p.getId());

        Map<Long, List<String>> imgByVariant = imgs.stream()
                .filter(i -> i.variantId() != null)
                .collect(Collectors.groupingBy(ProductDetailRows.ImageRow::variantId,
                        Collectors.mapping(ProductDetailRows.ImageRow::url, Collectors.toList())));

        List<ProductDetailRows.ImageRow> productLevel =
                imgs.stream().filter(i -> i.variantId() == null).toList();
        List<String> slides = productLevel.stream()
                .filter(i -> !Boolean.TRUE.equals(i.primary()))
                .map(ProductDetailRows.ImageRow::url).toList();
        if (slides.isEmpty()) {
            slides = productLevel.stream().map(ProductDetailRows.ImageRow::url).toList();
        }

        Map<String, Object> specs = p.getSpecifications();
        Map<String, Object> heroSpec = specs != null && specs.get("hero") instanceof Map<?, ?> m
                ? toMap(m) : Map.of();
        String[] name = p.getName().split(" ", 2);

        Long defaultId = rows.isEmpty() ? null : rows.get(0).id();   // đã sort theo giá, id

        List<Variant> variants = rows.stream()
                .sorted(Comparator.comparing(VariantRow::id))
                .map(v -> new Variant(
                        v.id(),
                        str(v.attributes(), "color"), str(v.attributes(), "colorHex"),
                        str(v.attributes(), "switch"), str(v.attributes(), "switchDesc"),
                        str(v.attributes(), "tagline"), str(v.attributes(), "glow"),
                        v.price(), v.compareAtPrice(),
                        v.stockQuantity() != null && v.stockQuantity() > 0,
                        imgByVariant.getOrDefault(v.id(), List.of())))
                .toList();

        return ProductDetailResponse.builder()
                .id(p.getId()).slug(p.getSlug()).name(p.getName())
                .brandName(p.getBrand() != null ? p.getBrand().getName() : null)
                .categoryName(p.getCategory().getName())
                .badge(str(specs, "badge"))
                .shortDescription(p.getShortDescription())
                .description(p.getDescription())
                .features(strList(specs, "features"))
                .hero(new Hero(name[0], name.length > 1 ? name[1] : "",
                        str(heroSpec, "statValue"), str(heroSpec, "statLabel"), slides))
                .defaultVariantId(defaultId)
                .variants(variants)
                .reviews(buildReviews(p.getId(), 0, true))
                .build();
    }

    // API "xem thêm" đánh giá (page >= 1), không kèm summary
    @Cacheable(value = "productReviews", key = "#productId + '-' + #page")
    @Transactional(readOnly = true)
    public ReviewBlock getReviews(Long productId, int page) {
        return buildReviews(productId, Math.max(page, 0), false);
    }

    private ReviewBlock buildReviews(Long productId, int page, boolean withSummary) {
        Slice<Review> slice = reviewRepository.findVisible(
                productId, PageRequest.of(page, REVIEW_PAGE_SIZE));
        List<Review> items = slice.getContent().stream()
                .map(r -> r.tags() == null ? new Review(r.id(), r.reviewerName(), r.productName(),
                        r.rating(), r.comment(), List.of(), r.createdAt()) : r)
                .toList();
        return new ReviewBlock(withSummary ? buildSummary(productId) : null, items, slice.hasNext());
    }

    private Summary buildSummary(Long productId) {
        Map<Integer, Long> counts = reviewRepository.countByRating(productId).stream()
                .collect(Collectors.toMap(ProductDetailRows.RatingRow::rating,
                        ProductDetailRows.RatingRow::count));
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long sum = counts.entrySet().stream().mapToLong(e -> e.getKey() * e.getValue()).sum();
        double avg = total == 0 ? 0 : Math.round(sum * 10.0 / total) / 10.0;

        List<Bucket> dist = IntStream.rangeClosed(1, 5).boxed()
                .sorted(Comparator.reverseOrder())
                .map(s -> new Bucket(s, counts.getOrDefault(s, 0L)))
                .toList();
        return new Summary(avg, total, dist);
    }

    private static String str(Map<String, Object> m, String key) {
        Object o = m == null ? null : m.get(key);
        return o == null ? null : String.valueOf(o);
    }

    private static List<String> strList(Map<String, Object> m, String key) {
        Object o = m == null ? null : m.get(key);
        return o instanceof List<?> l
                ? l.stream().filter(Objects::nonNull).map(String::valueOf).toList()
                : List.of();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> toMap(Map<?, ?> m) { return (Map<String, Object>) m; }
}