
package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.category.CategoryRequest;
import threads.tech.dto.response.category.CategoryResponse;
import threads.tech.entity.Category;
import threads.tech.repository.CategoryRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryService {

    private final CategoryRepository categoryRepository;

    // READ: Lấy tất cả Category
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAll() {
        return categoryRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // READ: Lấy Category theo ID
    @Transactional(readOnly = true)
    public CategoryResponse getById(Long id) {
        return toResponse(findCategory(id));
    }

    // CREATE: Thêm Category
    public CategoryResponse create(CategoryRequest request) {

        if (categoryRepository.existsBySlug(request.getSlug())) {
            throw new RuntimeException("Slug đã tồn tại");
        }

        Category category = new Category();

        category.setName(request.getName());
        category.setSlug(request.getSlug());
        category.setDescription(request.getDescription());
        category.setStatus(
                request.getStatus() == null ? "ACTIVE" : request.getStatus()
        );

        if (request.getParentId() != null) {
            category.setParent(findCategory(request.getParentId()));
        }

        validateStatus(category.getStatus());

        return toResponse(categoryRepository.save(category));
    }

    // UPDATE: Cập nhật Category
    public CategoryResponse update(Long id, CategoryRequest request) {

        Category category = findCategory(id);

        if (categoryRepository.existsBySlugAndIdNot(
                request.getSlug(), id)) {
            throw new RuntimeException("Slug đã tồn tại");
        }

        category.setName(request.getName());
        category.setSlug(request.getSlug());
        category.setDescription(request.getDescription());

        if (request.getStatus() != null) {
            validateStatus(request.getStatus());
            category.setStatus(request.getStatus());
        }

        if (request.getParentId() != null) {

            Category parent = findCategory(request.getParentId());

            validateParent(id, parent);

            category.setParent(parent);

        } else {
            category.setParent(null);
        }

        return toResponse(categoryRepository.save(category));
    }

    // DELETE: Xóa Category
    public void delete(Long id) {
        Category category = findCategory(id);
        categoryRepository.delete(category);
    }

    // Tìm Category theo ID
    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() ->
                        new RuntimeException("Không tìm thấy Category: " + id));
    }

    // Chuyển Entity sang Response DTO
    private CategoryResponse toResponse(Category category) {

        return CategoryResponse.builder()
                .id(category.getId())
                .parentId(
                        category.getParent() == null
                                ? null
                                : category.getParent().getId()
                )
                .parentName(
                        category.getParent() == null
                                ? null
                                : category.getParent().getName()
                )
                .name(category.getName())
                .slug(category.getSlug())
                .description(category.getDescription())
                .status(category.getStatus())
                .build();
    }

    // Kiểm tra trạng thái
    private void validateStatus(String status) {
        if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
            throw new RuntimeException(
                    "Status chỉ nhận ACTIVE hoặc INACTIVE"
            );
        }
    }

    // Không cho phép danh mục con trở thành cha của chính nó
    private void validateParent(Long categoryId, Category parent) {

        Category current = parent;

        while (current != null) {

            if (current.getId().equals(categoryId)) {
                throw new RuntimeException(
                        "Không thể chọn danh mục con làm danh mục cha"
                );
            }

            current = current.getParent();
        }
    }
}
