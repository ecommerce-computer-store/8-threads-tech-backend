package threads.tech.service.product;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import jakarta.servlet.MultipartConfigElement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.mock.web.MockMultipartFile;
import threads.tech.config.CloudinaryProperties;
import threads.tech.config.ProductImageUploadConfiguration;
import threads.tech.dto.response.product.ProductImageUploadResponse;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;

import java.io.IOException;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductImageUploadServiceTest {
    private final Cloudinary cloudinary = mock(Cloudinary.class);
    private final Uploader uploader = mock(Uploader.class);
    private final CloudinaryProperties properties = new CloudinaryProperties();
    private ProductImageUploadService service;

    @BeforeEach
    void setUp() {
        properties.setCloudName("test-cloud");
        properties.setApiKey("test-key");
        properties.setApiSecret("test-secret");
        when(cloudinary.uploader()).thenReturn(uploader);
        service = new ProductImageUploadService(cloudinary, properties);
    }

    @Test
    void uploadReturnsSecureUrlAndPublicId() throws IOException {
        MockMultipartFile file = jpegFile();
        when(uploader.upload(any(Object.class), anyMap())).thenReturn(Map.of(
                "secure_url", "https://res.cloudinary.com/test/image/upload/products/photo.jpg",
                "public_id", "products/photo"));

        ProductImageUploadResponse response = service.upload(file);

        assertEquals("https://res.cloudinary.com/test/image/upload/products/photo.jpg", response.getImageUrl());
        assertEquals("products/photo", response.getPublicId());
        verify(uploader).upload(any(Object.class), anyMap());
    }

    @Test
    void uploadRejectsNonImageContent() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", new byte[]{1, 2, 3});

        BusinessException exception = assertThrows(BusinessException.class, () -> service.upload(file));

        assertEquals(ErrorCode.INVALID_REQUEST, exception.getErrorCode());
        verify(cloudinary, never()).uploader();
    }

    @Test
    void uploadRejectsFilesLargerThanTenMegabytes() {
        MockMultipartFile file = new MockMultipartFile(
                "file", "large.jpg", "image/jpeg", new byte[10 * 1024 * 1024 + 1]);

        BusinessException exception = assertThrows(BusinessException.class, () -> service.upload(file));

        assertEquals(ErrorCode.INVALID_REQUEST, exception.getErrorCode());
        verify(cloudinary, never()).uploader();
    }

    @Test
    void uploadReportsMissingCloudinaryConfiguration() {
        properties.setApiSecret(" ");

        BusinessException exception = assertThrows(BusinessException.class, () -> service.upload(jpegFile()));

        assertEquals(ErrorCode.IMAGE_UPLOAD_NOT_CONFIGURED, exception.getErrorCode());
        verify(cloudinary, never()).uploader();
    }

    @Test
    void uploadMapsCloudinaryErrorsToGatewayFailure() throws IOException {
        when(uploader.upload(any(Object.class), anyMap())).thenThrow(new IOException("provider error"));

        BusinessException exception = assertThrows(BusinessException.class, () -> service.upload(jpegFile()));

        assertEquals(ErrorCode.IMAGE_UPLOAD_FAILED, exception.getErrorCode());
    }

    @Test
    void failureDiagnosticsClassifyCredentialErrorsWithoutLoggingProviderMessage() {
        String diagnostic = ProductImageUploadService.describeFailure(
                new RuntimeException("Invalid Signature; sensitive-signature-value"));

        assertEquals("Cloudinary rejected the signature; verify the API secret", diagnostic);
    }

    @Test
    void failureDiagnosticsIdentifyNetworkTimeouts() {
        String diagnostic = ProductImageUploadService.describeFailure(
                new IOException("request failed", new java.net.SocketTimeoutException("timed out")));

        assertEquals("Cloudinary request timed out; check network access", diagnostic);
    }

    @Test
    void failureDiagnosticsExtractOnlyHttpStatusFromCloudinaryRuntimeException() {
        String diagnostic = ProductImageUploadService.describeFailure(
                new RuntimeException("Server returned unexpected status code - 401 - sensitive response body"));

        assertEquals("Cloudinary returned HTTP 401; verify the API key and API secret", diagnostic);
    }

    @Test
    void failureDiagnosticsDoNotExposeCloudinaryResponseBody() {
        String diagnostic = ProductImageUploadService.describeFailure(
                new RuntimeException("Server returned unexpected status code - 404 - private-account-detail"));

        assertEquals("Cloudinary returned HTTP 404; verify CLOUDINARY_CLOUD_NAME and the upload endpoint", diagnostic);
    }

    @Test
    void configurationAllowsApplicationStartupWithoutCloudinaryCredentials() {
        ProductImageUploadConfiguration configuration = new ProductImageUploadConfiguration();

        assertNotNull(configuration.cloudinary(new CloudinaryProperties()));
        MultipartConfigElement multipart = configuration.multipartConfigElement();
        assertEquals(10L * 1024 * 1024, multipart.getMaxFileSize());
        assertEquals(11L * 1024 * 1024, multipart.getMaxRequestSize());
    }

    @Test
    void cloudinaryPropertiesReadUppercaseApplicationPropertyKeys() {
        Properties values = new Properties();
        values.setProperty("CLOUDINARY_CLOUD_NAME", "test-cloud");
        values.setProperty("CLOUDINARY_API_KEY", "test-key");
        values.setProperty("CLOUDINARY_API_SECRET", "test-secret");
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources()
                    .addFirst(new PropertiesPropertySource("cloudinary-test", values));
            context.register(CloudinaryProperties.class);
            context.refresh();

            assertTrue(context.getBean(CloudinaryProperties.class).isConfigured());
        }
    }

    private MockMultipartFile jpegFile() {
        return new MockMultipartFile(
                "file", "photo.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
    }
}
