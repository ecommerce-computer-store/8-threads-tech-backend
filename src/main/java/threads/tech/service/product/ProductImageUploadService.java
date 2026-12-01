
package threads.tech.service.product;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import threads.tech.common.service.CloudinaryUploadService;
import threads.tech.dto.response.product.ProductImageUploadResponse;

@Service
@RequiredArgsConstructor
public class ProductImageUploadService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final String FOLDER = "products";

    private final CloudinaryUploadService cloudinaryUploadService;

    public ProductImageUploadResponse upload(MultipartFile file) {
        return cloudinaryUploadService.uploadImage(
                file,
                FOLDER,
                MAX_FILE_SIZE
        );
    }
}
