package threads.tech.dto.response.product;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductDetailResponse {

    private Long id;
    private String slug;
    private String name;
    private String brandName;
    private String categoryName;
    private String badge;
    private String shortDescription;
    private String description;
    private List<String> features;

    private Hero hero;
    private Long defaultVariantId;
    private List<Variant> variants;
    private ReviewBlock reviews;

    public record Hero(String titleMain, String titleAccent,
                       String statValue, String statLabel, List<String> slides) {}

    public record Variant(Long id, String color, String colorHex,
                          String switchName, String switchDesc,
                          String tagline, String glow,
                          BigDecimal price, BigDecimal compareAtPrice,
                          boolean inStock, List<String> images) {}

    // summary = null khi dùng cho API "xem thêm" (trang > 0)
    public record ReviewBlock(Summary summary, List<Review> items, boolean hasNext) {}

    public record Summary(double average, long total, List<Bucket> distribution) {}

    public record Bucket(int stars, long count) {}

    public record Review(Long id, String reviewerName, String productName,
                         Integer rating, String comment, List<String> tags,
                         LocalDateTime createdAt) {}
}