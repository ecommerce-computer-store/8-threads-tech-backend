package threads.tech.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Builder;
import threads.tech.dto.request.category.CategoryRequest;
import threads.tech.dto.response.category.CategoryResponse;
import threads.tech.entity.Category;

@Mapper(
        componentModel = "spring",
        builder = @Builder(disableBuilder = true)
)
public interface CategoryMapper {

    // Entity -> Response DTO
    @Mapping(target = "parentId", source = "parent.id")
    @Mapping(target = "parentName", source = "parent.name")
    CategoryResponse toResponse(Category category);

    // Request DTO -> Entity
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "parent", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Category toEntity(CategoryRequest request);

    // Cập nhật Entity từ Request DTO
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "parent", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void updateEntity(
            CategoryRequest request,
            @MappingTarget Category category
    );
}