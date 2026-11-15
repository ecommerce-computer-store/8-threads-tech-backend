
package threads.tech.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.category.CategoryRequest;
import threads.tech.dto.response.category.CategoryResponse;
import threads.tech.service.CategoryService;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    // GET: Lấy tất cả
    @GetMapping
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> getAll() {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Lấy danh sách Category thành công",
                        categoryService.getAll()
                )
        );
    }

    // GET: Lấy theo ID
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CategoryResponse>> getById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Lấy Category thành công",
                        categoryService.getById(id)
                )
        );
    }

    // GET: Lấy danh sách danh mục cha
    @GetMapping("/parents")
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> getParentCategories() {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Lấy danh sách danh mục cha thành công",
                        categoryService.getParentCategories()
                )
        );
    }

    // POST: Thêm mới
    @PostMapping
    public ResponseEntity<ApiResponse<CategoryResponse>> create(
            @RequestBody CategoryRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Thêm Category thành công",
                        categoryService.create(request)
                ));
    }

    // PUT: Cập nhật
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CategoryResponse>> update(
            @PathVariable Long id,
            @RequestBody CategoryRequest request) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Cập nhật Category thành công",
                        categoryService.update(id, request)
                )
        );
    }

    // DELETE: Xóa
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(
            @PathVariable Long id) {

        categoryService.delete(id);

        return ResponseEntity.ok(
                ApiResponse.success("Xóa Category thành công", null)
        );
    }
}
