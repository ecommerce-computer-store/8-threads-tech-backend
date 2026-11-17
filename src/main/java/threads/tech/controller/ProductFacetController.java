package threads.tech.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import threads.tech.common.api.ApiResponse;
import threads.tech.dto.response.product.CategoryFacetsResponse;
import threads.tech.service.product.CategoryFacetService;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductFacetController {

    private final CategoryFacetService categoryFacetService;

    @GetMapping("/category-filters")
    public ResponseEntity<ApiResponse<CategoryFacetsResponse>> getCategoryFilters(
            @RequestParam(required = false) Long parentId) {
        return ResponseEntity.ok(
                ApiResponse.success(categoryFacetService.getFacets(parentId)));
    }
}