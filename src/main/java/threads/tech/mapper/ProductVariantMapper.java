package threads.tech.mapper;

import org.mapstruct.*;
import threads.tech.dto.request.product.ProductVariantRequest;
import threads.tech.dto.response.product.ProductVariantResponse;
import threads.tech.entity.ProductVariant;

@Mapper(
        componentModel = "spring",
        builder = @Builder(disableBuilder = true)
)
public interface ProductVariantMapper {

    ProductVariantResponse toResponse(ProductVariant variant);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "product", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    ProductVariant toEntity(ProductVariantRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "product", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(
            ProductVariantRequest request,
            @MappingTarget ProductVariant variant
    );
}