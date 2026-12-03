package threads.tech.service.product;

import com.google.genai.errors.ClientException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.response.product.ProductCardResponse;
import threads.tech.entity.ProductImage;
import threads.tech.entity.Product;
import threads.tech.entity.ProductVariant;
import threads.tech.repository.ProductRepository;
import threads.tech.repository.spec.ProductSpecifications;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
@Slf4j
public class ProductSematicSearchService {

    private static final int CANDIDATES = 10;
    private static final int MAX_RESULTS = 5;

    private final VectorStore vectorStore;
    private final ProductRepository repo;

    private static final int FILTERED_CANDIDATES = 40; // có bộ lọc thì lấy rộng hơn rồi mới lọc

    @Transactional(readOnly = true)
    public List<Product> search(String query, BigDecimal maxPrice) {
        if (query == null || query.isBlank()) return List.of();

        return findProducts(query, CANDIDATES).stream()
                .filter(this::isActive)
                .filter(this::hasStock)
                .filter(p -> maxPrice == null || activeVariants(p).stream()
                        .anyMatch(v -> v.getPrice().compareTo(maxPrice) <= 0))
                .limit(MAX_RESULTS)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductCardResponse> searchForApi(String query, ProductSpecifications.Filter filter) {
        if (query == null || query.isBlank()) return List.of();

        // 1. Vector DB: id sản phẩm theo độ liên quan với câu hỏi
        List<Long> ids = findProductIds(query, hasFilter(filter) ? FILTERED_CANDIDATES : CANDIDATES);
        if (ids.isEmpty()) return List.of();

        // 2. DB: lọc giá / layout / kết nối / switch / danh mục / còn hàng trong đúng các id đó
        Specification<Product> inIds = (p, q, cb) -> p.get("id").in(ids);
        Map<Long, Product> byId = repo.findAll(ProductSpecifications.of(filter).and(inIds)).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));

