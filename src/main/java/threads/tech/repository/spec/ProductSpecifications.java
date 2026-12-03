package threads.tech.repository.spec;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import threads.tech.entity.Category;
import threads.tech.entity.Product;
import threads.tech.entity.ProductVariant;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ProductSpecifications {

    private static final String ACTIVE = "ACTIVE";

    private ProductSpecifications() {
    }

    /** Tham số lọc từ API GET /api/products. */
    public record Filter(
            String search,
            Long categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String layout,          // nhiều giá trị cách nhau dấu phẩy: "75%,tkl"
            String connectionType,
            String switchType,
            Boolean inStock
    ) {
    }

    /** Ghép các điều kiện có giá trị thành một Specification. */
    public static Specification<Product> of(Filter f) {
        List<Specification<Product>> specs = new ArrayList<>();
        specs.add(isActive());

        if (hasText(f.search())) specs.add(keyword(f.search()));
        if (f.categoryId() != null) specs.add(inCategory(f.categoryId()));
        if (f.minPrice() != null || f.maxPrice() != null) specs.add(priceBetween(f.minPrice(), f.maxPrice()));
        if (hasText(f.layout())) specs.add(layoutIn(f.layout()));
        if (hasText(f.connectionType())) specs.add(specEquals("connection", f.connectionType()));
        if (hasText(f.switchType())) specs.add(switchType(f.switchType()));
        if (f.inStock() != null) specs.add(inStock(f.inStock()));

        return Specification.allOf(specs);
    }

    // ==================== Từng điều kiện ====================

    public static Specification<Product> isActive() {
        return (p, q, cb) -> cb.equal(p.get("status"), ACTIVE);
    }

    /** Tên, slug hoặc mô tả ngắn chứa từ khóa (không phân biệt hoa thường). */
    public static Specification<Product> keyword(String search) {
        String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        return (p, q, cb) -> cb.or(
                cb.like(cb.lower(p.get("name")), like),
                cb.like(cb.lower(p.get("slug")), like),
                cb.like(cb.lower(cb.coalesce(p.get("shortDescription"), "")), like)
        );
    }

    /** Thuộc danh mục, hoặc danh mục con của nó. */
    public static Specification<Product> inCategory(Long categoryId) {
        return (p, q, cb) -> {
            Join<Product, Category> c = p.join("category");
            return cb.or(
                    cb.equal(c.get("id"), categoryId),
                    cb.equal(c.get("parent").get("id"), categoryId)
            );
        };
    }

    /** Có ít nhất một biến thể đang bán nằm trong khoảng giá. */
    public static Specification<Product> priceBetween(BigDecimal min, BigDecimal max) {
        return (p, q, cb) -> {
            Subquery<Long> sq = q.subquery(Long.class);
            Root<ProductVariant> v = sq.from(ProductVariant.class);
            List<jakarta.persistence.criteria.Predicate> conds = new ArrayList<>(List.of(
                    cb.equal(v.get("product"), p),
                    cb.equal(v.get("status"), ACTIVE)
            ));
            if (min != null) conds.add(cb.ge(v.get("price"), min));
            if (max != null) conds.add(cb.le(v.get("price"), max));
            sq.select(v.get("id")).where(conds.toArray(jakarta.persistence.criteria.Predicate[]::new));
            return cb.exists(sq);
        };
    }

    /** specifications.layout thuộc danh sách người dùng chọn. */
    public static Specification<Product> layoutIn(String layouts) {
        return (p, q, cb) -> cb.gt(
                cb.function("find_in_set", Integer.class,
                        specText(p, cb, "layout"),
                        cb.literal(layouts.trim().toLowerCase(Locale.ROOT))),
                0
        );
    }

    /** specifications.<key> bằng giá trị (không phân biệt hoa thường). */
    public static Specification<Product> specEquals(String key, String value) {
        return (p, q, cb) -> cb.equal(specText(p, cb, key), value.trim().toLowerCase(Locale.ROOT));
    }

    /** Switch ghi ở thông số sản phẩm, hoặc ở thuộc tính một biến thể đang bán. */
    public static Specification<Product> switchType(String switchType) {
        String value = switchType.trim().toLowerCase(Locale.ROOT);
        return (p, q, cb) -> {
            Subquery<Long> sq = q.subquery(Long.class);
            Root<ProductVariant> v = sq.from(ProductVariant.class);
            sq.select(v.get("id")).where(
                    cb.equal(v.get("product"), p),
                    cb.equal(v.get("status"), ACTIVE),
                    cb.like(jsonText(cb, v.get("attributes"), "switch"), "%" + value + "%")
            );
            return cb.or(cb.equal(specText(p, cb, "switchType"), value), cb.exists(sq));
        };
    }

    /** true: còn ít nhất một biến thể có hàng; false: hết hàng toàn bộ. */
    public static Specification<Product> inStock(boolean inStock) {
        return (p, q, cb) -> {
            Subquery<Long> sq = q.subquery(Long.class);
            Root<ProductVariant> v = sq.from(ProductVariant.class);
            sq.select(v.get("id")).where(
                    cb.equal(v.get("product"), p),
                    cb.equal(v.get("status"), ACTIVE),
                    cb.gt(v.get("stockQuantity"), 0)
            );
            return inStock ? cb.exists(sq) : cb.not(cb.exists(sq));
        };
    }

    /**
     * Sắp xếp theo giá thấp nhất của biến thể đang bán (không làm được bằng Sort
     * vì là subquery). Không áp dụng cho câu đếm.
     */
    public static Specification<Product> orderByMinPrice(boolean asc) {
        return (p, q, cb) -> {
            if (Long.class.equals(q.getResultType()) || long.class.equals(q.getResultType())) {
                return null; // câu COUNT: không cần ORDER BY
            }
            Subquery<BigDecimal> minPrice = q.subquery(BigDecimal.class);
            Root<ProductVariant> v = minPrice.from(ProductVariant.class);
            minPrice.select(cb.min(v.get("price"))).where(
                    cb.equal(v.get("product"), p),
                    cb.equal(v.get("status"), ACTIVE)
            );
            q.orderBy(
                    asc ? cb.asc(minPrice) : cb.desc(minPrice),
                    cb.desc(p.get("createdAt")),
                    cb.desc(p.get("id"))
            );
            return null;
        };
    }

    // ==================== Tiện ích JSON (MariaDB) ====================

    private static Expression<String> specText(Root<Product> p, CriteriaBuilder cb, String key) {
        return jsonText(cb, p.get("specifications"), key);
    }

    /** lower(json_unquote(json_extract(column, '$.key'))) */
    private static Expression<String> jsonText(CriteriaBuilder cb, Expression<?> json, String key) {
        Expression<String> raw = cb.function("json_extract", String.class, json, cb.literal("$." + key));
        return cb.lower(cb.function("json_unquote", String.class, raw));
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}