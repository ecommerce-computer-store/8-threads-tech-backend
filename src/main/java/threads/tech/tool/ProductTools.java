package threads.tech.tool;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import threads.tech.service.product.ProductService;

import java.util.List;

@Component
public class ProductTools {

    private final ProductService productService;

    public ProductTools(ProductService productService) {
        this.productService = productService;
    }

    @Tool(description = "Tìm sản phẩm đang bán theo tên hoặc thông số. Trả danh sách rỗng nếu không tìm thấy.")
    public List<ProductService.ProductDto> searchProducts(
            @ToolParam(description = "Tên hoặc thông số cần tìm") String keyword
    ) {
        return productService.searchForChatbot(keyword, 5);
    }
}
