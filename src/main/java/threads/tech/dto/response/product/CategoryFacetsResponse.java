package threads.tech.dto.response.product;

import java.util.List;

public record CategoryFacetsResponse(Long total, List<CategoryFacetItem> items) {}