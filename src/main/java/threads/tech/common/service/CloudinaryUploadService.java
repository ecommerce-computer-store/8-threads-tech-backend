package threads.tech.common.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import threads.tech.config.CloudinaryProperties;
import threads.tech.dto.response.product.ProductImageUploadResponse;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class CloudinaryUploadService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private final Cloudinary cloudinary;
    private final CloudinaryProperties properties;

    public ProductImageUploadResponse uploadImage(
            MultipartFile file,
            String folder,
            long maxFileSize
    ) {
        validateFile(file, maxFileSize);

        if (folder == null || folder.isBlank()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Thư mục upload không hợp lệ"
            );
        }

        if (!properties.isConfigured()) {
            throw new BusinessException(
                    ErrorCode.IMAGE_UPLOAD_NOT_CONFIGURED,
                    "Dịch vụ tải ảnh chưa được cấu hình"
            );
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            log.warn("Cannot read upload file: {}", ex.getClass().getSimpleName());
            throw uploadFailed();
        }

        if (!isSupportedImage(file.getContentType(), bytes)) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Chỉ chấp nhận ảnh JPEG, PNG hoặc WebP hợp lệ"
            );
        }

        try {
            Map<?, ?> result = cloudinary.uploader().upload(
                    bytes,
                    ObjectUtils.asMap(
                            "folder", folder,
                            "resource_type", "image"
                    )
            );

            if (result == null
                    || !(result.get("secure_url") instanceof String url)
                    || url.isBlank()
                    || !(result.get("public_id") instanceof String publicId)
                    || publicId.isBlank()) {
                throw uploadFailed();
            }

            return ProductImageUploadResponse.builder()
                    .imageUrl(url)
                    .publicId(publicId)
                    .build();

        } catch (IOException | RuntimeException ex) {
            log.warn("Cloudinary upload failed: {}",
                    ex.getClass().getSimpleName());

            throw uploadFailed();
        }
    }

    private void validateFile(MultipartFile file, long maxFileSize) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Vui lòng chọn ảnh để tải lên"
            );
        }

        if (maxFileSize <= 0 || file.getSize() > maxFileSize) {
            throw new BusinessException(
                    ErrorCode.INVALID_REQUEST,
                    "Dung lượng ảnh vượt quá giới hạn cho phép"
            );
        }
    }

    private boolean isSupportedImage(String contentType, byte[] bytes) {
        if (contentType == null
                || !ALLOWED_CONTENT_TYPES.contains(
                contentType.toLowerCase(Locale.ROOT))) {
            return false;
        }

        return switch (contentType.toLowerCase(Locale.ROOT)) {
            case "image/jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;

            case "image/png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 'P'
                    && bytes[2] == 'N'
                    && bytes[3] == 'G'
                    && (bytes[4] & 0xFF) == 0x0D
                    && (bytes[5] & 0xFF) == 0x0A
                    && (bytes[6] & 0xFF) == 0x1A
                    && (bytes[7] & 0xFF) == 0x0A;

            case "image/webp" -> bytes.length >= 12
                    && bytes[0] == 'R'
                    && bytes[1] == 'I'
                    && bytes[2] == 'F'
                    && bytes[3] == 'F'
                    && bytes[8] == 'W'
                    && bytes[9] == 'E'
                    && bytes[10] == 'B'
                    && bytes[11] == 'P';

            default -> false;
        };
    }

    private BusinessException uploadFailed() {
        return new BusinessException(
                ErrorCode.IMAGE_UPLOAD_FAILED,
                "Không thể tải ảnh lên Cloudinary"
        );
    }
}

