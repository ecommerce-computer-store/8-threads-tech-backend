
package threads.tech.service.product;

import jakarta.servlet.MultipartConfigElement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.mock.web.MockMultipartFile;

import threads.tech.common.service.CloudinaryUploadService;
import threads.tech.config.CloudinaryProperties;
import threads.tech.config.ProductImageUploadConfiguration;
import threads.tech.dto.response.product.ProductImageUploadResponse;
import threads.tech.exception.BusinessException;
import threads.tech.exception.ErrorCode;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class   ProductImageUploadServiceTest {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;

    private final CloudinaryUploadService cloudinaryUploadService =
            mock(CloudinaryUploadService.class);

    private ProductImageUploadService service;

    @BeforeEach
    void setUp() {
        service = new ProductImageUploadService(cloudinaryUploadService);
    }

    @Test
    void uploadReturnsSecureUrlAndPublicId() {
        MockMultipartFile file = jpegFile();

        ProductImageUploadResponse expected =
                ProductImageUploadResponse.builder()
                        .imageUrl("https://res.cloudinary.com/test/image/upload/products/photo.jpg")
                        .publicId("products/photo")
                        .build();

        when(cloudinaryUploadService.uploadImage(
                any(),
                eq("products"),
                eq(MAX_FILE_SIZE)
        )).thenReturn(expected);

        ProductImageUploadResponse response = service.upload(file);

        assertNotNull(response);
        assertEquals(
                "https://res.cloudinary.com/test/image/upload/products/photo.jpg",
                response.getImageUrl()
        );
        assertEquals("products/photo", response.getPublicId());

        verify(cloudinaryUploadService).uploadImage(
                file,
                "products",
                MAX_FILE_SIZE
        );
    }

    @Test
    void uploadUsesProductsFolder() {
        MockMultipartFile file = jpegFile();

        when(cloudinaryUploadService.uploadImage(
                any(),
                anyString(),
                anyLong()
        )).thenReturn(ProductImageUploadResponse.builder()
                .imageUrl("https://res.cloudinary.com/test/photo.jpg")
                .publicId("products/photo")
                .build());

        service.upload(file);

        verify(cloudinaryUploadService).uploadImage(
                file,
                "products",
                MAX_FILE_SIZE
        );
    }

    @Test
    void uploadPropagatesCloudinaryServiceException() {
        MockMultipartFile file = jpegFile();

        BusinessException expected = new BusinessException(
                ErrorCode.IMAGE_UPLOAD_FAILED,
                "Không thể tải ảnh lên Cloudinary"
        );

        when(cloudinaryUploadService.uploadImage(
                any(),
                eq("products"),
                eq(MAX_FILE_SIZE)
        )).thenThrow(expected);

        BusinessException actual = assertThrows(
                BusinessException.class,
                () -> service.upload(file)
        );

        assertEquals(
                ErrorCode.IMAGE_UPLOAD_FAILED,
                actual.getErrorCode()
        );

        verify(cloudinaryUploadService).uploadImage(
                file,
                "products",
                MAX_FILE_SIZE
        );
    }

    @Test
    void configurationAllowsApplicationStartupWithoutCloudinaryCredentials() {
        ProductImageUploadConfiguration configuration =
                new ProductImageUploadConfiguration();

        assertNotNull(
                configuration.cloudinary(new CloudinaryProperties())
        );

        MultipartConfigElement multipart =
                configuration.multipartConfigElement();

        assertEquals(10L * 1024 * 1024, multipart.getMaxFileSize());
        assertEquals(11L * 1024 * 1024, multipart.getMaxRequestSize());
    }

    @Test
    void cloudinaryPropertiesReadUppercaseApplicationPropertyKeys() {
        Properties values = new Properties();

        values.setProperty("CLOUDINARY_CLOUD_NAME", "test-cloud");
        values.setProperty("CLOUDINARY_API_KEY", "test-key");
        values.setProperty("CLOUDINARY_API_SECRET", "test-secret");

        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext()) {

            context.getEnvironment()
                    .getPropertySources()
                    .addFirst(
                            new PropertiesPropertySource(
                                    "cloudinary-test",
                                    values
                            )
                    );

            context.register(CloudinaryProperties.class);
            context.refresh();

            CloudinaryProperties properties =
                    context.getBean(CloudinaryProperties.class);

            assertTrue(properties.isConfigured());
        }
    }

    private MockMultipartFile jpegFile() {
        return new MockMultipartFile(
                "file",
                "photo.jpg",
                "image/jpeg",
                new byte[]{
                        (byte) 0xFF,
                        (byte) 0xD8,
                        (byte) 0xFF
                }
        );
    }
}
