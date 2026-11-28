package threads.tech.service.product;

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
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductImageUploadService {
    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final Pattern HTTP_STATUS_PATTERN = Pattern.compile(
            "(?i)status code\\s*[-:]\\s*(\\d{3})");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp");

    private final Cloudinary cloudinary;
    private final CloudinaryProperties properties;

    public ProductImageUploadResponse upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw invalidRequest("Vui lòng chọn ảnh sản phẩm để tải lên");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw invalidRequest("Dung lượng ảnh tải lên tối đa là 10 MB");
        }
        if (!properties.isConfigured()) {
            throw new BusinessException(
                    ErrorCode.IMAGE_UPLOAD_NOT_CONFIGURED,
                    "Dịch vụ tải ảnh chưa được cấu hình");
        }

        byte[] imageBytes;
        try {
            imageBytes = file.getBytes();
        } catch (IOException ex) {
            log.warn("Could not read uploaded product image ({})", ex.getClass().getSimpleName());
            throw uploadFailed();
        }

        if (!isSupportedImage(file.getContentType(), imageBytes)) {
            throw invalidRequest("Chỉ chấp nhận ảnh JPEG, PNG hoặc WebP hợp lệ");
        }

        Map<?, ?> result;
        try {
            result = cloudinary.uploader().upload(imageBytes, ObjectUtils.asMap(
                    "folder", "products",
                    "resource_type", "image"));
        } catch (IOException | RuntimeException ex) {
            log.warn("Cloudinary product image upload failed: type={}, cause={}",
                    ex.getClass().getSimpleName(), describeFailure(ex));
            throw uploadFailed();
        }

        if (result == null) {
            log.error("Cloudinary returned no product image result");
            throw uploadFailed();
        }

        Object imageUrl = result.get("secure_url");
        Object publicId = result.get("public_id");
        if (!(imageUrl instanceof String url) || url.isBlank()
                || !(publicId instanceof String id) || id.isBlank()) {
            log.error("Cloudinary returned an incomplete product image result");
            throw uploadFailed();
        }

        return ProductImageUploadResponse.builder()
                .imageUrl(url)
                .publicId(id)
                .build();
    }

    private boolean isSupportedImage(String contentType, byte[] bytes) {
        if (contentType == null
                || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            return false;
        }

        return switch (contentType.toLowerCase(Locale.ROOT)) {
            case "image/jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "image/png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                    && (bytes[4] & 0xFF) == 0x0D
                    && (bytes[5] & 0xFF) == 0x0A
                    && (bytes[6] & 0xFF) == 0x1A
                    && (bytes[7] & 0xFF) == 0x0A;
            case "image/webp" -> bytes.length >= 12
                    && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    private BusinessException invalidRequest(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }

    private BusinessException uploadFailed() {
        return new BusinessException(
                ErrorCode.IMAGE_UPLOAD_FAILED,
                "Không thể tải ảnh lên Cloudinary");
    }

    static String describeFailure(Throwable exception) {
        Integer httpStatus = findHttpStatus(exception);
        if (httpStatus != null) {
            return describeHttpFailure(httpStatus);
        }
        if (hasMessage(exception, "invalid signature")) {
            return "Cloudinary rejected the signature; verify the API secret";
        }
        if (hasMessage(exception, "invalid api key", "invalid api_key", "unauthorized", "authentication")) {
            return "Cloudinary rejected the credentials; verify the API key and secret";
        }
        if (hasMessage(exception, "unknown cloud", "cloud name")) {
            return "Cloudinary rejected the cloud name; verify CLOUDINARY_CLOUD_NAME";
        }
        if (hasMessage(exception, "rate limit", "quota exceeded", "upload limit")) {
            return "Cloudinary account upload quota or rate limit was reached";
        }
        if (hasMessage(exception, "file size too large", "file is too large")) {
            return "Cloudinary rejected the image size";
        }
        if (hasMessage(exception, "invalid image", "unsupported image", "not an image")) {
            return "Cloudinary rejected the image format or contents";
        }
        if (hasCause(exception, UnknownHostException.class)) {
            return "Cloudinary hostname could not be resolved; check DNS and network access";
        }
        if (hasCause(exception, SocketTimeoutException.class)) {
            return "Cloudinary request timed out; check network access";
        }
        if (hasCause(exception, ConnectException.class)) {
            return "Could not connect to Cloudinary; check outbound network access";
        }
        if (hasCause(exception, IOException.class)) {
            return "Cloudinary network or I/O request failed";
        }
        return "Cloudinary rejected or could not process the upload; inspect the Cloudinary account and request configuration";
    }

    private static Integer findHttpStatus(Throwable exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (current.getMessage() == null) {
                continue;
            }
            Matcher matcher = HTTP_STATUS_PATTERN.matcher(current.getMessage());
            if (matcher.find()) {
                return Integer.valueOf(matcher.group(1));
            }
        }
        return null;
    }

    private static String describeHttpFailure(int status) {
        return switch (status) {
            case 400 -> "Cloudinary returned HTTP 400; verify the image and upload parameters";
            case 401 -> "Cloudinary returned HTTP 401; verify the API key and API secret";
            case 403 -> "Cloudinary returned HTTP 403; verify credentials, account permissions, and upload settings";
            case 404 -> "Cloudinary returned HTTP 404; verify CLOUDINARY_CLOUD_NAME and the upload endpoint";
            case 420 -> "Cloudinary returned HTTP 420; the account upload rate limit may have been reached";
            default -> status >= 500
                    ? "Cloudinary returned HTTP " + status + "; check Cloudinary service status and retry"
                    : "Cloudinary returned HTTP " + status + "; inspect account and upload configuration";
        };
    }

    private static boolean hasMessage(Throwable exception, String... fragments) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (message == null) {
                continue;
            }
            String normalized = message.toLowerCase(Locale.ROOT);
            for (String fragment : fragments) {
                if (normalized.contains(fragment)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasCause(Throwable exception, Class<? extends Throwable> expectedType) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (expectedType.isInstance(current)) {
                return true;
            }
        }
        return false;
    }
}
