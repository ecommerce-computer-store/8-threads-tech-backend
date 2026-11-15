package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import threads.tech.dto.request.category.CategoryRequest;
import threads.tech.dto.response.category.CategoryResponse;
import threads.tech.entity.Category;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;
import threads.tech.mapper.CategoryMapper;
import threads.tech.repository.CategoryRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final CategoryMapper categoryMapper;

    // Lấy danh sách
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAll() {
        return categoryRepository.findAll()
                .stream()
                .map(categoryMapper::toResponse)
                .toList();
    }

    // Lấy theo ID
    @Transactional(readOnly = true)
    public CategoryResponse getById(Long id) {
        return categoryMapper.toResponse(findCategory(id));
    }

    // Thêm
    public CategoryResponse create(CategoryRequest request) {

        if (categoryRepository.existsBySlug(request.getSlug())) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Slug danh mục đã tồn tại"
            );
        }

        validateStatus(request.getStatus());

        Category category = categoryMapper.toEntity(request);
        category.setParent(findParent(request.getParentId()));
        category.setStatus(getStatus(request.getStatus()));

        return categoryMapper.toResponse(
                categoryRepository.save(category)
        );
    }

    // Cập nhật
    public CategoryResponse update(Long id, CategoryRequest request) {

        Category category = findCategory(id);

        if (categoryRepository.existsBySlugAndIdNot(
                request.getSlug(), id)) {

            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Slug danh mục đã tồn tại"
            );
        }

        validateStatus(request.getStatus());
        validateParent(request.getParentId(), id);

        categoryMapper.updateEntity(request, category);
        category.setParent(findParent(request.getParentId()));
        category.setStatus(getStatus(request.getStatus()));

        return categoryMapper.toResponse(
                categoryRepository.save(category)
        );
    }

    // Lấy danh sách danh mục cha
    @Transactional(readOnly = true)
    public List<CategoryResponse> getParentCategories() {
        return categoryRepository
                .findByParentIsNullAndStatus("ACTIVE")
                .stream()
                .map(categoryMapper::toResponse)
                .toList();
    }

    // Xóa
    public void delete(Long id) {
        Category category = findCategory(id);
        categoryRepository.delete(category);
    }

    // Tìm danh mục
    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy danh mục với ID: " + id
                ));
    }

    // Tìm danh mục cha
    private Category findParent(Long parentId) {
        if (parentId == null) {
            return null;
        }

        return findCategory(parentId);
    }

    // Không cho phép danh mục làm cha của chính nó hoặc hậu duệ của nó
    private void validateParent(Long parentId, Long currentId) {

        if (parentId == null) {
            return;
        }

        Category parent = findCategory(parentId);

        while (parent != null) {

            if (parent.getId().equals(currentId)) {
                throw new BusinessException(
                        ErrorCode.INVALID_REQUEST,
                        "Không thể chọn danh mục con làm danh mục cha"
                );
            }

            parent = parent.getParent();
        }
    }

    private void validateStatus(String status) {
        if (status != null
                && !status.isBlank()
                && !status.equals("ACTIVE")
                && !status.equals("INACTIVE")) {

            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Trạng thái chỉ được ACTIVE hoặc INACTIVE"
            );
        }
    }

    private String getStatus(String status) {
        return status == null || status.isBlank()
                ? "ACTIVE"
                : status;
    }
}