        // 3. Giữ thứ tự liên quan của AI
        return ids.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .limit(MAX_RESULTS)
                .map(this::toCard)
                .toList();
    }

    private boolean hasFilter(ProductSpecifications.Filter f) {
        return f != null && (f.categoryId() != null || f.minPrice() != null || f.maxPrice() != null
                || f.layout() != null || f.connectionType() != null || f.switchType() != null);
    }

    private List<Long> findProductIds(String query, int topK) {
        List<Document> docs = vectorStore.similaritySearch(
                SearchRequest.builder().query(query).topK(topK).build());

        List<Long> ids = docs.stream()
                .map(d -> d.getMetadata().get("productId"))
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(Number::longValue)
                .distinct()
                .toList();

        if (ids.isEmpty()) {
            log.warn("VectorDB results are missing productId metadata; no products can be resolved.");
        }
        return ids;
    }

    private List<Product> findProducts(String query, int topK) {
        List<Long> ids = findProductIds(query, topK);
        if (ids.isEmpty()) return List.of();

        Map<Long, Product> byId = repo.findAllById(ids).stream()
                .collect(Collectors.toMap(Product::getId, p -> p));
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    }

    private ProductCardResponse toCard(Product product) {
        List<ProductVariant> activeVariants = activeVariants(product);
        ProductVariant defaultVariant = activeVariants.stream()
                .min((left, right) -> left.getPrice().compareTo(right.getPrice()))
                .orElse(null);
        List<ProductCardResponse.ColorDot> colors = activeVariants.stream()
                .map(variant -> {
                    String hex = attribute(variant, "colorHex");
                    if (hex == null) return null;
                    return new ProductCardResponse.ColorDot(variant.getId(),
                            attribute(variant, "color"), hex, attribute(variant, "switch"),
                            variant.getPrice(), variant.getCompareAtPrice());
                })
                .filter(Objects::nonNull)
                .collect(Collectors.collectingAndThen(
                        Collectors.toMap(ProductCardResponse.ColorDot::hex, dot -> dot,
                                (first, ignored) -> first, java.util.LinkedHashMap::new),
                        map -> List.copyOf(map.values())));
        ProductImage primaryImage = product.getImages().stream()
                .filter(image -> image.getProductVariant() == null
                        && Boolean.TRUE.equals(image.getIsPrimary()))
                .findFirst().orElse(null);

        return ProductCardResponse.builder()
                .id(product.getId())
                .name(product.getName())
                .slug(product.getSlug())
                .brandName(product.getBrand() == null ? null : product.getBrand().getName())
                .categoryName(product.getCategory().getName())
                .subtitle(defaultVariant == null ? product.getShortDescription()
                        : variantSubtitle(defaultVariant, product.getShortDescription()))
                .price(defaultVariant == null ? null : defaultVariant.getPrice())
                .compareAtPrice(defaultVariant == null ? null : defaultVariant.getCompareAtPrice())
                .defaultVariantId(defaultVariant == null ? null : defaultVariant.getId())
                .inStock(hasStock(product))
                .primaryImageUrl(primaryImage == null ? null : primaryImage.getImageUrl())
                .highlights(specificationHighlights(product))
                .layout(specValue(product, "layout"))
                .connectionType(specValue(product, "connection"))
                .switchType(specValue(product, "switchType"))
                .badge(specValue(product, "badge"))
                .colors(colors)
                .status(product.getStatus())
                .build();
    }

    private String attribute(ProductVariant variant, String name) {
        if (variant.getAttributes() == null) return null;
        Object value = variant.getAttributes().get(name);
        return value == null ? null : value.toString();
    }

    private String variantSubtitle(ProductVariant variant, String fallback) {
        String color = attribute(variant, "color");
        String switchName = attribute(variant, "switch");
        if (color != null && switchName != null) return color + " · " + switchName;
        return fallback;
    }

    private String specValue(Product product, String key) {
        if (product.getSpecifications() == null) return null;
        Object value = product.getSpecifications().get(key);
        return value == null ? null : value.toString();
    }

    private List<String> specificationHighlights(Product product) {
        if (product.getSpecifications() == null) return List.of();
        return List.of("layout", "material", "connectivity").stream()
                .map(product.getSpecifications()::get)
                .filter(Objects::nonNull)
                .map(Object::toString)
                .toList();
    }

    @Transactional
    public void indexAllProducts() {
        List<Product> products = repo.findAll();
        if (products.isEmpty()) return;

        List<Document> documents = products.stream().map(this::toDocument).toList();
        for (int start = 0; start < documents.size(); start += 100) {
            try {
                vectorStore.add(documents.subList(start, Math.min(start + 100, documents.size())));
            } catch (ClientException exception) {
                if (exception.code() != 429) throw exception;
                log.warn("Product indexing stopped at document {} because the Gemini embedding quota is exhausted.",
                        start);
                return;
            }
        }
    }

    @Transactional
    public void indexProduct(Product product) {
        vectorStore.delete(List.of(documentId(product.getId())));
        try {
            vectorStore.add(List.of(toDocument(product)));
        } catch (ClientException exception) {
            if (exception.code() != 429) throw exception;
            log.warn("Skipped vector indexing for product {} because the Gemini embedding quota is exhausted.",
                    product.getId());
        }
    }

    @Transactional
    public void removeProduct(Long productId) {
        vectorStore.delete(List.of(documentId(productId)));
    }

    private Document toDocument(Product product) {
        String variantsText = product.getVariants().stream()
                .filter(this::isActive)
                .map(v -> String.join(" ", v.getName(), v.getSku(),
                        v.getAttributes() == null ? "" : v.getAttributes().toString(),
                        "giá " + v.getPrice(), "tồn kho " + v.getStockQuantity()))
                .collect(Collectors.joining(" "));
        String text = String.join(" ",
                nullToEmpty(product.getName()),
                nullToEmpty(product.getShortDescription()),
                nullToEmpty(product.getDescription()),
                product.getCategory() == null ? "" : nullToEmpty(product.getCategory().getName()),
                product.getBrand() == null ? "" : nullToEmpty(product.getBrand().getName()),
                product.getSpecifications() == null ? "" : product.getSpecifications().toString(),
                variantsText);

        return Document.builder()
                .id(documentId(product.getId()))
                .text(text)
                .metadata("productId", product.getId())
                .build();
    }

    private boolean isActive(Product product) {
        return "ACTIVE".equalsIgnoreCase(product.getStatus());
    }

    private boolean isActive(ProductVariant variant) {
        return "ACTIVE".equalsIgnoreCase(variant.getStatus());
    }

    private List<ProductVariant> activeVariants(Product product) {
        return product.getVariants().stream().filter(this::isActive).toList();
    }

    private boolean hasStock(Product product) {
        return activeVariants(product).stream()
                .anyMatch(v -> v.getStockQuantity() != null && v.getStockQuantity() > 0);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String documentId(Long productId) {
        return java.util.UUID.nameUUIDFromBytes(
                ("product-" + productId).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }
}
