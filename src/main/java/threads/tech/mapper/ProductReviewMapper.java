package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import threads.tech.dto.response.product.ProductReviewResponse;
import threads.tech.entity.ProductReview;

@Mapper(componentModel = "spring")
public interface ProductReviewMapper {

    @Mapping(target = "productId", source = "product.id")
    @Mapping(target = "orderItemId", source = "orderItem.id")
    ProductReviewResponse toResponse(ProductReview review);
}
