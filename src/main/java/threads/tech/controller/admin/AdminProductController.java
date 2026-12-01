package threads.tech.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.response.product.AdminProductOptionsResponse;
import threads.tech.dto.response.product.AdminProductPageResponse;
import threads.tech.dto.response.product.ProductImageUploadResponse;
import threads.tech.dto.response.product.ProductResponse;
import threads.tech.service.product.AdminProductService;
import threads.tech.service.product.ProductImageUploadService;

@RestController
@RequestMapping("/api/admin/products")
@RequiredArgsConstructor
public class AdminProductController {
    private final AdminProductService adminProductService;
    private final ProductImageUploadService productImageUploadService;

    @PostMapping("/images")
    public ResponseEntity<ApiResponse<ProductImageUploadResponse>> uploadProductImage(
            @RequestParam(value = "file", required = false) MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success(
                "Tải ảnh sản phẩm lên Cloudinary thành công",
                productImageUploadService.upload(file)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<AdminProductPageResponse>> getProducts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDirection,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String stockStatus) {
        return ResponseEntity.ok(ApiResponse.success(adminProductService.getProducts(
                page, size, sortBy, sortDirection, search, categoryId, status, stockStatus)));
    }

    @GetMapping("/options")
    public ResponseEntity<ApiResponse<AdminProductOptionsResponse>> getOptions() {
        return ResponseEntity.ok(ApiResponse.success(adminProductService.getOptions()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProductResponse>> getProduct(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy thông tin sản phẩm thành công", adminProductService.getProduct(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProductResponse>> createProduct(
            @Valid @RequestBody ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Thêm sản phẩm thành công", adminProductService.createProduct(request)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ProductResponse>> updateProduct(
            @PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Cập nhật sản phẩm thành công", adminProductService.updateProduct(id, request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteProduct(@PathVariable Long id) {
        adminProductService.deleteProduct(id);
        return ResponseEntity.ok(ApiResponse.success("Xóa sản phẩm thành công", null));
    }
}
