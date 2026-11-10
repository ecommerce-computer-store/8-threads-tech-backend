package threads.tech.dto.response.product;

public final class ProductDetailRows {
    private ProductDetailRows() {}

    public record ImageRow(Long variantId, String url, Boolean primary) {}

    public record RatingRow(Integer rating, Long count) {}
}