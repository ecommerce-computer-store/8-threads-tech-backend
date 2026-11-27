package threads.tech.dto.request.product;

import lombok.Data;

@Data
public class ProductImageRequest {
    private String imageUrl;
    private String publicId;
    private Boolean isPrimary;
    private Integer sortOrder;
    private Long variantId;
    private String variantSku;
}
