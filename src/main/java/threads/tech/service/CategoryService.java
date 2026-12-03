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
import threads.tech.repository.ProductRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final CategoryMapper categoryMapper;
    private final ProductRepository productRepository;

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
        validateRequest(request);
        String name = request.getName().trim();
        String slug = request.getSlug().trim();

        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Tên danh mục đã tồn tại"
            );
        }

        if (categoryRepository.existsBySlug(slug)) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Slug danh mục đã tồn tại"
            );
        }

        validateStatus(request.getStatus());

        Category category = categoryMapper.toEntity(request);
        category.setName(name);
        category.setSlug(slug);
        category.setParent(findParent(request.getParentId()));
        category.setStatus(getStatus(request.getStatus()));

        return categoryMapper.toResponse(
                categoryRepository.save(category)
        );
    }

    // Cập nhật
    public CategoryResponse update(Long id, CategoryRequest request) {
        validateRequest(request);
        String name = request.getName().trim();
        String slug = request.getSlug().trim();

        Category category = findCategory(id);

        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Tên danh mục đã tồn tại"
            );
        }

        if (categoryRepository.existsBySlugAndIdNot(slug, id)) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Slug danh mục đã tồn tại"
            );
        }

        validateStatus(request.getStatus());
        validateParent(request.getParentId(), id);

        categoryMapper.updateEntity(request, category);
        category.setName(name);
        category.setSlug(slug);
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
        if (productRepository.existsByCategoryId(id)) {
            throw new BusinessException(
                    ErrorCode.DUPLICATE_RESOURCE,
                    "Không thể xóa danh mục đang có sản phẩm"
            );
        }
        categoryRepository.delete(category);
    }

    private void validateRequest(CategoryRequest request) {
        if (request == null || request.getName() == null || request.getName().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Tên danh mục không được để trống");
        }
        String name = request.getName().trim();
        if (name.length() < 2 || name.length() > 120) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Tên danh mục phải từ 2 đến 120 ký tự");
        }
        if (request.getSlug() == null || request.getSlug().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Slug danh mục không được để trống");
        }
        String slug = request.getSlug().trim();
        if (slug.length() < 2 || slug.length() > 150 || !slug.matches("^[a-z0-9-]+$")) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Slug danh mục phải từ 2 đến 150 ký tự và chỉ chứa a-z, 0-9, -"
            );
        }
        if (request.getDescription() != null && request.getDescription().trim().length() > 500) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Mô tả danh mục tối đa 500 ký tự");
        }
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
