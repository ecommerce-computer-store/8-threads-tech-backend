package threads.tech.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.common.api.PageResponse;
import threads.tech.common.constant.PagingConstants;
import threads.tech.dto.request.product.ProductRequest;
import threads.tech.dto.request.product.CreateProductReviewRequest;
import threads.tech.dto.response.product.ProductCardResponse;
import threads.tech.dto.response.product.ProductDetailResponse;
import threads.tech.dto.response.product.ProductResponse;
import threads.tech.dto.response.product.ProductReviewResponse;
import threads.tech.repository.spec.ProductSpecifications;
import threads.tech.service.product.ProductDetailService;
import threads.tech.service.product.ProductQueryService;
import threads.tech.service.product.ProductService;
import threads.tech.service.product.ProductReviewService;
import threads.tech.service.product.ProductSematicSearchService;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;
    private final ProductQueryService productQueryService;
    private final ProductDetailService productDetailService;
    private final ProductReviewService productReviewService;
    private final ProductSematicSearchService productSematicSearchService;

    // GET: Lấy danh sách sản phẩm

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ProductCardResponse>>> getAll(
            @RequestParam(defaultValue = PagingConstants.DEFAULT_PAGE_NUMBER)
            int page,

            @RequestParam(defaultValue = PagingConstants.DEFAULT_PAGE_SIZE)
            int size,

            @RequestParam(defaultValue = PagingConstants.DEFAULT_SORT_BY)
            String sortBy,

            @RequestParam(defaultValue = PagingConstants.DEFAULT_SORT_DIRECTION)
            String sortDirection,

            @RequestParam(required = false)
            String search,

            @RequestParam(required = false)
            Long categoryId,

            @RequestParam(required = false)
            BigDecimal minPrice,

            @RequestParam(required = false)
            BigDecimal maxPrice,

            @RequestParam(required = false)
            String layout,

            @RequestParam(required = false)
            String connectionType,

            @RequestParam(required = false)
            String switchType,

            @RequestParam(required = false)
            Boolean inStock
    ) {
        return ResponseEntity.ok(
                ApiResponse.success(
                        productQueryService.getAll(
                                page, size, sortBy, sortDirection,
                                search, categoryId, minPrice, maxPrice,
                                layout, connectionType, switchType, inStock
                        )
                )
        );
    }

    // MỚI - GET: Trang chi tiết cho khách (theo slug), gồm cả đánh giá trang đầu
    @GetMapping("/slug/{slug}")
    public ResponseEntity<ApiResponse<ProductDetailResponse>> getDetail(
            @PathVariable String slug) {

        return ResponseEntity.ok(
                ApiResponse.success(productDetailService.getBySlug(slug))
        );
    }

    /** Semantic product search backed by the configured VectorStore. */
    @GetMapping("/semantic-search")
    public ResponseEntity<ApiResponse<List<ProductCardResponse>>> semanticSearch(
            @RequestParam String query,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String layout,
            @RequestParam(required = false) String connectionType,
            @RequestParam(required = false) String switchType) {
        // search = null: phần "hiểu câu hỏi" do vector DB lo; inStock = true như cũ
        ProductSpecifications.Filter filter = new ProductSpecifications.Filter(
                null, categoryId, minPrice, maxPrice, layout, connectionType, switchType, true);
        List<ProductCardResponse> results = productSematicSearchService.searchForApi(query, filter);
        return ResponseEntity.ok(ApiResponse.success("Tìm kiếm ngữ nghĩa thành công", results));
    }

    // MỚI - GET: "Xem thêm" đánh giá (page 1, 2, ...)
    @GetMapping("/{id}/reviews")
    public ResponseEntity<ApiResponse<ProductDetailResponse.ReviewBlock>> getReviews(
            @PathVariable Long id,  
            @RequestParam(defaultValue = "0") int page) {

        return ResponseEntity.ok(
                ApiResponse.success(productDetailService.getReviews(id, page))
        );
    }

    @PostMapping("/{id}/reviews")
    public ResponseEntity<ApiResponse<ProductReviewResponse>> createReview(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody CreateProductReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Đánh giá sản phẩm thành công",
                        productReviewService.createReview(authentication.getName(), id, request)
                )
        );
    }

    // GET: Lấy sản phẩm theo ID (giữ cho admin)
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProductResponse>> getById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Lấy thông tin sản phẩm thành công",
                        productService.getById(id)
                )
        );
    }

    // POST: Thêm sản phẩm
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProductResponse>> create(
            @RequestBody ProductRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success(
                        "Thêm sản phẩm thành công",
                        productService.create(request)
                )
        );
    }

    @PostMapping("/bulk")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<List<ProductResponse>>> createMany(
            @RequestBody List<ProductRequest> requests) {

        List<ProductResponse> products = productService.createMany(requests);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Thêm danh sách sản phẩm thành công",
                        products
                ));
    }

    // PUT: Cập nhật sản phẩm
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<ProductResponse>> update(
            @PathVariable Long id,
            @RequestBody ProductRequest request) {

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Cập nhật sản phẩm thành công",
                        productService.update(id, request)
                )
        );
    }

    // DELETE: Xóa sản phẩm
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Void>> delete(
            @PathVariable Long id) {

        productService.delete(id);

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Xóa sản phẩm thành công",
                        null
                )
        );
    }
}
