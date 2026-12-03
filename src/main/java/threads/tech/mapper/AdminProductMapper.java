package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import threads.tech.dto.response.product.AdminProductListItemResponse;
import threads.tech.dto.response.product.AdminProductOptionsResponse;
import threads.tech.entity.Brand;
import threads.tech.entity.Category;
import threads.tech.entity.Product;
import threads.tech.entity.ProductImage;
import threads.tech.entity.ProductVariant;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Mapper(componentModel = "spring")
public interface AdminProductMapper {

    /** Ngưỡng sắp hết hàng; service dùng chung giá trị này khi lọc. */
    int LOW_STOCK_THRESHOLD = 5;

    @Mapping(target = "brandId", source = "brand.id")
    @Mapping(target = "brandName", source = "brand.name")
    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "imageUrl", expression = "java(primaryImageUrl(product))")
    @Mapping(target = "variantCount", expression = "java(product.getVariants().size())")
    @Mapping(target = "imageCount", expression = "java(product.getImages().size())")
    @Mapping(target = "minPrice", expression = "java(minActivePrice(product))")
    @Mapping(target = "minCompareAtPrice", expression = "java(minActiveCompareAtPrice(product))")
    @Mapping(target = "stockQuantity", expression = "java(activeStock(product))")
    @Mapping(target = "stockStatus", expression = "java(stockStatus(activeStock(product)))")
    AdminProductListItemResponse toListItem(Product product);

    AdminProductOptionsResponse.Option toOption(Category category);

    AdminProductOptionsResponse.Option toOption(Brand brand);

    // ===== Helper =====

    default List<ProductVariant> activeVariants(Product product) {
        return product.getVariants().stream()
                .filter(variant -> "ACTIVE".equals(variant.getStatus()))
                .toList();
    }

    default int activeStock(Product product) {
        return activeVariants(product).stream()
                .map(ProductVariant::getStockQuantity)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
    }

    default BigDecimal minActivePrice(Product product) {
        return activeVariants(product).stream()
                .map(ProductVariant::getPrice)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);
    }

    default BigDecimal minActiveCompareAtPrice(Product product) {
        return activeVariants(product).stream()
                .map(ProductVariant::getCompareAtPrice)
                .filter(Objects::nonNull)
                .min(BigDecimal::compareTo)
                .orElse(null);
    }

    default String stockStatus(int stockQuantity) {
        return stockQuantity == 0 ? "OUT_OF_STOCK"
                : stockQuantity <= LOW_STOCK_THRESHOLD ? "LOW_STOCK" : "IN_STOCK";
    }

    /** Ảnh chính trước, rồi theo sortOrder, rồi theo id. */
    default String primaryImageUrl(Product product) {
        return product.getImages().stream()
                .sorted(Comparator
                        .comparing((ProductImage image) -> !Boolean.TRUE.equals(image.getIsPrimary()))
                        .thenComparing(ProductImage::getSortOrder)
                        .thenComparing(ProductImage::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);
    }
}
